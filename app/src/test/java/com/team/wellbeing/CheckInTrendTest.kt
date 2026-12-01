package com.team.wellbeing

import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.recentCheckInRecords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CheckInTrendTest {
    @Test
    fun returnsOnlyTheSevenMostRecentCheckInDaysInChronologicalOrder() {
        val records = (1..10).map { day ->
            DailyWellbeingRecord(
                dateKey = "2026-11-%02d".format(day),
                screenTimeMillis = day * 1_000L,
                stressLevel = if (day % 2 == 0) day else null,
                sleepMinutes = if (day % 2 == 1) day * 30 else null,
                sleepQuality = null
            )
        } + DailyWellbeingRecord(
            dateKey = "2026-11-30",
            screenTimeMillis = 5_000L,
            stressLevel = null,
            sleepMinutes = null,
            sleepQuality = null
        )

        val result = recentCheckInRecords(records)

        assertEquals(7, result.size)
        assertEquals("2026-11-04", result.first().dateKey)
        assertEquals("2026-11-10", result.last().dateKey)
        assertTrue(result.none { it.dateKey == "2026-11-30" })
    }

    @Test
    fun returnsEmptyForNoCheckInsAndNonPositiveLimit() {
        val screenTimeOnly = listOf(
            DailyWellbeingRecord("2026-11-29", 10_000L, null, null, null)
        )

        assertTrue(recentCheckInRecords(screenTimeOnly).isEmpty())
        assertTrue(recentCheckInRecords(emptyList(), limit = 0).isEmpty())
    }
}
