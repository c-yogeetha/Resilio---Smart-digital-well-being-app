package com.team.wellbeing

import android.content.Context
import android.content.ContextWrapper
import android.database.DatabaseErrorHandler
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.team.wellbeing.data.DailyCheckIn
import com.team.wellbeing.data.DailyUsageSnapshot
import com.team.wellbeing.data.HabitCatalog
import com.team.wellbeing.data.LateNightAppUsage
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.ResilioDatabase
import com.team.wellbeing.data.UsageObservationStatus
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

private class IsolatedDatabaseContext(
    base: Context,
    private val directory: File
) : ContextWrapper(base) {
    override fun getApplicationContext(): Context = this

    override fun getDatabasePath(name: String): File = File(directory, name)

    override fun openOrCreateDatabase(
        name: String,
        mode: Int,
        factory: SQLiteDatabase.CursorFactory?
    ): SQLiteDatabase = SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name).absolutePath, factory)

    override fun openOrCreateDatabase(
        name: String,
        mode: Int,
        factory: SQLiteDatabase.CursorFactory?,
        errorHandler: DatabaseErrorHandler?
    ): SQLiteDatabase =
        SQLiteDatabase.openOrCreateDatabase(getDatabasePath(name).absolutePath, factory, errorHandler)
}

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
            updatedAtMillis = System.currentTimeMillis(),
            lateNightPhoneMinutes = 75,
            mainPhonePurpose = PhoneUsePurpose.LEISURE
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
    fun lateNightAppUsageAndProductivityReviewPersistLocally() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = ResilioDatabase(context, "resilio-night-review-${System.currentTimeMillis()}.db")
        val dateKey = "2026-11-30"
        try {
            val usage = LateNightAppUsage(dateKey, "video.app", "Video App", 45 * 60_000L)
            database.replaceLateNightUsage(listOf(usage))
            assertEquals(1, database.getPendingLateNightReviews().size)

            database.saveLateNightReview(usage.copy(activity = "VIDEO", activityDetail = "Watched a tutorial, then kept scrolling", intentional = true, productive = false))
            val saved = database.getLateNightUsage(dateKey).single()
            assertEquals(true, saved.isReviewed)
            assertEquals("Watched a tutorial, then kept scrolling", saved.activityDetail)
            assertEquals(true, saved.shouldFlag)
            assertEquals(0, database.getPendingLateNightReviews().size)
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
                    updatedAtMillis = System.currentTimeMillis(),
                    lateNightPhoneMinutes = 65,
                    mainPhonePurpose = PhoneUsePurpose.STUDY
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
            assertEquals(65, record.lateNightPhoneMinutes)
            assertEquals(PhoneUsePurpose.STUDY, record.mainPhonePurpose)
        } finally {
            database.close()
        }
    }


    @Test
    fun recentUsageRefreshReplacesIncorrectOldDailyTotals() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = ResilioDatabase(context, "resilio-usage-replace-${System.currentTimeMillis()}.db")
        try {
            database.saveUsageSnapshot(DailyUsageSnapshot("2026-11-28", 18_000_000L, 9, 1_000L))
            database.saveUsageSnapshot(DailyUsageSnapshot("2026-11-29", 20_000_000L, 8, 2_000L))
            database.replaceRecentUsageSnapshots(
                sinceDateKey = "2026-11-28",
                untilDateKeyExclusive = "2026-12-01",
                snapshots = listOf(
                    DailyUsageSnapshot("2026-11-28", 7_200_000L, 5, 3_000L),
                    DailyUsageSnapshot("2026-11-30", 10_800_000L, 6, 4_000L, UsageObservationStatus.PARTIAL)
                )
            )
            val records = database.getRecentWellbeingRecords("2026-11-28", 10, "2026-12-01")
            assertEquals(listOf("2026-11-30", "2026-11-28"), records.map { it.dateKey })
            assertEquals(7_200_000L, records.last().screenTimeMillis)
            assertEquals(10_800_000L, records.first().screenTimeMillis)
        } finally {
            database.close()
        }
    }

    @Test
    fun databaseVersionSevenAddsLateNightUsageReviewStorage() {
        val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(baseContext.cacheDir, "resilio-v7-migration-${System.currentTimeMillis()}").apply { mkdirs() }
        val databaseName = "resilio-v7.db"
        val legacy = SQLiteDatabase.openOrCreateDatabase(File(directory, databaseName), null)
        try { legacy.version = 7 } finally { legacy.close() }

        val migrated = ResilioDatabase(IsolatedDatabaseContext(baseContext, directory), databaseName)
        try {
            val row = LateNightAppUsage("2026-11-30", "reader.app", "Reader", 12 * 60_000L)
            migrated.replaceLateNightUsage(listOf(row))
            assertEquals(row, migrated.getLateNightUsage("2026-11-30").single())
            migrated.markLateNightWindowCollected("2026-11-30", 1234L)
            assertTrue(migrated.wasLateNightWindowCollected("2026-11-30"))
        } finally {
            migrated.close()
            directory.deleteRecursively()
        }
    }

    @Test
    fun databaseVersionFiveMigratesWithoutLosingCheckIns() {
        val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(baseContext.cacheDir, "resilio-migration-${System.currentTimeMillis()}").apply { mkdirs() }
        val databaseName = "resilio-v5.db"
        val file = File(directory, databaseName)
        val legacy = SQLiteDatabase.openOrCreateDatabase(file, null)
        val dateKey = "2026-11-29"
        try {
            legacy.execSQL("""CREATE TABLE focus_tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL,
                is_completed INTEGER NOT NULL DEFAULT 0, created_at_millis INTEGER NOT NULL
            )""".trimIndent())
            legacy.execSQL("""CREATE TABLE daily_check_ins (
                date_key TEXT PRIMARY KEY NOT NULL,
                stress_level INTEGER NOT NULL,
                sleep_minutes INTEGER NOT NULL,
                sleep_quality INTEGER NOT NULL,
                updated_at_millis INTEGER NOT NULL
            )""".trimIndent())
            legacy.execSQL(
                "INSERT INTO daily_check_ins VALUES (?, ?, ?, ?, ?)",
                arrayOf<Any?>(dateKey, 6, 420, 4, 123456L)
            )
            legacy.version = 5
        } finally {
            legacy.close()
        }

        val migrated = ResilioDatabase(IsolatedDatabaseContext(baseContext, directory), databaseName)
        try {
            val existing = migrated.getCheckIn(dateKey)
            assertNotNull(existing)
            assertEquals(6, existing!!.stressLevel)
            assertEquals(420, existing.sleepMinutes)
            assertEquals(null, existing.lateNightPhoneMinutes)
            assertEquals(PhoneUsePurpose.UNKNOWN, existing.mainPhonePurpose)

            val updated = existing.copy(
                lateNightPhoneMinutes = 90,
                mainPhonePurpose = PhoneUsePurpose.MIXED
            )
            migrated.saveCheckIn(updated)
            assertEquals(updated, migrated.getCheckIn(dateKey))
        } finally {
            migrated.close()
            directory.deleteRecursively()
        }
    }

    @Test
    fun databaseVersionSixAddsFocusSchedulingFieldsAndKeepsExistingTasks() {
        val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(baseContext.cacheDir, "resilio-v6-migration-${System.currentTimeMillis()}").apply { mkdirs() }
        val databaseName = "resilio-v6.db"
        val legacy = SQLiteDatabase.openOrCreateDatabase(File(directory, databaseName), null)
        try {
            legacy.execSQL("""CREATE TABLE daily_check_ins (
                date_key TEXT PRIMARY KEY NOT NULL, stress_level INTEGER NOT NULL,
                sleep_minutes INTEGER NOT NULL, sleep_quality INTEGER NOT NULL,
                updated_at_millis INTEGER NOT NULL, late_night_phone_minutes INTEGER,
                main_phone_purpose TEXT NOT NULL DEFAULT 'UNKNOWN'
            )""".trimIndent())
            legacy.execSQL("""CREATE TABLE focus_tasks (
                id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL,
                is_completed INTEGER NOT NULL DEFAULT 0, created_at_millis INTEGER NOT NULL
            )""".trimIndent())
            legacy.execSQL("INSERT INTO focus_tasks(title, is_completed, created_at_millis) VALUES ('Existing task', 0, 1000)")
            legacy.version = 6
        } finally {
            legacy.close()
        }

        val migrated = ResilioDatabase(IsolatedDatabaseContext(baseContext, directory), databaseName)
        try {
            val existing = migrated.getFocusTasks().single()
            assertEquals("Existing task", existing.title)
            assertEquals(25, existing.durationMinutes)
            assertEquals(null, existing.scheduledAtMillis)
            assertEquals(null, existing.sessionStartedAtMillis)

            val scheduledAt = System.currentTimeMillis() + 60_000L
            val id = migrated.addFocusTask("Scheduled study", scheduledAt, 15)
            val scheduled = migrated.getFocusTasks().first { it.id == id }
            assertEquals(scheduledAt, scheduled.scheduledAtMillis)
            assertEquals(15, scheduled.durationMinutes)
            migrated.markFocusTaskStarted(id, scheduledAt)
            assertEquals(id, migrated.getActiveFocusTask()!!.id)
            migrated.markFocusTaskSessionCompleted(id, scheduledAt + 900_000L)
            assertEquals(null, migrated.getActiveFocusTask())
            assertEquals(true, migrated.getFocusTasks().first { it.id == id }.isCompleted)
        } finally {
            migrated.close()
            directory.deleteRecursively()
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
    fun deletingLocalDataClearsRecordsAndTasksAndRestoresBuiltInPractices() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-delete-test-" + System.currentTimeMillis() + ".db"
        val database = ResilioDatabase(context, databaseName)
        val dateKey = "instrumented-delete-" + System.currentTimeMillis()

        try {
            database.saveCheckIn(DailyCheckIn(dateKey, 5, 420, 3, System.currentTimeMillis()))
            database.saveUsageSnapshot(DailyUsageSnapshot(dateKey, 2_000L, 2, System.currentTimeMillis()))
            database.setHabitCompleted(dateKey, "phone_free_pause", true)
            database.addDailyPractice("Custom practice", "Remove this custom item", "10 minutes")
            database.addFocusTask("Remove this focus task")

            database.deleteAllWellbeingData()

            assertEquals(null, database.getCheckIn(dateKey))
            assertEquals(emptyList<com.team.wellbeing.data.DailyWellbeingRecord>(), database.getAllWellbeingRecords())
            assertEquals(emptyMap<String, Set<String>>(), database.getHabitCompletionsByDate())
            assertEquals(0, database.getFocusTasks().size)
            assertEquals(HabitCatalog.all.map { it.id }.toSet(), database.getDailyPractices().map { it.id }.toSet())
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
            database.saveCheckIn(
                DailyCheckIn(dateKey, 5, 390, 4, System.currentTimeMillis())
            )
            database.saveUsageSnapshot(
                DailyUsageSnapshot(dateKey, 1_000L, 2, 100L, UsageObservationStatus.COMPLETE)
            )
            database.saveUsageSnapshot(
                DailyUsageSnapshot(dateKey, 2_000L, 3, 200L, UsageObservationStatus.COMPLETE)
            )

            val record = database.getRecentWellbeingRecords(dateKey).single()
            assertEquals(2_000L, record.screenTimeMillis)
            assertEquals(UsageObservationStatus.COMPLETE, record.usageObservationStatus)
            assertEquals(5, database.getCheckIn(dateKey)?.stressLevel)
            assertEquals(390, database.getCheckIn(dateKey)?.sleepMinutes)
            assertEquals(4, database.getCheckIn(dateKey)?.sleepQuality)
        } finally {
            database.close()
        }
    }

    @Test
    fun versionThreeMigrationPreservesCheckInsAndMarksOldUsageUnverified() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(targetContext.cacheDir, "usage-migration-${System.nanoTime()}")
        check(directory.mkdirs())
        val isolatedContext = IsolatedDatabaseContext(targetContext, directory)
        val databaseName = "resilio_local.db"
        val dateKey = "2024-01-03"

        val legacyDatabase = object : SQLiteOpenHelper(isolatedContext, databaseName, null, 3) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE daily_check_ins (
                        date_key TEXT PRIMARY KEY NOT NULL,
                        stress_level INTEGER NOT NULL,
                        sleep_minutes INTEGER NOT NULL,
                        sleep_quality INTEGER NOT NULL,
                        updated_at_millis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE daily_usage (
                        date_key TEXT PRIMARY KEY NOT NULL,
                        screen_time_millis INTEGER NOT NULL,
                        apps_with_usage INTEGER NOT NULL,
                        sampled_at_millis INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE habit_completions (
                        date_key TEXT NOT NULL,
                        habit_id TEXT NOT NULL,
                        completed_at_millis INTEGER NOT NULL,
                        PRIMARY KEY (date_key, habit_id)
                    )
                    """.trimIndent()
                )
            }

            override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        var upgradedDatabase: ResilioDatabase? = null
        try {
            legacyDatabase.writableDatabase.apply {
                execSQL(
                    "INSERT INTO daily_check_ins VALUES (?, ?, ?, ?, ?)",
                    arrayOf<Any?>(dateKey, 6, 420, 3, 100L)
                )
                execSQL(
                    "INSERT INTO daily_usage VALUES (?, ?, ?, ?)",
                    arrayOf<Any?>(dateKey, 3_600_000L, 4, 200L)
                )
            }
            legacyDatabase.close()

            upgradedDatabase = ResilioDatabase(isolatedContext)
            val record = upgradedDatabase.getRecentWellbeingRecords(dateKey).single()
            val checkIn = upgradedDatabase.getCheckIn(dateKey)

            assertEquals(3_600_000L, record.screenTimeMillis)
            assertEquals(UsageObservationStatus.LEGACY_UNVERIFIED, record.usageObservationStatus)
            assertNotNull(checkIn)
            assertEquals(6, checkIn?.stressLevel)
            assertEquals(420, checkIn?.sleepMinutes)
            assertEquals(3, checkIn?.sleepQuality)
        } finally {
            legacyDatabase.close()
            upgradedDatabase?.close()
            File(directory, databaseName).delete()
            File(directory, "$databaseName-journal").delete()
            File(directory, "$databaseName-wal").delete()
            File(directory, "$databaseName-shm").delete()
            directory.delete()
        }
    }
}
