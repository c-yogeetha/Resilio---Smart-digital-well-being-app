package com.team.wellbeing.ai

/** Self-reported main purpose of today's phone use (one chip on the check-in screen). */
enum class Purpose { STUDY, MIXED, LEISURE, UNKNOWN }

enum class Status { OK, INSUFFICIENT_DATA }

/** User-defined limits. Editable on the Insights screen (maxReductionMin) or defaults. */
data class UserConstraints(
    val maxReductionMin: Int = 15,        // user's own cap on any suggested reduction
    val protectStudyUse: Boolean = true,  // never suggest cutting usage the user marked as study
    val sleepTargetHours: Double = 7.0    // user's own sleep target
)

/** Everything the engine needs. null = not available (never guessed). */
data class AdviceInput(
    val screenTimeHours: Double?,   // total phone foreground time today
    val lateNightMinutes: Int?,     // phone foreground minutes in the late-night window
    val sleepHours: Double?,        // 0..24
    val sleepQuality: Int?,         // 1 (poor) .. 5 (good)
    val stress: Int?,               // 1..10 self-report
    val mainPurpose: Purpose = Purpose.UNKNOWN,
    val usageSource: String = "NONE", // LIVE | MANUAL | DEMO | NONE (display only)
    val constraints: UserConstraints = UserConstraints(),
    val flaggedLateNightMinutes: Int? = null // reviewed as unintentional or non-productive

)

data class Recommendation(
    val id: String,            // C0..C6
    val action: String,        // what to try
    val reductionMin: Int,     // 0 when no reduction is suggested
    val explanation: String    // why, with the actual numbers
)

data class Rejected(val candidateId: String, val reason: String)

data class AdviceOutput(
    val status: Status,
    val insights: List<String>,
    val recommendation: Recommendation?,
    val rejected: List<Rejected>,
    val trace: List<String>,          // facts derived + rules fired + selection steps
    val missingInputs: List<String>,
    val disclaimer: String
)

const val DISCLAIMER =
    "This is an association-based suggestion for reflection. It is not a diagnosis or medical advice."
