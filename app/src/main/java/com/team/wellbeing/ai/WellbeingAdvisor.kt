package com.team.wellbeing.ai

import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.UsageObservationStatus

/** Result shown in Insights, tied to the date of the source record. */
data class WellbeingAdvisorResult(
    val dateKey: String?,
    val usageObservationStatus: UsageObservationStatus?,
    val advice: AdviceOutput
)

/**
 * Adapts Resilio's persisted local data to the rule engine's input contract.
 * Missing values stay null; legacy/unverified usage totals are not treated as live evidence.
 */
object WellbeingAdvisor {
    private const val MILLIS_PER_HOUR = 60.0 * 60.0 * 1000.0

    fun evaluate(
        record: DailyWellbeingRecord?,
        lateNightMinutesOverride: Int? = null,
        flaggedLateNightMinutes: Int? = null
    ): WellbeingAdvisorResult {
        return WellbeingAdvisorResult(
            dateKey = record?.dateKey,
            usageObservationStatus = record?.usageObservationStatus,
            advice = advise(toAdviceInput(record, lateNightMinutesOverride, flaggedLateNightMinutes))
        )
    }

    internal fun toAdviceInput(
        record: DailyWellbeingRecord?,
        lateNightMinutesOverride: Int? = null,
        flaggedLateNightMinutes: Int? = null
    ): AdviceInput {
        val usageIsVerified = record?.usageObservationStatus in setOf(
            UsageObservationStatus.COMPLETE,
            UsageObservationStatus.PARTIAL
        )
        val screenTimeHours = record?.screenTimeMillis
            ?.takeIf { usageIsVerified }
            ?.div(MILLIS_PER_HOUR)

        return AdviceInput(
            screenTimeHours = screenTimeHours,
            lateNightMinutes = lateNightMinutesOverride ?: record?.lateNightPhoneMinutes,
            sleepHours = record?.sleepMinutes?.div(60.0),
            sleepQuality = record?.sleepQuality,
            stress = record?.stressLevel,
            mainPurpose = record?.mainPhonePurpose.toAdvisorPurpose(),
            usageSource = if (screenTimeHours != null) "LIVE" else "NONE",
            flaggedLateNightMinutes = flaggedLateNightMinutes
        )
    }

    private fun PhoneUsePurpose?.toAdvisorPurpose(): Purpose = when (this) {
        PhoneUsePurpose.STUDY -> Purpose.STUDY
        PhoneUsePurpose.MIXED -> Purpose.MIXED
        PhoneUsePurpose.LEISURE -> Purpose.LEISURE
        PhoneUsePurpose.UNKNOWN, null -> Purpose.UNKNOWN
    }
}
