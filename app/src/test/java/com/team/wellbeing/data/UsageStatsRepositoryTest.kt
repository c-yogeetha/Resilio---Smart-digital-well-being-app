package com.team.wellbeing.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class UsageStatsRepositoryTest {
    @Test
    fun dayWindowsUseLocalMidnightsAndEndTodayAtTheRequestedInstant() {
        val zone = ZoneId.of("America/New_York")
        val now = LocalDateTime.of(2024, 3, 12, 12, 30)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()

        val windows = UsageStatsRepository.buildDayWindows(now, 2, zone)

        assertEquals(
            listOf(
                LocalDate.parse("2024-03-10"),
                LocalDate.parse("2024-03-11"),
                LocalDate.parse("2024-03-12")
            ),
            windows.map { it.date }
        )
        assertEquals(23 * 60 * 60 * 1000L, windows[0].endExclusiveMillis - windows[0].startInclusiveMillis)
        assertEquals(24 * 60 * 60 * 1000L, windows[1].endExclusiveMillis - windows[1].startInclusiveMillis)
        assertEquals(now, windows.last().endExclusiveMillis)
        assertTrue(windows.dropLast(1).all { it.isCompletedDay })
        assertFalse(windows.last().isCompletedDay)
    }

    @Test
    fun autumnDayWindowAccountsForDaylightSavingTime() {
        val zone = ZoneId.of("America/New_York")
        val day = LocalDate.parse("2024-11-03")
        val now = day.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()

        val windows = UsageStatsRepository.buildDayWindows(now, 2, zone)

        assertEquals(25 * 60 * 60 * 1000L, windows.first().endExclusiveMillis - windows.first().startInclusiveMillis)
    }

    @Test
    fun collectorQueriesEachDateAndOmitsEmptyOrInvalidUsage() {
        val zone = ZoneId.of("UTC")
        val now = Instant.parse("2024-01-03T12:00:00Z").toEpochMilli()
        val calls = mutableListOf<Pair<Long, Long>>()

        val result = UsageStatsRepository.collectDailyUsage(
            nowMillis = now,
            lookbackDays = 2,
            zoneId = zone,
            packageName = "com.resilio",
            hasUsageAccess = true,
            usageStatsServiceAvailable = true
        ) { start, end ->
            calls += start to end
            when (Instant.ofEpochMilli(start).atZone(zone).toLocalDate()) {
                LocalDate.parse("2024-01-01") -> listOf(
                    PackageUsage("com.app.one", 400L),
                    PackageUsage("com.app.one", 600L),
                    PackageUsage("com.resilio", 5_000L),
                    PackageUsage("com.invalid", -1L)
                )
                LocalDate.parse("2024-01-02") -> emptyList()
                else -> listOf(PackageUsage("com.app.two", 200L))
            }
        }

        assertEquals(3, calls.size)
        assertEquals(calls.distinct().size, calls.size)
        assertEquals(
            calls.map { it.second }.dropLast(1),
            calls.drop(1).map { it.first }
        )
        assertEquals(now, calls.last().second)
        assertEquals(listOf("2024-01-01", "2024-01-03"), result.observations.map { it.dateKey })
        assertEquals(1_000L, result.observations.first().totalForegroundMillis)
        assertEquals(1, result.observations.first().appsWithUsage)
        assertEquals(UsageObservationStatus.COMPLETE, result.observations.first().observationStatus)
        assertEquals(UsageObservationStatus.PARTIAL, result.observations.last().observationStatus)
        assertEquals(UsageCollectionStatus.PARTIAL, result.todayStatus)
    }

    @Test
    fun eventCollectorCalculatesEachHistoricalDaySeparatelyAcrossMidnight() {
        val zone = ZoneId.of("UTC")
        val dayOne = LocalDate.parse("2024-01-01").atStartOfDay(zone).toInstant().toEpochMilli()
        val now = dayOne + 2L * 24L * 60L * 60L * 1000L + 12L * 60L * 60L * 1000L
        val events = listOf(
            ForegroundUsageEvent(dayOne + 23L * 60L * 60L * 1000L, android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED, "com.app.one", "A"),
            ForegroundUsageEvent(dayOne + 25L * 60L * 60L * 1000L, android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED, "com.app.one", "A"),
            ForegroundUsageEvent(dayOne + 26L * 60L * 60L * 1000L, android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED, "com.app.two", "B"),
            ForegroundUsageEvent(dayOne + 27L * 60L * 60L * 1000L, android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED, "com.app.two", "B")
        )
        val queryRanges = mutableListOf<Pair<Long, Long>>()

        val result = UsageStatsRepository.collectDailyUsageFromEvents(
            nowMillis = now,
            lookbackDays = 2,
            zoneId = zone,
            packageName = "com.resilio",
            hasUsageAccess = true,
            usageStatsServiceAvailable = true
        ) { start, end ->
            queryRanges += start to end
            events.filter { it.timestampMillis >= start && it.timestampMillis < end }
        }

        assertEquals(listOf("2024-01-01", "2024-01-02", "2024-01-03"), result.observations.map { it.dateKey })
        assertEquals(60L * 60L * 1000L, result.observations[0].totalForegroundMillis)
        assertEquals(2L * 60L * 60L * 1000L, result.observations[1].totalForegroundMillis)
        assertEquals(0L, result.observations[2].totalForegroundMillis)
        assertEquals(1, result.observations[0].appsWithUsage)
        assertEquals(2, result.observations[1].appsWithUsage)
        assertEquals(0, result.observations[2].appsWithUsage)
        assertEquals(1, queryRanges.size)
        assertEquals(dayOne - 24L * 60L * 60L * 1000L, queryRanges.single().first)
        assertEquals(now, queryRanges.single().second)
        assertEquals(dayOne + 23L * 60L * 60L * 1000L, result.earliestEventTimestampMillis)
        assertEquals(UsageObservationStatus.PARTIAL, result.observations[0].observationStatus)
        assertEquals(UsageObservationStatus.COMPLETE, result.observations[1].observationStatus)
        assertEquals(UsageObservationStatus.PARTIAL, result.observations[2].observationStatus)
    }

    @Test
    fun nonEmptyEventQueryRecordsCoveredDaysWithZeroForegroundUsage() {
        val zone = ZoneId.of("UTC")
        val dayOne = LocalDate.parse("2024-01-01").atStartOfDay(zone).toInstant().toEpochMilli()
        val now = dayOne + 2L * 24L * 60L * 60L * 1000L + 12L * 60L * 60L * 1000L

        val result = UsageStatsRepository.collectDailyUsageFromEvents(
            nowMillis = now,
            lookbackDays = 2,
            zoneId = zone,
            packageName = "com.resilio",
            hasUsageAccess = true,
            usageStatsServiceAvailable = true
        ) { _, _ ->
            listOf(
                ForegroundUsageEvent(
                    dayOne + 23L * 60L * 60L * 1000L,
                    android.app.usage.UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                    "android"
                )
            )
        }

        assertEquals(listOf("2024-01-01", "2024-01-02", "2024-01-03"), result.observations.map { it.dateKey })
        assertTrue(result.observations.all { it.totalForegroundMillis == 0L && it.appsWithUsage == 0 })
        assertEquals(UsageObservationStatus.PARTIAL, result.observations[0].observationStatus)
        assertEquals(UsageObservationStatus.COMPLETE, result.observations[1].observationStatus)
        assertEquals(UsageObservationStatus.PARTIAL, result.observations[2].observationStatus)
    }

    @Test
    fun eventCollectorDoesNotCountResilioItselfOrDoubleCountOverlappingActivities() {
        val zone = ZoneId.of("UTC")
        val start = LocalDate.parse("2024-03-01").atStartOfDay(zone).toInstant().toEpochMilli()
        val events = listOf(
            ForegroundUsageEvent(start + 1_000L, android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED, "com.resilio", "Home"),
            ForegroundUsageEvent(start + 2_000L, android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED, "com.app", "A"),
            ForegroundUsageEvent(start + 3_000L, android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED, "com.app", "B"),
            ForegroundUsageEvent(start + 62_000L, android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED, "com.app", "A"),
            ForegroundUsageEvent(start + 122_000L, android.app.usage.UsageEvents.Event.ACTIVITY_PAUSED, "com.app", "B")
        )
        val result = UsageStatsRepository.collectDailyUsageFromEvents(
            nowMillis = start + 180_000L,
            lookbackDays = 0,
            zoneId = zone,
            packageName = "com.resilio",
            hasUsageAccess = true,
            usageStatsServiceAvailable = true
        ) { _, _ -> events }

        assertEquals(120_000L, result.todayObservation!!.totalForegroundMillis)
        assertEquals(1, result.todayObservation!!.appsWithUsage)
    }

    @Test
    fun emptyUsageIsUnavailableRatherThanAZeroObservation() {
        val result = UsageStatsRepository.collectDailyUsage(
            nowMillis = Instant.parse("2024-02-01T18:00:00Z").toEpochMilli(),
            lookbackDays = 1,
            zoneId = ZoneId.of("UTC"),
            packageName = "com.resilio",
            hasUsageAccess = true,
            usageStatsServiceAvailable = true
        ) { _, _ -> emptyList() }

        assertTrue(result.observations.isEmpty())
        assertEquals(UsageCollectionStatus.UNAVAILABLE, result.todayStatus)
    }

    @Test
    fun zeroForegroundStatsAreNotPersistableObservations() {
        val result = UsageStatsRepository.collectDailyUsage(
            nowMillis = Instant.parse("2024-02-01T18:00:00Z").toEpochMilli(),
            lookbackDays = 0,
            zoneId = ZoneId.of("UTC"),
            packageName = "com.resilio",
            hasUsageAccess = true,
            usageStatsServiceAvailable = true
        ) { _, _ -> listOf(PackageUsage("com.example", 0L)) }

        assertTrue(result.observations.isEmpty())
        assertEquals(UsageCollectionStatus.UNAVAILABLE, result.todayStatus)
    }

    @Test
    fun midnightDoesNotIssueAnEmptyCurrentDayQuery() {
        val now = LocalDate.parse("2024-02-01")
            .atStartOfDay(ZoneId.of("UTC"))
            .toInstant()
            .toEpochMilli()
        var queryCount = 0

        val result = UsageStatsRepository.collectDailyUsage(
            now, 0, ZoneId.of("UTC"), "com.resilio", true, true
        ) { _, _ ->
            queryCount++
            emptyList()
        }

        assertEquals(0, queryCount)
        assertTrue(result.observations.isEmpty())
        assertEquals(UsageCollectionStatus.UNAVAILABLE, result.todayStatus)
    }

    @Test
    fun permissionAndServiceUnavailableSkipAllQueries() {
        var queryCount = 0
        val now = Instant.parse("2024-02-01T18:00:00Z").toEpochMilli()

        val noPermission = UsageStatsRepository.collectDailyUsage(
            now, 2, ZoneId.of("UTC"), "com.resilio", false, false
        ) { _, _ ->
            queryCount++
            emptyList()
        }
        val noService = UsageStatsRepository.collectDailyUsage(
            now, 2, ZoneId.of("UTC"), "com.resilio", true, false
        ) { _, _ ->
            queryCount++
            emptyList()
        }

        assertEquals(0, queryCount)
        assertFalse(noPermission.hasUsageAccess)
        assertTrue(noPermission.observations.isEmpty())
        assertTrue(noService.hasUsageAccess)
        assertFalse(noService.usageStatsServiceAvailable)
        assertTrue(noService.observations.isEmpty())
        assertEquals(UsageCollectionStatus.UNAVAILABLE, noService.todayStatus)
    }

    @Test
    fun coverageCountsOnlyCompletedDatesAndReportsMissingDays() {
        val today = LocalDate.parse("2024-02-15")
        val collection = UsageStatsRepository.collectDailyUsage(
            nowMillis = today.atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(),
            lookbackDays = 3,
            zoneId = ZoneId.of("UTC"),
            packageName = "com.resilio",
            hasUsageAccess = true,
            usageStatsServiceAvailable = true
        ) { _, _ -> emptyList() }

        val coverage = UsageStatsRepository.summarizeCoverage(
            today = today,
            collection = collection,
            completeObservationDateKeys = setOf("2024-02-12", "2024-02-14")
        )

        assertEquals("2024-02-12", coverage.windowStartDateKey)
        assertEquals("2024-02-15", coverage.todayDateKey)
        assertEquals(3, coverage.expectedCompletedDays)
        assertEquals(2, coverage.observedCompletedDays)
        assertEquals(listOf("2024-02-13"), coverage.missingDateKeys)
        assertEquals(UsageCollectionStatus.UNAVAILABLE, coverage.todayStatus)
    }

    @Test
    fun collectionIsDeterministicAndRejectsOutOfBoundsLookback() {
        val now = Instant.parse("2024-04-04T12:00:00Z").toEpochMilli()
        val collect = {
            UsageStatsRepository.collectDailyUsage(
                now, 1, ZoneId.of("UTC"), "com.resilio", true, true
            ) { start, _ ->
                if (Instant.ofEpochMilli(start).atZone(ZoneId.of("UTC")).toLocalDate() ==
                    LocalDate.parse("2024-04-03")
                ) {
                    listOf(PackageUsage("com.example", 123L))
                } else {
                    emptyList()
                }
            }
        }

        assertEquals(collect(), collect())
        assertThrows(IllegalArgumentException::class.java) {
            UsageStatsRepository.buildDayWindows(now, -1, ZoneId.of("UTC"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            UsageStatsRepository.buildDayWindows(
                now,
                UsageStatsRepository.MAX_HISTORICAL_LOOKBACK_DAYS + 1,
                ZoneId.of("UTC")
            )
        }
    }
}
