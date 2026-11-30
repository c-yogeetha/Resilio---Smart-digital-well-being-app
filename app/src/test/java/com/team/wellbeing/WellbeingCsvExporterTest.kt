package com.team.wellbeing

import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.LateNightAppUsage
import com.team.wellbeing.data.WellbeingCsvExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WellbeingCsvExporterTest {
    @Test
    fun exportsRecordsInDateOrderAndLeavesMissingValuesBlank() {
        val csv = WellbeingCsvExporter.build(
            records = listOf(
                DailyWellbeingRecord(
                    "2026-11-29", 3_600_000L, 6, 420, 4,
                    lateNightPhoneMinutes = 75,
                    mainPhonePurpose = PhoneUsePurpose.LEISURE
                ),
                DailyWellbeingRecord("2026-11-28", null, null, null, null)
            ),
            completedHabitIdsByDate = mapOf("2026-11-29" to setOf("focused_session", "phone_free_pause"))
        )

        val lines = csv.trimEnd().lines()
        assertEquals(
            "date,screen_time_millis,self_reported_stress_1_to_10,self_reported_sleep_minutes,self_reported_sleep_quality_1_to_5,self_reported_late_night_phone_minutes,self_reported_main_phone_purpose,completed_habit_ids",
            lines.first()
        )
        assertEquals("2026-11-28,,,,,,,", lines[1])
        assertEquals("2026-11-29,3600000,6,420,4,75,LEISURE,focused_session;phone_free_pause", lines[2])
    }

    @Test
    fun csvEscapesValuesContainingCommasAndQuotes() {
        val csv = WellbeingCsvExporter.build(
            records = listOf(DailyWellbeingRecord("day,\"one\"", null, null, null, null)),
            completedHabitIdsByDate = emptyMap()
        )

        assertTrue(csv.contains("\"day,\"\"one\"\"\",,,,,"))
    }
    @Test
    fun exportIncludesLateNightAppUsageAndReviewFlag() {
        val csv = WellbeingCsvExporter.build(
            records = emptyList(), completedHabitIdsByDate = emptyMap(),
            lateNightUsage = listOf(LateNightAppUsage("2026-11-30", "video.app", "Video, App", 1_200_000L,
                activity = "VIDEO", activityDetail = "Watched a tutorial", intentional = true, productive = false))
        )
        assertTrue(csv.contains("late_night_app_usage"))
        assertTrue(csv.contains("""2026-11-30,"Video, App",video.app,1200000,Videos or entertainment,Watched a tutorial,true,false,true"""))
    }

}
