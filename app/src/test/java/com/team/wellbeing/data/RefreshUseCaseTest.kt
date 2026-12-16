package com.team.wellbeing.data

import android.app.usage.UsageEvents
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RefreshUseCaseTest {
    private class FakeEventSource(
        override val hasUsageAccess: Boolean = true,
        override val serviceAvailable: Boolean = true,
        private val events: List<ForegroundUsageEvent>? = emptyList()
    ) : UsageEventSource {
        var queryCount = 0
        var lastQuery: Pair<Long, Long>? = null

        override fun queryEvents(startInclusiveMillis: Long, endExclusiveMillis: Long): List<ForegroundUsageEvent>? {
            queryCount++
            lastQuery = startInclusiveMillis to endExclusiveMillis
            return events
        }
    }

    private class FakeStore : UsageSnapshotStore {
        var mergeCalls = 0
        var receivedSnapshots: List<DailyUsageSnapshot> = emptyList()
        var receivedEarliest: Long? = null
        var receivedToday: String? = null
        var backgroundTimestamp: Long? = null

        override fun mergeUsageSnapshots(
            snapshots: List<DailyUsageSnapshot>,
            earliestEventTimestampMillis: Long?,
            todayDateKey: String,
            zoneId: ZoneId,
            appUsageByDate: Map<String, List<AppDailyUsage>>?,
            hourlyUsageByDate: Map<String, List<HourlyUsage>>?
        ): Set<String> {
            mergeCalls++
            receivedSnapshots = snapshots
            receivedEarliest = earliestEventTimestampMillis
            receivedToday = todayDateKey
            return emptySet()
        }

        override fun saveLastBackgroundCollectionAt(timestampMillis: Long) {
            backgroundTimestamp = timestampMillis
        }
    }

    @Test
    fun refreshQueriesOnceAndPassesCoverageAndSnapshotsToTheStore() {
        val zone = ZoneId.of("UTC")
        val now = Instant.parse("2024-01-03T12:00:00Z").toEpochMilli()
        val jan2Start = Instant.parse("2024-01-02T00:00:00Z").toEpochMilli()
        val events = listOf(
            ForegroundUsageEvent(jan2Start - 60 * 60_000L, UsageEvents.Event.ACTIVITY_RESUMED, "reader.app", "Reader"),
            ForegroundUsageEvent(jan2Start + 60 * 60_000L, UsageEvents.Event.ACTIVITY_PAUSED, "reader.app", "Reader"),
            ForegroundUsageEvent(jan2Start + 9 * 60 * 60_000L, UsageEvents.Event.ACTIVITY_RESUMED, "browser.app", "Browser"),
            ForegroundUsageEvent(jan2Start + 10 * 60 * 60_000L, UsageEvents.Event.ACTIVITY_PAUSED, "browser.app", "Browser"),
            ForegroundUsageEvent(jan2Start + 33 * 60 * 60_000L, UsageEvents.Event.ACTIVITY_RESUMED, "reader.app", "Reader"),
            ForegroundUsageEvent(jan2Start + 34 * 60 * 60_000L, UsageEvents.Event.ACTIVITY_PAUSED, "reader.app", "Reader")
        )
        val source = FakeEventSource(events = events)
        val store = FakeStore()
        val clock = Clock.fixed(Instant.ofEpochMilli(now), zone)

        val result = RefreshUseCase(
            database = store,
            eventSource = source,
            packageName = "com.resilio",
            clock = clock,
            zoneId = zone,
            lookbackDays = 1
        ).refresh(mergeSnapshots = true, recordBackgroundCollection = true)

        assertEquals(1, source.queryCount)
        assertEquals(jan2Start - 24 * 60 * 60_000L, source.lastQuery?.first)
        assertEquals(now, source.lastQuery?.second)
        assertEquals(jan2Start - 60 * 60_000L, result.collection.earliestEventTimestampMillis)
        assertEquals(listOf("2024-01-02", "2024-01-03"), result.collection.observations.map { it.dateKey })
        assertEquals(UsageObservationStatus.COMPLETE, result.collection.observations[0].observationStatus)
        assertEquals(UsageObservationStatus.PARTIAL, result.collection.observations[1].observationStatus)
        assertEquals(1, store.mergeCalls)
        assertEquals(result.collection.earliestEventTimestampMillis, store.receivedEarliest)
        assertEquals("2024-01-03", store.receivedToday)
        assertEquals(now, store.backgroundTimestamp)
    }

    @Test
    fun nullEventQueryDoesNotCreateObservationsOrRecordBackgroundSuccess() {
        val zone = ZoneId.of("UTC")
        val now = Instant.parse("2024-01-03T12:00:00Z").toEpochMilli()
        val source = FakeEventSource(events = null)
        val store = FakeStore()

        val result = RefreshUseCase(
            database = store,
            eventSource = source,
            packageName = "com.resilio",
            clock = Clock.fixed(Instant.ofEpochMilli(now), zone),
            zoneId = zone,
            lookbackDays = 1
        ).refresh(mergeSnapshots = true, recordBackgroundCollection = true)

        assertEquals(1, source.queryCount)
        assertFalse(result.collection.eventQuerySucceeded)
        assertTrue(result.collection.observations.isEmpty())
        assertNull(result.collection.earliestEventTimestampMillis)
        assertEquals(1, store.mergeCalls)
        assertTrue(store.receivedSnapshots.isEmpty())
        assertNull(store.receivedEarliest)
        assertNull(store.backgroundTimestamp)
    }

    @Test
    fun emptyButSuccessfulQueryDoesNotCreateZeroObservations() {
        val zone = ZoneId.of("UTC")
        val now = Instant.parse("2024-01-03T12:00:00Z").toEpochMilli()
        val source = FakeEventSource(events = emptyList())
        val store = FakeStore()

        val result = RefreshUseCase(
            database = store,
            eventSource = source,
            packageName = "com.resilio",
            clock = Clock.fixed(Instant.ofEpochMilli(now), zone),
            zoneId = zone,
            lookbackDays = 1
        ).refresh()

        assertTrue(result.collection.eventQuerySucceeded)
        assertTrue(result.collection.observations.isEmpty())
        assertNull(result.collection.earliestEventTimestampMillis)
        assertTrue(store.receivedSnapshots.isEmpty())
        assertNull(store.backgroundTimestamp)
    }

    @Test
    fun checkInRefreshCanReadUsageWithoutPersistingAnotherSnapshot() {
        val zone = ZoneId.of("UTC")
        val now = Instant.parse("2024-01-03T12:00:00Z").toEpochMilli()
        val store = FakeStore()
        val source = FakeEventSource(events = emptyList())

        RefreshUseCase(
            database = store,
            eventSource = source,
            packageName = "com.resilio",
            clock = Clock.fixed(Instant.ofEpochMilli(now), zone),
            zoneId = zone,
            lookbackDays = 1
        ).refresh(mergeSnapshots = false, recordBackgroundCollection = false)

        assertEquals(0, store.mergeCalls)
        assertNull(store.backgroundTimestamp)
    }
}
