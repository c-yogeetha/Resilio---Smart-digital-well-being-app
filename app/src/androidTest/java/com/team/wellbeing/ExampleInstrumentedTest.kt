package com.team.wellbeing

import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.team.wellbeing.data.DailyCheckIn
import com.team.wellbeing.data.DailyUsageSnapshot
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
        val dateKey = "instrumented-test-checkin-${System.currentTimeMillis()}"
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

    @Test
    fun usageAndCheckInHistoryAreMergedForTheSameDay() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = ResilioDatabase(context)
        val dateKey = "instrumented-test-history-${System.currentTimeMillis()}"

        try {
            database.saveCheckIn(
                DailyCheckIn(
                    dateKey = dateKey,
                    stressLevel = 6,
                    sleepMinutes = 420,
                    sleepQuality = 3,
                    updatedAtMillis = System.currentTimeMillis()
                )
            )
            database.saveUsageSnapshot(
                DailyUsageSnapshot(
                    dateKey = dateKey,
                    totalForegroundMillis = 3_600_000L,
                    appsWithUsage = 4,
                    sampledAtMillis = System.currentTimeMillis()
                )
            )

            val record = database.getRecentWellbeingRecords(dateKey).single()
            assertEquals(dateKey, record.dateKey)
            assertEquals(3_600_000L, record.screenTimeMillis)
            assertEquals(6, record.stressLevel)
            assertEquals(420, record.sleepMinutes)
            assertEquals(3, record.sleepQuality)
        } finally {
            database.close()
        }
    }


    @Test
    fun habitCompletionsAreSavedPerDayAndCanBeUndone() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = ResilioDatabase(context)
        val today = "instrumented-habit-today-${System.currentTimeMillis()}"
        val anotherDay = "instrumented-habit-other-${System.currentTimeMillis()}"
        val habitId = "phone_free_pause"

        try {
            database.setHabitCompleted(today, habitId, true)
            assertEquals(setOf(habitId), database.getCompletedHabitIds(today))
            assertEquals(emptySet<String>(), database.getCompletedHabitIds(anotherDay))

            // Saving the same completion again must not create duplicates.
            database.setHabitCompleted(today, habitId, true)
            assertEquals(setOf(habitId), database.getCompletedHabitIds(today))

            database.setHabitCompleted(today, habitId, false)
            assertEquals(emptySet<String>(), database.getCompletedHabitIds(today))
        } finally {
            database.close()
        }
    }

    @Test
    fun focusTimerCompletionIsVisibleWhenHabitListReloadsFromDatabase() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-focus-completion-test-" + System.currentTimeMillis() + ".db"
        val database = ResilioDatabase(context, databaseName)
        val today = "instrumented-focus-today-" + System.currentTimeMillis()

        try {
            // This is the persistence path invoked when the focus timer reaches zero.
            database.setHabitCompleted(today, "focused_session", true)

            // Opening the Habits tab reloads this saved set from SQLite.
            val reloadedHabitIds = database.getCompletedHabitIds(today)
            assertEquals(setOf("focused_session"), reloadedHabitIds)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun exportIncludesHabitOnlyDaysAndTheirCompletions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-export-test-" + System.currentTimeMillis() + ".db"
        val database = ResilioDatabase(context, databaseName)
        val habitOnlyDate = "instrumented-export-habit-" + System.currentTimeMillis()

        try {
            database.setHabitCompleted(habitOnlyDate, "focused_session", true)

            val record = database.getAllWellbeingRecords().single { it.dateKey == habitOnlyDate }
            val completions = database.getHabitCompletionsByDate()

            assertEquals(null, record.screenTimeMillis)
            assertEquals(null, record.stressLevel)
            assertEquals(setOf("focused_session"), completions[habitOnlyDate])
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun deletingLocalDataClearsCheckInsUsageAndHabitCompletions() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-delete-test-" + System.currentTimeMillis() + ".db"
        val database = ResilioDatabase(context, databaseName)
        val dateKey = "instrumented-delete-" + System.currentTimeMillis()

        try {
            database.saveCheckIn(DailyCheckIn(dateKey, 5, 420, 3, System.currentTimeMillis()))
            database.saveUsageSnapshot(DailyUsageSnapshot(dateKey, 2_000L, 2, System.currentTimeMillis()))
            database.setHabitCompleted(dateKey, "phone_free_pause", true)

            database.deleteAllWellbeingData()

            assertEquals(null, database.getCheckIn(dateKey))
            assertEquals(emptyList<com.team.wellbeing.data.DailyWellbeingRecord>(), database.getAllWellbeingRecords())
            assertEquals(emptyMap<String, Set<String>>(), database.getHabitCompletionsByDate())
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun resavingUsageForADayReplacesTheAggregateInsteadOfDuplicatingIt() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = ResilioDatabase(context)
        val dateKey = "instrumented-test-update-${System.currentTimeMillis()}"

        try {
            database.saveUsageSnapshot(DailyUsageSnapshot(dateKey, 1_000L, 2, 100L))
            database.saveUsageSnapshot(DailyUsageSnapshot(dateKey, 2_000L, 3, 200L))

            val record = database.getRecentWellbeingRecords(dateKey).single()
            assertEquals(2_000L, record.screenTimeMillis)
        } finally {
            database.close()
        }
    }
}
