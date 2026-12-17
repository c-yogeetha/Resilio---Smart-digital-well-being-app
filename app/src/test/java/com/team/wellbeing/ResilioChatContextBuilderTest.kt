package com.team.wellbeing

import com.team.wellbeing.ai.ResilioChatContextBuilder
import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.UsageObservationStatus
import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ResilioChatContextBuilderTest {
    @Test
    fun includesOnlyDatedAggregatesAndClearlyLabelsTheirProvenance() {
        val records = listOf(
            DailyWellbeingRecord(
                dateKey = "2026-12-17",
                screenTimeMillis = 4L * 60L * 60L * 1000L,
                stressLevel = 8,
                sleepMinutes = 360,
                sleepQuality = 3,
                usageObservationStatus = UsageObservationStatus.COMPLETE
            ),
            DailyWellbeingRecord(
                dateKey = "2026-12-16",
                screenTimeMillis = 2L * 60L * 60L * 1000L,
                stressLevel = 6,
                sleepMinutes = null,
                sleepQuality = null,
                usageObservationStatus = UsageObservationStatus.PARTIAL
            ),
            DailyWellbeingRecord(
                dateKey = "2026-12-15",
                screenTimeMillis = 3L * 60L * 60L * 1000L,
                stressLevel = 5,
                sleepMinutes = 420,
                sleepQuality = null,
                usageObservationStatus = UsageObservationStatus.LEGACY_UNVERIFIED
            ),
            DailyWellbeingRecord(
                dateKey = "2026-11-01",
                screenTimeMillis = 8L * 60L * 60L * 1000L,
                stressLevel = 10,
                sleepMinutes = 300,
                sleepQuality = 4,
                usageObservationStatus = UsageObservationStatus.COMPLETE
            )
        )

        val summary = ResilioChatContextBuilder.build(records, LocalDate.parse("2026-12-17"))

        assertTrue(summary.contains("2026-12-17: screen time verified 4h 0m"))
        assertTrue(summary.contains("incomplete lower bound 2h 0m"))
        assertTrue(summary.contains("historical, coverage unverified 3h 0m"))
        assertTrue(summary.contains("self-reported 8/10"))
        assertFalse(summary.contains("2026-11-01"))
        assertFalse(summary.contains("com.example"))
        assertTrue(summary.contains("no app labels, package names"))
    }

    @Test
    fun emptyHistoryIsExplicitAndDoesNotInventMeasurements() {
        val summary = ResilioChatContextBuilder.build(emptyList(), LocalDate.parse("2026-12-17"))

        assertTrue(summary.contains("No records available in this window"))
        assertTrue(summary.contains("Verified average screen time: unavailable"))
        assertTrue(summary.contains("Self-reported average stress: unavailable"))
    }
}
