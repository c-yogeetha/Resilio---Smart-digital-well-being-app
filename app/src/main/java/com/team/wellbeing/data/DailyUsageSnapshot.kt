package com.team.wellbeing.data

enum class UsageObservationStatus {
    /** Positive result for an elapsed local day; Android does not guarantee complete retention. */
    COMPLETE,
    /** Positive result for the current, necessarily incomplete local day. */
    PARTIAL,
    /** Preserved from a database version that did not record collection status. */
    LEGACY_UNVERIFIED
}

enum class UsageCollectionStatus {
    COMPLETE,
    PARTIAL,
    UNAVAILABLE
}

/** A privacy-preserving daily aggregate. Individual app names are never stored. */
data class DailyUsageSnapshot(
    val dateKey: String,
    val totalForegroundMillis: Long,
    val appsWithUsage: Int,
    val sampledAtMillis: Long,
    val observationStatus: UsageObservationStatus = UsageObservationStatus.LEGACY_UNVERIFIED
)

/** A day assembled from the usage aggregate and the user's optional check-in. */
data class DailyWellbeingRecord(
    val dateKey: String,
    val screenTimeMillis: Long?,
    val stressLevel: Int?,
    val sleepMinutes: Int?,
    val sleepQuality: Int?,
    val usageObservationStatus: UsageObservationStatus? = null,
    val lateNightPhoneMinutes: Int? = null,
    val mainPhonePurpose: PhoneUsePurpose = PhoneUsePurpose.UNKNOWN
)

data class UsageCoverageSummary(
    val windowStartDateKey: String,
    val todayDateKey: String,
    val expectedCompletedDays: Int,
    val observedCompletedDays: Int,
    val missingDateKeys: List<String>,
    val hasUsageAccess: Boolean,
    val usageStatsServiceAvailable: Boolean,
    val todayStatus: UsageCollectionStatus
) {
    val isHistoryComplete: Boolean
        get() = missingDateKeys.isEmpty()
}


/** Most recent dates containing at least one self-reported check-in value, oldest first. */
fun recentCheckInRecords(
    records: List<DailyWellbeingRecord>,
    limit: Int = 7
): List<DailyWellbeingRecord> {
    if (limit <= 0) return emptyList()
    return records
        .filter { it.sleepMinutes != null || it.stressLevel != null || it.sleepQuality != null }
        .distinctBy { it.dateKey }
        .sortedByDescending { it.dateKey }
        .take(limit)
        .reversed()
}

data class WellbeingRecommendation(
    val title: String,
    val explanation: String,
    val action: String
)

data class WellbeingInsights(
    val records: List<DailyWellbeingRecord>,
    val averageScreenTimeMillis: Long?,
    val averageSleepMinutes: Int?,
    val averageStress: Float?,
    val averageSleepQuality: Float?,
    val screenTimeDays: Int,
    val checkInDays: Int,
    val matchedDays: Int,
    val patternSummary: String,
    val recommendations: List<WellbeingRecommendation>
) {
    companion object {
        fun empty() = WellbeingInsights(
            records = emptyList(),
            averageScreenTimeMillis = null,
            averageSleepMinutes = null,
            averageStress = null,
            averageSleepQuality = null,
            screenTimeDays = 0,
            checkInDays = 0,
            matchedDays = 0,
            patternSummary = "Your personal pattern will appear after you have logged data across at least four days.",
            recommendations = listOf(
                WellbeingRecommendation(
                    title = "Build your baseline",
                    explanation = "Resilio needs a few days of screen-time totals and optional sleep and stress check-ins before it can compare your own patterns.",
                    action = "Record a daily check-in and keep Usage Access enabled."
                )
            )
        )
    }
}
