package com.team.wellbeing

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.team.wellbeing.data.DailyCheckIn
import com.team.wellbeing.data.ResilioDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExampleInstrumentedTest {
    @Test
    fun useAppContext() {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        assertEquals("com.team.wellbeing", appContext.packageName)
    }

    @Test
    fun dailyCheckInCanBeSavedAndReadBackFromLocalDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = ResilioDatabase(context)
        val dateKey = "instrumented-test-${System.currentTimeMillis()}"
        val expected = DailyCheckIn(
            dateKey = dateKey,
            stressLevel = 7,
            sleepMinutes = 405,
            sleepQuality = 4,
            updatedAtMillis = System.currentTimeMillis()
        )

        try {
            database.saveCheckIn(expected)
            val actual = database.getCheckIn(dateKey)

            assertNotNull(actual)
            assertEquals(expected, actual)
        } finally {
            database.close()
        }
    }
}
