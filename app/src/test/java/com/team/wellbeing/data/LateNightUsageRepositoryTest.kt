package com.team.wellbeing.data

import android.app.usage.UsageEvents
import org.junit.Assert.assertEquals
import org.junit.Test

class LateNightUsageRepositoryTest {
    @Test
    fun aggregatesForegroundTimePerAppAndExcludesResilio() {
        val start = 1_000_000L
        val events = listOf(
            LateNightUsageEvent(start + 10_000L, UsageEvents.Event.ACTIVITY_RESUMED, "study.app", "Main"),
            LateNightUsageEvent(start + 70_000L, UsageEvents.Event.ACTIVITY_PAUSED, "study.app", "Main"),
            LateNightUsageEvent(start + 80_000L, UsageEvents.Event.ACTIVITY_RESUMED, "video.app", "Main"),
            LateNightUsageEvent(start + 140_000L, UsageEvents.Event.ACTIVITY_PAUSED, "video.app", "Main"),
            LateNightUsageEvent(start + 150_000L, UsageEvents.Event.ACTIVITY_RESUMED, "com.team.wellbeing", "Main")
        )

        val actual = aggregateLateNightUsage(events, start, start + 200_000L, "com.team.wellbeing")

        assertEquals(60_000L, actual["study.app"])
        assertEquals(60_000L, actual["video.app"])
        assertEquals(false, actual.containsKey("com.team.wellbeing"))
    }
    @Test
    fun previousNightWindowUsesLocalNightAndMorningDateKey() {
        val zone = java.time.ZoneId.of("Asia/Kolkata")
        val now = java.time.LocalDateTime.of(2026, 11, 30, 9, 0).atZone(zone).toInstant().toEpochMilli()
        val (dateKey, start, end) = LateNightUsageRepository.previousNightWindow(now, zone)
        assertEquals("2026-11-30", dateKey)
        assertEquals(java.time.LocalDateTime.of(2026, 11, 29, 22, 30).atZone(zone).toInstant().toEpochMilli(), start)
        assertEquals(java.time.LocalDateTime.of(2026, 11, 30, 5, 0).atZone(zone).toInstant().toEpochMilli(), end)
    }

}
