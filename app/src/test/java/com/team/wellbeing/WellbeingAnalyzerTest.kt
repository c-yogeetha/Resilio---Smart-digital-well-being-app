package com.team.wellbeing

import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.data.WellbeingAnalyzer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WellbeingAnalyzerTest {

    @Test
    fun avoidsDrawingPatternFromFewerThanFourMatchedDays() {
        val result = WellbeingAnalyzer.analyze(
            listOf(
                record("2026-11-29", 2, 4),
                record("2026-11-28", 3, 5),
                record("2026-11-27", 4, 6)
            )
        )

        assertEquals(3, result.matchedDays)
        assertTrue(result.patternSummary.contains("3 matched days"))
    }

    @Test
    fun showsAUsefulRecordedDataPictureBeforeFourMatchedDaysExist() {
        val result = WellbeingAnalyzer.analyze(
            listOf(
                DailyWellbeingRecord("2026-11-29", null, 8, 360, 2),
                DailyWellbeingRecord("2026-11-26", null, 7, 390, 3),
                DailyWellbeingRecord("2026-11-20", null, 5, 450, 4)
            ),
            referenceDate = java.time.LocalDate.parse("2026-11-30")
        )

        assertEquals(0, result.screenTimeDays)
        assertEquals(0, result.matchedDays)
        assertTrue(result.patternSummary.contains("Recorded-data picture"))
        assertTrue(result.patternSummary.contains("3 self-reported sleep entries"))
        assertTrue(result.patternSummary.contains("3 self-reported stress entries"))
        assertTrue(result.patternSummary.contains("average 6.7/10"))
        assertTrue(result.patternSummary.contains("not evidence"))
    }

    @Test
    fun incompleteScreenTimeDoesNotEnterEarlyVerifiedScreenTimeOverview() {
        val partial = DailyWellbeingRecord(
            dateKey = "2026-11-29",
            screenTimeMillis = 8L * 60L * 60L * 1000L,
            stressLevel = 6,
            sleepMinutes = 420,
            sleepQuality = 3,
            usageObservationStatus = UsageObservationStatus.PARTIAL
        )
        val result = WellbeingAnalyzer.analyze(listOf(partial), java.time.LocalDate.parse("2026-11-29"))

        assertFalse(result.patternSummary.contains("1 verified screen-time days"))
        assertTrue(result.patternSummary.contains("1 screen-time readings are incomplete lower bounds"))
        assertTrue(result.patternSummary.contains("1 self-reported sleep entries"))
    }

    @Test
    fun describesAnAssociationWithoutClaimingCause() {
        val result = WellbeingAnalyzer.analyze(
            listOf(
                record("2026-11-29", 6, 9, 360),
                record("2026-11-28", 5, 8, 390),
                record("2026-11-27", 1, 4, 480),
                record("2026-11-26", 2, 3, 450)
            )
        )

        assertTrue(result.patternSummary.contains("Stress:"))
        assertTrue(result.patternSummary.contains("not evidence"))
        assertEquals(4, result.matchedDays)
    }

    @Test
    fun exposesPatternFindingsAsReadableSeparateSections() {
        val result = WellbeingAnalyzer.analyze(
            listOf(
                record("2026-11-29", 6, 9, 360),
                record("2026-11-28", 5, 8, 390),
                record("2026-11-27", 1, 4, 480),
                record("2026-11-26", 2, 3, 450)
            )
        )

        assertEquals(
            listOf("Recorded-data picture", "Early direction", "Screen-time comparison"),
            result.patternSections.map { it.title }
        )
        assertEquals(2, result.patternSections.last().points.size)
        assertTrue(result.patternSections.last().points[0].startsWith("Stress:"))
        assertTrue(result.patternSections.last().points[1].startsWith("Sleep:"))
        assertTrue(result.patternSummary.contains("1. Recorded-data picture"))
        assertTrue(result.patternSummary.contains("2. Early direction"))
        assertTrue(result.patternSummary.contains("3. Screen-time comparison"))
    }

    @Test
    fun createsOptionalSuggestionsOnlyAfterThreeDays() {
        val threeDays = WellbeingAnalyzer.analyze(
            listOf(
                record("2026-11-29", 5, 8, 360),
                record("2026-11-28", 4, 7, 390),
                record("2026-11-27", 5, 8, 330)
            )
        )

        assertTrue(threeDays.recommendations.any { it.title.contains("phone-free") })
        assertTrue(threeDays.recommendations.any { it.title.contains("wind-down") })
        assertTrue(threeDays.recommendations.any { it.title.contains("reset") })

        val twoDays = WellbeingAnalyzer.analyze(
            listOf(
                record("2026-11-29", 5, 8, 360),
                record("2026-11-28", 4, 7, 390)
            )
        )
        assertFalse(twoDays.recommendations.any { it.title.contains("phone-free") })
    }

    @Test
    fun calculatesAveragesFromAvailableDays() {
        val result = WellbeingAnalyzer.analyze(
            listOf(
                record("2026-11-29", 2, 4, 420),
                record("2026-11-28", 4, 6, 480)
            )
        )

        assertEquals(3L * 60L * 60L * 1000L, result.averageScreenTimeMillis)
        assertEquals(450, result.averageSleepMinutes)
        assertEquals(5.0f, result.averageStress!!, 0.001f)
    }

    @Test
    fun calculatesAveragesAcrossTheFullThirtyDayCalendarWindow() {
        val today = java.time.LocalDate.of(2026, 12, 2)
        val records = (0 until 31).map { daysAgo ->
            DailyWellbeingRecord(
                dateKey = today.minusDays(daysAgo.toLong()).toString(),
                screenTimeMillis = (if (daysAgo < 14) 1L else 10L) * 60L * 60L * 1000L,
                stressLevel = 4,
                sleepMinutes = 420,
                sleepQuality = 3,
                usageObservationStatus = UsageObservationStatus.COMPLETE
            )
        }

        val result = WellbeingAnalyzer.analyze(records)

        assertEquals(30, result.records.size)
        assertEquals(5L * 60L * 60L * 1000L + 48L * 60L * 1000L, result.averageScreenTimeMillis)
        assertEquals(30, result.screenTimeDays)
    }

    @Test
    fun findsPatternsAcrossSparseCheckInsWithoutImputingMissingDays() {
        val sparse = listOf(
            record("2026-12-02", 7, 9, 360),
            record("2026-11-24", 6, 8, 390),
            record("2026-11-15", 2, 4, 480),
            record("2026-11-07", 1, 3, 450)
        )
        val result = WellbeingAnalyzer.analyze(
            sparse + DailyWellbeingRecord(
                dateKey = "2026-11-10", screenTimeMillis = 5L * 60L * 60L * 1000L,
                stressLevel = null, sleepMinutes = null, sleepQuality = null,
                usageObservationStatus = UsageObservationStatus.COMPLETE
            ),
            referenceDate = java.time.LocalDate.parse("2026-12-02")
        )

        assertEquals(5, result.screenTimeDays)
        assertEquals(4, result.matchedDays)
        assertEquals(4, result.sleepDays)
        assertEquals(4, result.stressDays)
        assertTrue(result.patternSummary.contains("across 4 matched days"))
        assertTrue(result.patternSummary.contains("Stress:"))
        assertEquals(5, result.records.size)
    }

    @Test
    fun comparesSleepIndependentlyWhenStressCheckInsAreMissing() {
        val sparse = listOf(
            record("2026-12-02", 7, 9, 360),
            record("2026-11-24", 6, 8, 390),
            record("2026-11-15", 2, 4, 480),
            record("2026-11-07", 1, 3, 450)
        ).map { it.copy(stressLevel = null) }

        val result = WellbeingAnalyzer.analyze(
            sparse,
            referenceDate = java.time.LocalDate.parse("2026-12-02")
        )

        assertEquals(0, result.matchedDays)
        assertEquals(4, result.sleepDays)
        assertEquals(0, result.stressDays)
        assertTrue(result.patternSummary.contains("Stress: 0 matched days"))
        assertTrue(result.patternSummary.contains("Sleep: across 4 matched days"))
    }

    @Test
    fun ignoresRecordsOutsideExplicitThirtyDayWindow() {
        val inWindow = record("2026-12-01", 5, 8)
        val tooOld = record("2026-11-01", 1, 2)
        val result = WellbeingAnalyzer.analyze(
            listOf(inWindow, tooOld),
            referenceDate = java.time.LocalDate.parse("2026-12-02")
        )
        assertEquals(1, result.records.size)
        assertEquals(1, result.screenTimeDays)
    }

    @Test
    fun partialUsageRemainsVisibleButIsExcludedFromAveragesAndMatchedPatterns() {
        val partial = record("2026-11-30", 12, 10, 240)
            .copy(usageObservationStatus = UsageObservationStatus.PARTIAL)
        val result = WellbeingAnalyzer.analyze(
            listOf(
                record("2026-11-29", 2, 4),
                record("2026-11-28", 3, 5),
                record("2026-11-27", 4, 6),
                partial
            )
        )

        assertEquals(3, result.screenTimeDays)
        assertEquals(3, result.matchedDays)
        assertEquals(3L * 60L * 60L * 1000L, result.averageScreenTimeMillis)
        assertEquals(375, result.averageSleepMinutes)
        assertEquals(6.25f, result.averageStress!!, 0.001f)
        val visiblePartial = result.records.single { it.dateKey == "2026-11-30" }
        assertEquals(12L * 60L * 60L * 1000L, visiblePartial.screenTimeMillis)
        assertEquals(UsageObservationStatus.PARTIAL, visiblePartial.usageObservationStatus)
        assertTrue(result.patternSummary.contains("3 matched days"))
    }

    @Test
    fun findsExploratoryHistoricalPatternFromPreviouslySavedLegacyRows() {
        val history = listOf(
            record("2026-12-02", 7, 9, 360),
            record("2026-11-24", 6, 8, 390),
            record("2026-11-15", 2, 4, 480),
            record("2026-11-07", 1, 3, 450)
        ).map { it.copy(usageObservationStatus = UsageObservationStatus.LEGACY_UNVERIFIED) }

        val result = WellbeingAnalyzer.analyze(
            history,
            referenceDate = java.time.LocalDate.parse("2026-12-02")
        )

        assertEquals(0, result.screenTimeDays)
        assertEquals(0, result.matchedDays)
        assertEquals(null, result.averageScreenTimeMillis)
        assertEquals(4, result.records.count { it.screenTimeMillis != null })
        assertTrue(result.patternSummary.contains("Exploratory historical check"))
        assertTrue(result.patternSummary.contains("Stress: across 4 matched days"))
        assertTrue(result.patternSummary.contains("Sleep: across 4 matched days"))
        assertTrue(result.patternSummary.contains("coverage was not recorded"))
    }

    @Test
    fun legacyUnverifiedScreenTimeRemainsVisibleButIsExcludedFromVerifiedAverages() {
        val result = WellbeingAnalyzer.analyze(
            listOf(
                record("2026-11-29", 8, 6).copy(
                    usageObservationStatus = UsageObservationStatus.LEGACY_UNVERIFIED
                ),
                record("2026-11-28", 4, 5).copy(
                    usageObservationStatus = UsageObservationStatus.COMPLETE
                )
            )
        )

        assertEquals(1, result.screenTimeDays)
        assertEquals(4L * 60L * 60L * 1000L, result.averageScreenTimeMillis)
        assertEquals(8L * 60L * 60L * 1000L, result.records.first { it.dateKey == "2026-11-29" }.screenTimeMillis)
        assertEquals(1, result.matchedDays)
        assertTrue(result.patternSummary.contains("Exploratory historical check"))
        assertTrue(result.patternSummary.contains("not used in verified averages or baselines"))
    }

    private fun record(
        date: String,
        screenHours: Int,
        stress: Int,
        sleepMinutes: Int = 420
    ): DailyWellbeingRecord = DailyWellbeingRecord(
        dateKey = date,
        screenTimeMillis = screenHours.toLong() * 60L * 60L * 1000L,
        stressLevel = stress,
        sleepMinutes = sleepMinutes,
        sleepQuality = 3,
        usageObservationStatus = UsageObservationStatus.COMPLETE
    )
}
