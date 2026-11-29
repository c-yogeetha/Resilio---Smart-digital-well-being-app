package com.team.wellbeing.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.util.Calendar

data class ScreenTimeSnapshot(
    val hasUsageAccess: Boolean,
    val totalForegroundMillis: Long = 0L,
    val appsWithUsage: Int = 0
)

/**
 * Reads Android's per-day foreground usage totals.
 *
 * Resilio intentionally sums durations only. It does not retain package names
 * or an app-by-app usage history.
 */
object UsageStatsRepository {

    fun hasUsageAccess(context: Context): Boolean {
        val appOpsManager = context.getSystemService(AppOpsManager::class.java) ?: return false
        return appOpsManager.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    fun getTodaySnapshot(context: Context): ScreenTimeSnapshot {
        if (!hasUsageAccess(context)) {
            return ScreenTimeSnapshot(hasUsageAccess = false)
        }

        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
                ?: return ScreenTimeSnapshot(hasUsageAccess = true)

        val now = System.currentTimeMillis()
        val startOfDay = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

        val appUsage = usageStatsManager
            .queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startOfDay, now)
            .orEmpty()
            .filter { it.packageName != context.packageName && it.totalTimeInForeground > 0L }

        return ScreenTimeSnapshot(
            hasUsageAccess = true,
            totalForegroundMillis = appUsage.sumOf { it.totalTimeInForeground },
            appsWithUsage = appUsage.map { it.packageName }.distinct().size
        )
    }

    fun formatDuration(milliseconds: Long): String {
        val totalMinutes = milliseconds.coerceAtLeast(0L) / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours == 0L) "$minutes min" else "${hours}h ${minutes}m"
    }
}
