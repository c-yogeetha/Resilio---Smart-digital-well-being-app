package com.team.wellbeing

import android.app.usage.UsageEvents
import com.team.wellbeing.data.ForegroundUsageEvent
import com.team.wellbeing.data.UsageStatsRepository
import com.team.wellbeing.data.summarizeForegroundUsage
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageStatsFormattingTest {
    @Test
    fun formatsMinutesBelowOneHour() {
        assertEquals("42 min", UsageStatsRepository.formatDuration(42L * 60_000L))
    }

    @Test
    fun formatsWholeHours() {
        assertEquals("2h 0m", UsageStatsRepository.formatDuration(120L * 60_000L))
    }

    @Test
    fun formatsHoursAndRemainingMinutes() {
        assertEquals("1h 35m", UsageStatsRepository.formatDuration(95L * 60_000L))
    }

    @Test
    fun overlappingActivitySessionsAreCountedOnlyOnce() {
        val summary = summarizeForegroundUsage(
            events = listOf(
                event(1_000L, UsageEvents.Event.ACTIVITY_RESUMED, "app.one"),
                event(2_000L, UsageEvents.Event.ACTIVITY_RESUMED, "app.two"),
                event(4_000L, UsageEvents.Event.ACTIVITY_PAUSED, "app.one"),
                event(5_000L, UsageEvents.Event.ACTIVITY_PAUSED, "app.two")
            ),
            startOfDayMillis = 0L,
            endMillis = 6_000L,
            excludedPackageName = "com.team.wellbeing"
        )

        assertEquals(4_000L, summary.totalForegroundMillis)
        assertEquals(2, summary.appsWithUsage)
    }

    @Test
    fun sequentialActivitySessionsAreAdded() {
        val summary = summarizeForegroundUsage(
            events = listOf(
                event(1_000L, UsageEvents.Event.ACTIVITY_RESUMED, "app.one"),
                event(2_000L, UsageEvents.Event.ACTIVITY_PAUSED, "app.one"),
                event(3_000L, UsageEvents.Event.ACTIVITY_RESUMED, "app.two"),
                event(4_000L, UsageEvents.Event.ACTIVITY_PAUSED, "app.two")
            ),
            startOfDayMillis = 0L,
            endMillis = 5_000L,
            excludedPackageName = "com.team.wellbeing"
        )

        assertEquals(2_000L, summary.totalForegroundMillis)
        assertEquals(2, summary.appsWithUsage)
    }

    @Test
    fun carriesAnOpenActivityAcrossMidnightAndClipsAtDayStart() {
        val summary = summarizeForegroundUsage(
            events = listOf(
                event(9_000L, UsageEvents.Event.ACTIVITY_RESUMED, "app.one"),
                event(12_000L, UsageEvents.Event.ACTIVITY_PAUSED, "app.one")
            ),
            startOfDayMillis = 10_000L,
            endMillis = 15_000L,
            excludedPackageName = "com.team.wellbeing"
        )

        assertEquals(2_000L, summary.totalForegroundMillis)
        assertEquals(1, summary.appsWithUsage)
    }

    @Test
    fun excludesResilioFromScreenTimeAndAppCount() {
        val summary = summarizeForegroundUsage(
            events = listOf(
                event(1_000L, UsageEvents.Event.ACTIVITY_RESUMED, "com.team.wellbeing"),
                event(4_000L, UsageEvents.Event.ACTIVITY_PAUSED, "com.team.wellbeing")
            ),
            startOfDayMillis = 0L,
            endMillis = 5_000L,
            excludedPackageName = "com.team.wellbeing"
        )

        assertEquals(0L, summary.totalForegroundMillis)
        assertEquals(0, summary.appsWithUsage)
    }

    @Test
    fun screenTurningOffClosesTheCurrentForegroundInterval() {
        val summary = summarizeForegroundUsage(
            events = listOf(
                event(1_000L, UsageEvents.Event.ACTIVITY_RESUMED, "app.one"),
                event(2_500L, UsageEvents.Event.SCREEN_NON_INTERACTIVE, "android"),
                event(2_600L, UsageEvents.Event.ACTIVITY_PAUSED, "app.one"),
                event(3_000L, UsageEvents.Event.ACTIVITY_RESUMED, "app.one"),
                event(4_000L, UsageEvents.Event.ACTIVITY_PAUSED, "app.one")
            ),
            startOfDayMillis = 0L,
            endMillis = 5_000L,
            excludedPackageName = "com.team.wellbeing"
        )

        assertEquals(2_500L, summary.totalForegroundMillis)
        assertEquals(1, summary.appsWithUsage)
    }

    @Test
    fun includesAnActivityThatIsStillForegroundWhenSnapshotIsTaken() {
        val summary = summarizeForegroundUsage(
            events = listOf(
                event(1_000L, UsageEvents.Event.ACTIVITY_RESUMED, "app.one")
            ),
            startOfDayMillis = 0L,
            endMillis = 5_000L,
            excludedPackageName = "com.team.wellbeing"
        )

        assertEquals(4_000L, summary.totalForegroundMillis)
        assertEquals(1, summary.appsWithUsage)
    }

    @Test
    fun clampsNegativeDurationsToZero() {
        assertEquals("0 min", UsageStatsRepository.formatDuration(-1L))
    }

    private fun event(
        timestamp: Long,
        type: Int,
        packageName: String,
        className: String = "MainActivity"
    ) = ForegroundUsageEvent(
        timestampMillis = timestamp,
        eventType = type,
        packageName = packageName,
        className = className
    )
}
