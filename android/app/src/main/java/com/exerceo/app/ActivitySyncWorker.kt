package com.exerceo.app

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.ZoneId

class ActivitySyncWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        Log.i("Exerceo", "[FIX] Background activity sync started (attempt ${runAttemptCount + 1})")
        val token = SessionStore.token(applicationContext) ?: return skip("missing session token")
        val apiBase = SessionStore.apiBase(applicationContext) ?: return skip("missing API base")

        val days = try {
            val connectivity = applicationContext.getSystemService(ConnectivityManager::class.java)
            val network = connectivity.getNetworkCapabilities(connectivity.activeNetwork)
            if (network?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) != true) {
                Log.i("Exerceo", "[FIX] Background activity sync will retry (no internet-capable network)")
                return Result.retry()
            }
            if (HealthConnectClient.getSdkStatus(applicationContext) != HealthConnectClient.SDK_AVAILABLE) {
                return skip("Health Connect unavailable")
            }
            val manager = HealthConnectManager(HealthConnectClient.getOrCreate(applicationContext))
            val granted = manager.grantedPermissions()
            if (!granted.containsAll(manager.dataPermissions)) {
                return skip("missing health data permissions")
            }
            when (manager.backgroundReadAccess(granted)) {
                BackgroundReadAccess.UNAVAILABLE -> return skip("background reads unsupported")
                BackgroundReadAccess.NOT_GRANTED -> return skip("background read permission missing")
                BackgroundReadAccess.GRANTED -> Unit
            }
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            val startIso = today.minusDays(6).atStartOfDay(zone).toInstant().toString()
            val endIso = today.atTime(23, 59, 59, 999_000_000).atZone(zone).toInstant().toString()
            manager.readRange(startIso, endIso)
        } catch (error: CancellationException) {
            throw error
        } catch (error: SecurityException) {
            Log.w("Exerceo", "[FIX] Background Health Connect read denied", error)
            return Result.success()
        } catch (error: Exception) {
            Log.e("Exerceo", "[FIX] Background Health Connect read failed", error)
            return Result.retry()
        }

        if (days.length() == 0) {
            return skip("no health data returned")
        }

        val code = try {
            putSync(apiBase, token, daysToSyncBody(days).toString())
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            Log.w("Exerceo", "[FIX] Background activity sync network error", error)
            return Result.retry()
        } catch (error: Exception) {
            Log.e("Exerceo", "[FIX] Background activity sync failed", error)
            return Result.retry()
        }

        if (code in 200..299) {
            Log.i("Exerceo", "[FIX] Background activity sync completed (HTTP $code)")
            return Result.success()
        }
        Log.w("Exerceo", "[FIX] Background activity sync rejected (HTTP $code)")
        return when (code) {
            401 -> {
                SessionStore.clear(applicationContext)
                ActivitySyncScheduler.cancel(applicationContext)
                Result.success()
            }
            in 500..599 -> Result.retry()
            else -> Result.success()
        }
    }

    private fun skip(reason: String): Result {
        Log.i("Exerceo", "[FIX] Background activity sync skipped ($reason)")
        return Result.success()
    }

    private fun putSync(apiBase: String, token: String, body: String): Int {
        val url = URL("${apiBase.trimEnd('/')}/activity/sync")
        val connection = url.openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "PUT"
            connection.connectTimeout = 20_000
            connection.readTimeout = 20_000
            connection.doOutput = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("Content-Type", "application/json")
            connection.setRequestProperty("Authorization", "Bearer $token")
            connection.outputStream.use { stream ->
                stream.write(body.toByteArray(Charsets.UTF_8))
            }
            val code = connection.responseCode
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            stream?.use { it.readBytes() }
            return code
        } finally {
            connection.disconnect()
        }
    }

    private fun daysToSyncBody(days: JSONArray): JSONObject {
        val mapped = JSONArray()
        for (index in 0 until days.length()) {
            val day = days.getJSONObject(index)
            val out = JSONObject().put("date", day.getString("date"))
            copyIfPresent(day, out, "workoutMinutes")
            copyIfPresent(day, out, "steps")
            copyIfPresent(day, out, "activeCalories")
            copyIfPresent(day, out, "weight")
            copyIfPresent(day, out, "bodyFat")
            val sessionsIn = day.optJSONArray("sessions") ?: JSONArray()
            val sessionsOut = JSONArray()
            for (sessionIndex in 0 until sessionsIn.length()) {
                val session = sessionsIn.getJSONObject(sessionIndex)
                sessionsOut.put(
                    JSONObject()
                        .put("externalId", session.getString("externalId"))
                        .put("durationMinutes", session.optInt("durationMinutes"))
                        .put("qualifies", true),
                )
            }
            out.put("sessions", sessionsOut)
            mapped.put(out)
        }
        return JSONObject().put("days", mapped)
    }

    private fun copyIfPresent(from: JSONObject, to: JSONObject, key: String) {
        if (from.has(key) && !from.isNull(key)) {
            to.put(key, from.get(key))
        }
    }
}
