package com.team.wellbeing.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * One self-reported check-in per local calendar day.
 * Sleep is manually entered; it is not inferred from phone activity.
 */
data class DailyCheckIn(
    val dateKey: String,
    val stressLevel: Int,
    val sleepMinutes: Int,
    val sleepQuality: Int,
    val updatedAtMillis: Long
)

fun localDateKey(timeMillis: Long = System.currentTimeMillis()): String =
    SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(timeMillis))

fun formatSleepDuration(minutes: Int): String {
    val safeMinutes = minutes.coerceAtLeast(0)
    val hours = safeMinutes / 60
    val remainingMinutes = safeMinutes % 60
    return if (remainingMinutes == 0) "${hours}h" else "${hours}h ${remainingMinutes}m"
}
