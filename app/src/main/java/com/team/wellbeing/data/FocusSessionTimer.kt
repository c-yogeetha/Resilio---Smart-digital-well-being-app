package com.team.wellbeing.data

import java.util.Locale

/** Countdown calculations for Resilio's configurable focus session. */
object FocusSessionTimer {
    const val DEFAULT_DURATION_MINUTES = 25
    const val MIN_DURATION_MINUTES = 1
    const val MAX_DURATION_MINUTES = 60
    const val DEFAULT_DURATION_MILLIS = DEFAULT_DURATION_MINUTES * 60L * 1_000L

    fun durationMillis(minutes: Int): Long =
        minutes.coerceIn(MIN_DURATION_MINUTES, MAX_DURATION_MINUTES) * 60L * 1_000L

    fun remainingMillis(deadlineElapsedMillis: Long, nowElapsedMillis: Long): Long =
        (deadlineElapsedMillis - nowElapsedMillis).coerceAtLeast(0L)

    fun progress(
        remainingMillis: Long,
        totalMillis: Long = DEFAULT_DURATION_MILLIS
    ): Float {
        val total = totalMillis.coerceAtLeast(1L)
        val remaining = remainingMillis.coerceIn(0L, total)
        return (1f - remaining.toFloat() / total.toFloat()).coerceIn(0f, 1f)
    }

    fun formatCountdown(remainingMillis: Long): String {
        val totalSeconds = (remainingMillis.coerceAtLeast(0L) + 999L) / 1_000L
        val minutes = totalSeconds / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.ROOT, "%02d:%02d", minutes, seconds)
    }
}
