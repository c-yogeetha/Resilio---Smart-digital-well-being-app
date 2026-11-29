package com.team.wellbeing.data

/**
 * Small, optional daily actions the user can track locally.
 * Completion is recorded per local calendar day; the catalogue itself is static.
 */
data class HabitDefinition(
    val id: String,
    val title: String,
    val description: String,
    val suggestedDuration: String
)

object HabitCatalog {
    val all: List<HabitDefinition> = listOf(
        HabitDefinition(
            id = "focused_session",
            title = "Complete a focus session",
            description = "Start the Focus Session timer on Home. Resilio marks this habit complete when the timer finishes.",
            suggestedDuration = "Use the Home timer · 1–60 min"
        ),
        HabitDefinition(
            id = "phone_free_pause",
            title = "Take a phone-free pause",
            description = "Choose a short offline activity: stretch, walk, read or simply rest.",
            suggestedDuration = "20 minutes"
        ),
        HabitDefinition(
            id = "evening_wind_down",
            title = "Create an evening wind-down",
            description = "Set your phone aside before bed and choose a calmer activity.",
            suggestedDuration = "30 minutes"
        )
    )
}
