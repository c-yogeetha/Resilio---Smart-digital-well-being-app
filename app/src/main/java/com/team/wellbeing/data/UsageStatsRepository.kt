package com.team.wellbeing.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.util.Calendar

data class ScreenTimeSnapshot(
    val hasUsageAccess: Boolean,
    val totalForegroundMillis: Long = 0L,
    val appsWithUsage: Int = 0
)

internal data class ForegroundUsageEvent(
    val timestampMillis: Long,
    val eventType: Int,
    val packageName: String,
    val className: String = ""
)

internal data class ForegroundUsageSummary(
    val totalForegroundMillis: Long,
    val appsWithUsage: Int
)

/**
 * Calculates the union of foreground activity intervals for one day.
 *
 * It counts elapsed device time once even when multiple app activities overlap.
 * Package names are used in memory only to identify activities and count apps;
 * Resilio does not retain package names or app-by-app usage history.
 */
internal fun summarizeForegroundUsage(
    events: List<ForegroundUsageEvent>,
    startOfDayMillis: Long,
    endMillis: Long,
    excludedPackageName: String
): ForegroundUsageSummary {
    if (endMillis <= startOfDayMillis) {
        return ForegroundUsageSummary(totalForegroundMillis = 0L, appsWithUsage = 0)
    }

    val activeActivities = linkedMapOf<String, String>()
    val usedPackages = linkedSetOf<String>()
    var totalForegroundMillis = 0L
    var intervalStartMillis: Long? = null
    var crossedStartOfDay = false

    fun closeInterval(atMillis: Long) {
        val startedAt = intervalStartMillis ?: return
        totalForegroundMillis += (atMillis - startedAt).coerceAtLeast(0L)
        intervalStartMillis = null
    }

    events.asSequence()
        .filter { it.timestampMillis < endMillis }
        .sortedBy { it.timestampMillis }
        .forEach { usageEvent ->
            val eventTime = usageEvent.timestampMillis

            // Carry an activity already in the foreground across midnight.
            if (!crossedStartOfDay && eventTime >= startOfDayMillis) {
                crossedStartOfDay = true
                if (activeActivities.isNotEmpty()) {
                    intervalStartMillis = startOfDayMillis
                    usedPackages.addAll(activeActivities.values)
                }
            }

            val packageName = usageEvent.packageName
            val activityKey = "$packageName/${usageEvent.className}"

            when (usageEvent.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> {
                    if (packageName.isNotBlank() && packageName != excludedPackageName &&
                        !activeActivities.containsKey(activityKey)
                    ) {
                        if (activeActivities.isEmpty() && eventTime >= startOfDayMillis) {
                            intervalStartMillis = eventTime
                        }
                        activeActivities[activityKey] = packageName
                        if (eventTime >= startOfDayMillis) {
                            usedPackages.add(packageName)
                        }
                    }
                }

                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED -> {
                    if (activeActivities.remove(activityKey) != null &&
                        activeActivities.isEmpty() && eventTime >= startOfDayMillis
                    ) {
                        closeInterval(eventTime)
                    }
                }

                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.DEVICE_SHUTDOWN -> {
                    if (activeActivities.isNotEmpty() && eventTime >= startOfDayMillis) {
                        closeInterval(eventTime)
                    }
                    activeActivities.clear()
                }
            }
        }

    // If no event crossed midnight, an app may still have remained foreground.
    if (!crossedStartOfDay && activeActivities.isNotEmpty()) {
        intervalStartMillis = startOfDayMillis
        usedPackages.addAll(activeActivities.values)
    }

    // Include an app that is still foreground when this snapshot is taken.
    if (activeActivities.isNotEmpty()) {
        closeInterval(endMillis)
    }

    return ForegroundUsageSummary(
        totalForegroundMillis = totalForegroundMillis.coerceAtLeast(0L),
        appsWithUsage = usedPackages.size
    )
}

/**
 * Reads today's foreground-app time from Android usage events.
 *
 * Foreground intervals are merged into one device-level timeline, so time is
 * not counted twice when Android reports overlapping activity sessions.
 */
object UsageStatsRepository {

    private const val MILLIS_PER_DAY = 24L * 60L * 60L * 1000L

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

        // Read the previous day as context so an activity already open at
        // midnight can be correctly clipped to today's start.
        val usageEvents = usageStatsManager.queryEvents(
            (startOfDay - MILLIS_PER_DAY).coerceAtLeast(0L),
            now
        )
        val events = mutableListOf<ForegroundUsageEvent>()
        if (usageEvents != null) {
            val event = UsageEvents.Event()
            while (usageEvents.hasNextEvent()) {
                usageEvents.getNextEvent(event)
                events += ForegroundUsageEvent(
                    timestampMillis = event.timeStamp,
                    eventType = event.eventType,
                    packageName = event.packageName.orEmpty(),
                    className = event.className.orEmpty()
                )
            }
        }

        val summary = summarizeForegroundUsage(
            events = events,
            startOfDayMillis = startOfDay,
            endMillis = now,
            excludedPackageName = context.packageName
        )

        return ScreenTimeSnapshot(
            hasUsageAccess = true,
            totalForegroundMillis = summary.totalForegroundMillis,
            appsWithUsage = summary.appsWithUsage
        )
    }

    fun formatDuration(milliseconds: Long): String {
        val totalMinutes = milliseconds.coerceAtLeast(0L) / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours == 0L) "$minutes min" else "${hours}h ${minutes}m"
    }
}
