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
            id = "phone_free_pause",
            title = "Take a phone-free pause",
            description = "Choose a short offline activity: stretch, walk, read or simply rest.",
            suggestedDuration = "20 minutes"
        ),
        HabitDefinition(
            id = "focused_session",
            title = "Protect one focus session",
            description = "Work on one chosen task with non-essential notifications muted.",
            suggestedDuration = "25 minutes"
        ),
        HabitDefinition(
            id = "evening_wind_down",
            title = "Create an evening wind-down",
            description = "Set your phone aside before bed and choose a calmer activity.",
            suggestedDuration = "30 minutes"
        )
    )
}
