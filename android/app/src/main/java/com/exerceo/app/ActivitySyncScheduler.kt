package com.exerceo.app

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.Operation
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object ActivitySyncScheduler {
    const val UNIQUE_WORK = "exerceo-activity-sync"

    fun schedule(context: Context): Operation {
        // Check connectivity in the worker because JobScheduler can require VPN validation.
        val request = PeriodicWorkRequestBuilder<ActivitySyncWorker>(12, TimeUnit.HOURS)
            .build()
        return WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request,
        )
    }

    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK)
    }

    fun ensure(context: Context): Operation? {
        return if (SessionStore.hasSession(context)) schedule(context) else null
    }
}
