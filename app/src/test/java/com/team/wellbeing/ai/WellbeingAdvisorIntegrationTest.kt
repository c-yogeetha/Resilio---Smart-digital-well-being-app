package com.team.wellbeing.ai

import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.UsageObservationStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WellbeingAdvisorIntegrationTest {
    @Test
    fun mapsSavedRecordIntoAdvisorInputsWithoutChangingUnits() {
        val input = WellbeingAdvisor.toAdviceInput(
            DailyWellbeingRecord(
                dateKey = "2026-11-30",
                screenTimeMillis = 6L * 60L * 60L * 1000L,
                stressLevel = 8,
                sleepMinutes = 330,
                sleepQuality = 2,
                usageObservationStatus = UsageObservationStatus.COMPLETE,
                lateNightPhoneMinutes = 85,
                mainPhonePurpose = PhoneUsePurpose.LEISURE
            )
        )

        assertEquals(6.0, input.screenTimeHours!!, 0.000001)
        assertEquals(85, input.lateNightMinutes)
        assertEquals(5.5, input.sleepHours!!, 0.000001)
        assertEquals(2, input.sleepQuality)
        assertEquals(8, input.stress)
        assertEquals(Purpose.LEISURE, input.mainPurpose)
        assertEquals("LIVE", input.usageSource)
    }

    @Test
    fun unverifiedLegacyScreenTimeIsNotUsedAsEvidence() {
        val input = WellbeingAdvisor.toAdviceInput(
            DailyWellbeingRecord(
                dateKey = "2026-11-29",
                screenTimeMillis = 9L * 60L * 60L * 1000L,
                stressLevel = 4,
                sleepMinutes = 480,
                sleepQuality = 4,
                usageObservationStatus = UsageObservationStatus.LEGACY_UNVERIFIED,
                lateNightPhoneMinutes = 10,
                mainPhonePurpose = PhoneUsePurpose.LEISURE
            )
        )

        assertNull(input.screenTimeHours)
        assertEquals("NONE", input.usageSource)
    }

    @Test
    fun fullLateNightShortSleepPatternProducesTheEngineRecommendation() {
        val result = WellbeingAdvisor.evaluate(
            DailyWellbeingRecord(
                dateKey = "2026-11-30",
                screenTimeMillis = 22_320_000L,
                stressLevel = 7,
                sleepMinutes = 348,
                sleepQuality = 2,
                usageObservationStatus = UsageObservationStatus.PARTIAL,
                lateNightPhoneMinutes = 85,
                mainPhonePurpose = PhoneUsePurpose.LEISURE
            )
        )

        assertEquals("2026-11-30", result.dateKey)
        assertEquals(Status.OK, result.advice.status)
        assertEquals("C1", result.advice.recommendation!!.id)
        assertTrue(result.advice.recommendation!!.explanation.contains("85"))
        assertTrue(result.advice.disclaimer.isNotBlank())
    }

    @Test
    fun studyPurposeProtectsStudyUseAndFallsBackToSleepSuggestion() {
        val result = WellbeingAdvisor.evaluate(
            DailyWellbeingRecord(
                dateKey = "2026-11-30",
                screenTimeMillis = 7L * 60L * 60L * 1000L,
                stressLevel = 4,
                sleepMinutes = 330,
                sleepQuality = 3,
                usageObservationStatus = UsageObservationStatus.COMPLETE,
                lateNightPhoneMinutes = 85,
                mainPhonePurpose = PhoneUsePurpose.STUDY
            )
        )

        assertEquals("C2", result.advice.recommendation!!.id)
        assertTrue(result.advice.rejected.any { it.candidateId == "C1" && it.reason.contains("study") })
    }

    @Test
    fun intentionalButNonProductiveLateNightUseIsFlaggedByAdvisor() {
        val result = WellbeingAdvisor.evaluate(
            DailyWellbeingRecord(
                dateKey = "2026-11-30", screenTimeMillis = 4L * 60L * 60L * 1000L,
                stressLevel = 4, sleepMinutes = 450, sleepQuality = 4,
                usageObservationStatus = UsageObservationStatus.COMPLETE,
                mainPhonePurpose = PhoneUsePurpose.MIXED
            ),
            lateNightMinutesOverride = 95,
            flaggedLateNightMinutes = 35
        )

        assertEquals("C7", result.advice.recommendation!!.id)
        assertTrue(result.advice.recommendation!!.explanation.contains("35"))
        assertTrue(result.advice.insights.any { it.contains("non-productive") })
    }

    @Test
    fun unavailableDataRemainsMissingAndDoesNotCreateARecommendationFromGuesses() {
        val result = WellbeingAdvisor.evaluate(null)

        assertNull(result.dateKey)
        assertEquals(Status.INSUFFICIENT_DATA, result.advice.status)
        assertEquals("C0", result.advice.recommendation!!.id)
        assertTrue(result.advice.missingInputs.containsAll(listOf(
            "screen time", "late-night phone usage", "sleep hours", "stress rating"
        )))
        assertFalse(result.advice.trace.any { it.contains("FACT HighUsage") })
    }
}
