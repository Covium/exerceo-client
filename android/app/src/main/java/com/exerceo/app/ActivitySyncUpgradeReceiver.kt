package com.exerceo.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.work.await
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ActivitySyncUpgradeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) {
            return
        }

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val operation = ActivitySyncScheduler.ensure(context.applicationContext)
                if (operation != null) {
                    operation.await()
                    Log.i("Exerceo", "[FIX] Background activity sync schedule updated after app upgrade")
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Log.w("Exerceo", "[FIX] Could not update background activity sync after app upgrade", error)
            } finally {
                pending.finish()
            }
        }
    }
}
