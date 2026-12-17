package com.team.wellbeing.data

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Clock

/**
 * Periodic, on-device collection. It uses the same RefreshUseCase as the
 * dashboard and never treats a missing UsageEvents query as zero usage.
 */
class UsageCollectionWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val database = ResilioDatabase(applicationContext)
        try {
            val result = RefreshUseCase(
                database = database,
                eventSource = AndroidUsageEventSource(applicationContext),
                packageName = applicationContext.packageName,
                clock = Clock.systemDefaultZone()
            ).refresh(mergeSnapshots = true, recordBackgroundCollection = true)

            if (
                result.collection.hasUsageAccess &&
                result.collection.usageStatsServiceAvailable &&
                !result.collection.eventQuerySucceeded
            ) {
                Result.retry()
            } else {
                Result.success()
            }
        } catch (_: SecurityException) {
            Result.success()
        } catch (_: Exception) {
            Result.retry()
        } finally {
            database.close()
        }
    }
}
