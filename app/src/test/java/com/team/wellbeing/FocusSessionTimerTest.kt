package com.team.wellbeing

import com.team.wellbeing.data.FocusSessionTimer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FocusSessionTimerTest {
    @Test
    fun countdownStartsAtTwentyFiveMinutes() {
        assertEquals("25:00", FocusSessionTimer.formatCountdown(FocusSessionTimer.DEFAULT_DURATION_MILLIS))
    }

    @Test
    fun formatsRemainingMinutesAndSeconds() {
        assertEquals("04:09", FocusSessionTimer.formatCountdown(249_000L))
    }

    @Test
    fun roundsUpPartialSecondSoTimerDoesNotShowZeroEarly() {
        assertEquals("00:01", FocusSessionTimer.formatCountdown(1L))
    }

    @Test
    fun clampsNegativeRemainingTimeToZero() {
        assertEquals("00:00", FocusSessionTimer.formatCountdown(-10L))
    }

    @Test
    fun supportsThreeMinuteTestDuration() {
        assertEquals(180_000L, FocusSessionTimer.durationMillis(3))
    }

    @Test
    fun customDurationIsClampedToSupportedRange() {
        assertEquals(60_000L, FocusSessionTimer.durationMillis(0))
        assertEquals(3_600_000L, FocusSessionTimer.durationMillis(120))
    }

    @Test
    fun calculatesRemainingTimeFromMonotonicDeadline() {
        assertEquals(
            12_000L,
            FocusSessionTimer.remainingMillis(deadlineElapsedMillis = 50_000L, nowElapsedMillis = 38_000L)
        )
        assertEquals(
            0L,
            FocusSessionTimer.remainingMillis(deadlineElapsedMillis = 30_000L, nowElapsedMillis = 38_000L)
        )
    }

    @Test
    fun progressMovesFromZeroToOne() {
        assertEquals(0f, FocusSessionTimer.progress(FocusSessionTimer.DEFAULT_DURATION_MILLIS))
        assertEquals(0.5f, FocusSessionTimer.progress(FocusSessionTimer.DEFAULT_DURATION_MILLIS / 2L))
        assertEquals(1f, FocusSessionTimer.progress(0L))
    }

    @Test
    fun progressClampsOutOfRangeInputs() {
        assertEquals(0f, FocusSessionTimer.progress(Long.MAX_VALUE))
        assertEquals(1f, FocusSessionTimer.progress(-1L))
        assertTrue(FocusSessionTimer.progress(1L, totalMillis = 0L) in 0f..1f)
    }
}
