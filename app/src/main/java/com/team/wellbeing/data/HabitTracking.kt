package com.team.wellbeing.data

data class HabitDefinition(
    val id: String,
    val title: String,
    val description: String,
    val suggestedDuration: String,
    val isFocusLinked: Boolean = false
)

data class FocusTask(
    val id: Long,
    val title: String,
    val isCompleted: Boolean,
    val scheduledAtMillis: Long? = null,
    val durationMinutes: Int = FocusSessionTimer.DEFAULT_DURATION_MINUTES,
    val sessionStartedAtMillis: Long? = null,
    val sessionCompletedAtMillis: Long? = null
)

object HabitCatalog {
    val all: List<HabitDefinition> = listOf(
        HabitDefinition("focused_session", "Complete a focus session", "Start the Focus Session timer on Home. Resilio marks this practice complete when the timer finishes.", "Use the Home timer · 1–60 min", true),
        HabitDefinition("phone_free_pause", "Take a phone-free pause", "Choose a short offline activity: stretch, walk, read or simply rest.", "20 minutes"),
        HabitDefinition("evening_wind_down", "Create an evening wind-down", "Set your phone aside before bed and choose a calmer activity.", "30 minutes")
    )
}
