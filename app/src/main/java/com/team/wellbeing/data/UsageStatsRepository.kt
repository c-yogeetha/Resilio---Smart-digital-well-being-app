package com.team.wellbeing.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Calendar

internal data class ForegroundUsageEvent(
    val timestampMillis: Long, val eventType: Int, val packageName: String, val className: String = ""
)
internal data class ForegroundUsageSummary(val totalForegroundMillis: Long, val appsWithUsage: Int)

internal fun summarizeForegroundUsage(
    events: List<ForegroundUsageEvent>, startOfDayMillis: Long, endMillis: Long, excludedPackageName: String
): ForegroundUsageSummary {
    if (endMillis <= startOfDayMillis) return ForegroundUsageSummary(0L, 0)
    val active = linkedMapOf<String, String>()
    val packages = linkedSetOf<String>()
    var total = 0L
    var intervalStart: Long? = null
    var crossedStart = false
    fun close(at: Long) { intervalStart?.let { total += (at - it).coerceAtLeast(0L); intervalStart = null } }
    events.asSequence().filter { it.timestampMillis < endMillis }.sortedBy { it.timestampMillis }.forEach { e ->
        val time = e.timestampMillis
        if (!crossedStart && time >= startOfDayMillis) {
            crossedStart = true
            if (active.isNotEmpty()) { intervalStart = startOfDayMillis; packages.addAll(active.values) }
        }
        val key = "${e.packageName}/${e.className}"
        when (e.eventType) {
            UsageEvents.Event.ACTIVITY_RESUMED,
            UsageEvents.Event.MOVE_TO_FOREGROUND -> if (e.packageName.isNotBlank() && e.packageName != excludedPackageName && !active.containsKey(key)) {
                if (active.isEmpty() && time >= startOfDayMillis) intervalStart = time
                active[key] = e.packageName
                if (time >= startOfDayMillis) packages.add(e.packageName)
            }
            UsageEvents.Event.ACTIVITY_PAUSED,
            UsageEvents.Event.ACTIVITY_STOPPED,
            UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                if (active.remove(key) != null && active.isEmpty() && time >= startOfDayMillis) close(time)
            }
            UsageEvents.Event.SCREEN_NON_INTERACTIVE, UsageEvents.Event.DEVICE_SHUTDOWN -> {
                if (active.isNotEmpty() && time >= startOfDayMillis) close(time)
                active.clear()
            }
        }
    }
    if (!crossedStart && active.isNotEmpty()) { intervalStart = startOfDayMillis; packages.addAll(active.values) }
    if (active.isNotEmpty()) close(endMillis)
    return ForegroundUsageSummary(total.coerceAtLeast(0L), packages.size)
}

data class ScreenTimeSnapshot(
    val hasUsageAccess: Boolean,
    val totalForegroundMillis: Long = 0L,
    val appsWithUsage: Int = 0,
    val hasUsageData: Boolean = false
)

internal data class PackageUsage(
    val packageName: String,
    val totalTimeInForeground: Long
)

internal data class UsageDayWindow(
    val date: LocalDate,
    val startInclusiveMillis: Long,
    val endExclusiveMillis: Long,
    val isCompletedDay: Boolean
)

data class DailyUsageCollection(
    val hasUsageAccess: Boolean,
    val usageStatsServiceAvailable: Boolean,
    val lookbackDays: Int,
    val windowStartDateKey: String,
    val todayDateKey: String,
    val observations: List<DailyUsageSnapshot>,
    val todayStatus: UsageCollectionStatus
) {
    val todayObservation: DailyUsageSnapshot?
        get() = observations.firstOrNull { it.dateKey == todayDateKey }
}

/**
 * Reads a bounded set of local calendar days through Android UsageStats.
 *
 * The default is the 14 completed days before today plus today's partial day,
 * matching the baseline window. Empty results are unavailable, not zero; Android
 * may also have incomplete or expired history without exposing that distinction.
 *
 * Resilio intentionally sums durations only. It does not retain package names
 * or an app-by-app usage history.
 */
object UsageStatsRepository {
    const val DEFAULT_HISTORICAL_LOOKBACK_DAYS = 14
    const val MAX_HISTORICAL_LOOKBACK_DAYS = 14

    fun hasUsageAccess(context: Context): Boolean {
        val appOpsManager = context.getSystemService(AppOpsManager::class.java) ?: return false
        return appOpsManager.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    }

    fun collectRecentDailyUsage(
        context: Context,
        nowMillis: Long = System.currentTimeMillis(),
        lookbackDays: Int = DEFAULT_HISTORICAL_LOOKBACK_DAYS
    ): DailyUsageCollection {
        require(lookbackDays in 0..MAX_HISTORICAL_LOOKBACK_DAYS) {
            "lookbackDays must be between 0 and $MAX_HISTORICAL_LOOKBACK_DAYS"
        }
        val zoneId = ZoneId.systemDefault()
        val accessGranted = hasUsageAccess(context)
        if (!accessGranted) {
            return collectDailyUsage(
                nowMillis = nowMillis,
                lookbackDays = lookbackDays,
                zoneId = zoneId,
                packageName = context.packageName,
                hasUsageAccess = false,
                usageStatsServiceAvailable = false
            ) { _, _ -> emptyList() }
        }

        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
        if (usageStatsManager == null) {
            return collectDailyUsage(
                nowMillis = nowMillis,
                lookbackDays = lookbackDays,
                zoneId = zoneId,
                packageName = context.packageName,
                hasUsageAccess = true,
                usageStatsServiceAvailable = false
            ) { _, _ -> emptyList() }
        }

        return collectDailyUsageFromEvents(
            nowMillis = nowMillis,
            lookbackDays = lookbackDays,
            zoneId = zoneId,
            packageName = context.packageName,
            hasUsageAccess = true,
            usageStatsServiceAvailable = true
        ) { startMillis, endMillis ->
            val queried = usageStatsManager.queryEvents(startMillis, endMillis)
            buildList {
                if (queried != null) {
                    val event = UsageEvents.Event()
                    while (queried.hasNextEvent()) {
                        queried.getNextEvent(event)
                        add(
                            ForegroundUsageEvent(
                                timestampMillis = event.timeStamp,
                                eventType = event.eventType,
                                packageName = event.packageName.orEmpty(),
                                className = event.className.orEmpty()
                            )
                        )
                    }
                }
            }
        }
    }

    fun getTodaySnapshot(
        context: Context,
        nowMillis: Long = System.currentTimeMillis()
    ): ScreenTimeSnapshot {
        if (!hasUsageAccess(context)) return ScreenTimeSnapshot(hasUsageAccess = false)
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return ScreenTimeSnapshot(hasUsageAccess = true)
        val zone = ZoneId.systemDefault()
        val start = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate()
            .atStartOfDay(zone).toInstant().toEpochMilli()
        val queried = manager.queryEvents((start - 86_400_000L).coerceAtLeast(0L), nowMillis)
        val events = mutableListOf<ForegroundUsageEvent>()
        if (queried != null) {
            val event = UsageEvents.Event()
            while (queried.hasNextEvent()) {
                queried.getNextEvent(event)
                events += ForegroundUsageEvent(event.timeStamp, event.eventType, event.packageName.orEmpty(), event.className.orEmpty())
            }
        }
        val summary = summarizeForegroundUsage(events, start, nowMillis, context.packageName)
        return ScreenTimeSnapshot(true, summary.totalForegroundMillis, summary.appsWithUsage, summary.appsWithUsage > 0)
    }

    /** Collects one date at a time from foreground lifecycle events, avoiding bucket overlap. */
    internal fun collectDailyUsageFromEvents(
        nowMillis: Long,
        lookbackDays: Int,
        zoneId: ZoneId,
        packageName: String,
        hasUsageAccess: Boolean,
        usageStatsServiceAvailable: Boolean,
        queryEvents: (startInclusiveMillis: Long, endExclusiveMillis: Long) -> List<ForegroundUsageEvent>
    ): DailyUsageCollection {
        require(lookbackDays in 0..MAX_HISTORICAL_LOOKBACK_DAYS) {
            "lookbackDays must be between 0 and $MAX_HISTORICAL_LOOKBACK_DAYS"
        }
        val windows = buildDayWindows(nowMillis, lookbackDays, zoneId)
        val observations = if (hasUsageAccess && usageStatsServiceAvailable) {
            windows.mapNotNull { window ->
                if (window.endExclusiveMillis <= window.startInclusiveMillis) return@mapNotNull null
                val eventStart = (window.startInclusiveMillis - 24L * 60L * 60L * 1000L).coerceAtLeast(0L)
                val summary = summarizeForegroundUsage(
                    events = queryEvents(eventStart, window.endExclusiveMillis),
                    startOfDayMillis = window.startInclusiveMillis,
                    endMillis = window.endExclusiveMillis,
                    excludedPackageName = packageName
                )
                if (summary.totalForegroundMillis <= 0L || summary.appsWithUsage <= 0) null else {
                    DailyUsageSnapshot(
                        dateKey = window.date.toString(),
                        totalForegroundMillis = summary.totalForegroundMillis,
                        appsWithUsage = summary.appsWithUsage,
                        sampledAtMillis = nowMillis,
                        observationStatus = if (window.isCompletedDay) UsageObservationStatus.COMPLETE else UsageObservationStatus.PARTIAL
                    )
                }
            }
        } else emptyList()

        val todayDateKey = windows.last().date.toString()
        val todayStatus = when (observations.firstOrNull { it.dateKey == todayDateKey }?.observationStatus) {
            UsageObservationStatus.COMPLETE -> UsageCollectionStatus.COMPLETE
            UsageObservationStatus.PARTIAL -> UsageCollectionStatus.PARTIAL
            UsageObservationStatus.LEGACY_UNVERIFIED, null -> UsageCollectionStatus.UNAVAILABLE
        }
        return DailyUsageCollection(
            hasUsageAccess = hasUsageAccess,
            usageStatsServiceAvailable = usageStatsServiceAvailable,
            lookbackDays = lookbackDays,
            windowStartDateKey = windows.first().date.toString(),
            todayDateKey = todayDateKey,
            observations = observations,
            todayStatus = todayStatus
        )
    }

    internal fun collectDailyUsage(
        nowMillis: Long,
        lookbackDays: Int,
        zoneId: ZoneId,
        packageName: String,
        hasUsageAccess: Boolean,
        usageStatsServiceAvailable: Boolean,
        queryUsage: (startInclusiveMillis: Long, endExclusiveMillis: Long) -> List<PackageUsage>
    ): DailyUsageCollection {
        require(lookbackDays in 0..MAX_HISTORICAL_LOOKBACK_DAYS) {
            "lookbackDays must be between 0 and $MAX_HISTORICAL_LOOKBACK_DAYS"
        }
        val windows = buildDayWindows(nowMillis, lookbackDays, zoneId)
        val observations = if (hasUsageAccess && usageStatsServiceAvailable) {
            windows.mapNotNull { window ->
                if (window.endExclusiveMillis <= window.startInclusiveMillis) return@mapNotNull null
                val appUsage = queryUsage(window.startInclusiveMillis, window.endExclusiveMillis)
                    .filter { it.packageName != packageName && it.totalTimeInForeground > 0L }
                if (appUsage.isEmpty()) {
                    null
                } else {
                    DailyUsageSnapshot(
                        dateKey = window.date.toString(),
                        totalForegroundMillis = appUsage.sumOf { it.totalTimeInForeground },
                        appsWithUsage = appUsage.map { it.packageName }.distinct().size,
                        sampledAtMillis = nowMillis,
                        observationStatus = if (window.isCompletedDay) {
                            UsageObservationStatus.COMPLETE
                        } else {
                            UsageObservationStatus.PARTIAL
                        }
                    )
                }
            }
        } else {
            emptyList()
        }

        val todayDateKey = windows.last().date.toString()
        val todayStatus = when (observations.firstOrNull { it.dateKey == todayDateKey }?.observationStatus) {
            UsageObservationStatus.COMPLETE -> UsageCollectionStatus.COMPLETE
            UsageObservationStatus.PARTIAL -> UsageCollectionStatus.PARTIAL
            UsageObservationStatus.LEGACY_UNVERIFIED, null -> UsageCollectionStatus.UNAVAILABLE
        }
        return DailyUsageCollection(
            hasUsageAccess = hasUsageAccess,
            usageStatsServiceAvailable = usageStatsServiceAvailable,
            lookbackDays = lookbackDays,
            windowStartDateKey = windows.first().date.toString(),
            todayDateKey = todayDateKey,
            observations = observations,
            todayStatus = todayStatus
        )
    }

    internal fun summarizeCoverage(
        today: LocalDate,
        collection: DailyUsageCollection,
        completeObservationDateKeys: Set<String>
    ): UsageCoverageSummary {
        val startDate = today.minusDays(collection.lookbackDays.toLong())
        val expectedDateKeys = (1..collection.lookbackDays)
            .map { daysBeforeToday -> today.minusDays(daysBeforeToday.toLong()).toString() }
        val observedDateKeys = expectedDateKeys.filter { it in completeObservationDateKeys }
        val missingDateKeys = expectedDateKeys.filterNot { it in completeObservationDateKeys }
        return UsageCoverageSummary(
            windowStartDateKey = startDate.toString(),
            todayDateKey = today.toString(),
            expectedCompletedDays = expectedDateKeys.size,
            observedCompletedDays = observedDateKeys.size,
            missingDateKeys = missingDateKeys,
            hasUsageAccess = collection.hasUsageAccess,
            usageStatsServiceAvailable = collection.usageStatsServiceAvailable,
            todayStatus = collection.todayStatus
        )
    }

    internal fun buildDayWindows(
        nowMillis: Long,
        lookbackDays: Int,
        zoneId: ZoneId
    ): List<UsageDayWindow> {
        require(lookbackDays in 0..MAX_HISTORICAL_LOOKBACK_DAYS) {
            "lookbackDays must be between 0 and $MAX_HISTORICAL_LOOKBACK_DAYS"
        }
        val today = Instant.ofEpochMilli(nowMillis).atZone(zoneId).toLocalDate()
        return (lookbackDays downTo 0).map { daysBeforeToday ->
            val date = today.minusDays(daysBeforeToday.toLong())
            val start = date.atStartOfDay(zoneId).toInstant().toEpochMilli()
            val nextDayStart = date.plusDays(1).atStartOfDay(zoneId).toInstant().toEpochMilli()
            UsageDayWindow(
                date = date,
                startInclusiveMillis = start,
                endExclusiveMillis = if (date == today) nowMillis.coerceAtMost(nextDayStart) else nextDayStart,
                isCompletedDay = date < today
            )
        }
    }

    fun formatDuration(milliseconds: Long): String {
        val totalMinutes = milliseconds.coerceAtLeast(0L) / 60_000L
        val hours = totalMinutes / 60L
        val minutes = totalMinutes % 60L
        return if (hours == 0L) "$minutes min" else "${hours}h ${minutes}m"
    }
}
