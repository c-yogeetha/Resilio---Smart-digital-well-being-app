package com.team.wellbeing.data

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object UsageCollectionScheduler {
    const val UNIQUE_WORK_NAME = "resilio_periodic_usage_collection"

    fun ensureScheduled(context: Context) {
        val request = PeriodicWorkRequestBuilder<UsageCollectionWorker>(
            6, TimeUnit.HOURS
        ).build()

        WorkManager.getInstance(context.applicationContext).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }
}
