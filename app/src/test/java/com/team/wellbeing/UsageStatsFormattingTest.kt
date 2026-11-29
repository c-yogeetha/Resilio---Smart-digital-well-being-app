package com.team.wellbeing

import com.team.wellbeing.data.UsageStatsRepository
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
    fun clampsNegativeDurationsToZero() {
        assertEquals("0 min", UsageStatsRepository.formatDuration(-1L))
    }
}
