package com.team.wellbeing.data

import java.time.Clock
import java.time.ZoneId

/** Persistence boundary used by foreground refresh and background collection. */
interface UsageSnapshotStore {
    fun mergeUsageSnapshots(
        snapshots: List<DailyUsageSnapshot>,
        earliestEventTimestampMillis: Long?,
        todayDateKey: String,
        zoneId: ZoneId,
        appUsageByDate: Map<String, List<AppDailyUsage>> = emptyMap(),
        hourlyUsageByDate: Map<String, List<HourlyUsage>> = emptyMap()
    ): Set<String>

    fun saveLastBackgroundCollectionAt(timestampMillis: Long)
}

internal data class UsageRefreshResult(
    val collection: DailyUsageCollection,
    val writtenDates: Set<String>
)

/**
 * One shared usage refresh path. The clock, UsageEvents source and database are
 * injected so date-boundary, missing-event and merge behaviour can be tested.
 */
internal class RefreshUseCase(
    private val database: UsageSnapshotStore,
    private val eventSource: UsageEventSource,
    private val packageName: String,
    private val clock: Clock = Clock.systemDefaultZone(),
    private val zoneId: ZoneId = clock.zone,
    private val lookbackDays: Int = UsageStatsRepository.MAX_HISTORICAL_LOOKBACK_DAYS
) {
    fun refresh(
        mergeSnapshots: Boolean = true,
        recordBackgroundCollection: Boolean = false
    ): UsageRefreshResult {
        val nowMillis = clock.millis()
        val collection = UsageStatsRepository.collectRecentDailyUsage(
            source = eventSource,
            packageName = packageName,
            nowMillis = nowMillis,
            lookbackDays = lookbackDays,
            zoneId = zoneId
        )
        val writtenDates = if (mergeSnapshots) {
            database.mergeUsageSnapshots(
                snapshots = collection.observations,
                earliestEventTimestampMillis = collection.earliestEventTimestampMillis,
                todayDateKey = collection.todayDateKey,
                zoneId = zoneId
            )
        } else {
            emptySet()
        }

        if (
            recordBackgroundCollection &&
            collection.hasUsageAccess &&
            collection.usageStatsServiceAvailable &&
            collection.eventQuerySucceeded
        ) {
            database.saveLastBackgroundCollectionAt(nowMillis)
        }

        return UsageRefreshResult(collection, writtenDates)
    }
}
