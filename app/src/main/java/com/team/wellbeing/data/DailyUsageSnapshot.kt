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

/**
 * A per-day aggregate. App identities and app-level durations, when collected,
 * are stored separately in AppDailyUsage rows rather than in this snapshot.
 */
data class DailyUsageSnapshot(
    val dateKey: String,
    val totalForegroundMillis: Long,
    val appsWithUsage: Int,
    val sampledAtMillis: Long,
    val observationStatus: UsageObservationStatus = UsageObservationStatus.LEGACY_UNVERIFIED,
    val collectorVersion: Int = 1,
    val unlockCount: Int? = null,
    val firstUseMinute: Int? = null,
    val lastUseMinute: Int? = null,
    val longestSessionMillis: Long? = null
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
    val mainPhonePurpose: PhoneUsePurpose = PhoneUsePurpose.UNKNOWN,
    val collectorVersion: Int? = null,
    val unlockCount: Int? = null,
    val firstUseMinute: Int? = null,
    val lastUseMinute: Int? = null,
    val longestSessionMillis: Long? = null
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

data class WellbeingPatternSection(
    val title: String,
    val points: List<String>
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
    val patternSections: List<WellbeingPatternSection> = emptyList(),
    val recommendations: List<WellbeingRecommendation>,
    val sleepDays: Int = 0,
    val stressDays: Int = 0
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


/** Per-app daily attribution. Package names and labels remain on-device. */
data class AppDailyUsage(
    val dateKey: String,
    val packageName: String,
    val appLabel: String,
    val category: String?,
    val foregroundMillis: Long
)

/** One local-clock hour's foreground usage total. */
data class HourlyUsage(
    val dateKey: String,
    val hour: Int,
    val foregroundMillis: Long
)
