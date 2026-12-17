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
import com.team.wellbeing.data.AppDailyUsage
import com.team.wellbeing.data.HourlyUsage
import com.team.wellbeing.data.HabitCatalog
import com.team.wellbeing.data.LateNightAppUsage
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.ResilioDatabase
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.ai.ResilioChatSettingsStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun askResilioApiKeyIsEncryptedAtRestAndCanBeRemoved() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val apiKey = "sk-resilio-instrumented-test-key-2026"
        val prefs = context.getSharedPreferences("resilio_chat_settings", Context.MODE_PRIVATE)
        ResilioChatSettingsStore.clearApiKey(context)
        try {
            ResilioChatSettingsStore.save(
                context = context,
                baseUrl = "https://provider.example/v1",
                model = "test-model",
                apiKey = apiKey,
                dataSharingAllowed = false
            )
            assertEquals(apiKey, ResilioChatSettingsStore.loadApiKey(context))
            val encrypted = prefs.getString("api_key_ciphertext", null)
            assertNotNull(encrypted)
            assertFalse(encrypted!!.contains(apiKey))
            assertTrue(ResilioChatSettingsStore.load(context).hasApiKey)
        } finally {
            ResilioChatSettingsStore.clearApiKey(context)
        }
        assertEquals("", ResilioChatSettingsStore.loadApiKey(context))
        assertFalse(ResilioChatSettingsStore.load(context).hasApiKey)
    }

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

            // A later morning recollection updates durations/labels but must not
            // reset the user's saved activity, intent or productivity review.
            database.replaceLateNightUsage(
                listOf(usage.copy(appLabel = "Video App Updated", foregroundMillis = 50 * 60_000L))
            )
            val afterRefresh = database.getLateNightUsage(dateKey).single()
            assertEquals("Video App Updated", afterRefresh.appLabel)
            assertEquals(50 * 60_000L, afterRefresh.foregroundMillis)
            assertEquals("VIDEO", afterRefresh.activity)
            assertEquals("Watched a tutorial, then kept scrolling", afterRefresh.activityDetail)
            assertEquals(true, afterRefresh.intentional)
            assertEquals(false, afterRefresh.productive)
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
    fun recentUsageRefreshPreservesOlderRowsNotReturnedByAndroid() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-usage-merge-${System.currentTimeMillis()}.db"
        val database = ResilioDatabase(context, databaseName)
        val zone = java.time.ZoneId.of("UTC")
        try {
            database.saveUsageSnapshot(
                DailyUsageSnapshot("2026-11-28", 18_000_000L, 9, 1_000L, UsageObservationStatus.PARTIAL)
            )
            database.saveUsageSnapshot(
                DailyUsageSnapshot("2026-11-29", 20_000_000L, 8, 2_000L, UsageObservationStatus.COMPLETE)
            )
            database.saveUsageSnapshot(
                DailyUsageSnapshot("2026-01-15", 12_000_000L, 7, 500L, UsageObservationStatus.COMPLETE)
            )

            repeat(10) {
                database.mergeUsageSnapshots(
                    snapshots = listOf(
                        DailyUsageSnapshot("2026-11-28", 7_200_000L, 5, 3_000L),
                        DailyUsageSnapshot("2026-11-30", 10_800_000L, 6, 4_000L)
                    ),
                    earliestEventTimestampMillis = java.time.Instant.parse("2026-11-27T23:00:00Z").toEpochMilli(),
                    todayDateKey = "2026-12-01",
                    zoneId = zone
                )
            }

            val records = database.getRecentWellbeingRecords("2026-11-28", 10, "2026-12-01")
            assertEquals(
                listOf("2026-11-30", "2026-11-29", "2026-11-28"),
                records.map { it.dateKey }
            )
            assertEquals(7_200_000L, records.last().screenTimeMillis)
            assertEquals(20_000_000L, records[1].screenTimeMillis)
            assertEquals(10_800_000L, records.first().screenTimeMillis)
            assertEquals(UsageObservationStatus.COMPLETE, records.first().usageObservationStatus)
            val olderThanRetention = database.getRecentWellbeingRecords(
                "2026-01-15", 1, "2026-01-16"
            ).single()
            assertEquals(12_000_000L, olderThanRetention.screenTimeMillis)
            assertEquals(UsageObservationStatus.COMPLETE, olderThanRetention.usageObservationStatus)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun incompleteRefreshNeverShrinksCompleteOrPartialHistoricalTotals() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-usage-partial-${System.currentTimeMillis()}.db"
        val database = ResilioDatabase(context, databaseName)
        val zone = java.time.ZoneId.of("UTC")
        try {
            database.saveUsageSnapshot(
                DailyUsageSnapshot("2026-11-28", 8_000_000L, 5, 1_000L, UsageObservationStatus.COMPLETE)
            )
            database.saveUsageSnapshot(
                DailyUsageSnapshot("2026-11-29", 5_000_000L, 4, 2_000L, UsageObservationStatus.PARTIAL)
            )
            val earliest = java.time.Instant.parse("2026-11-30T12:00:00Z").toEpochMilli()
            database.mergeUsageSnapshots(
                snapshots = listOf(
                    DailyUsageSnapshot("2026-11-28", 2_000_000L, 2, 3_000L),
                    DailyUsageSnapshot("2026-11-29", 4_000_000L, 2, 4_000L),
                    DailyUsageSnapshot("2026-11-30", 1_000_000L, 1, 5_000L)
                ),
                earliestEventTimestampMillis = earliest,
                todayDateKey = "2026-12-01",
                zoneId = zone
            )

            val records = database.getRecentWellbeingRecords("2026-11-28", 10, "2026-12-01")
                .associateBy { it.dateKey }
            assertEquals(8_000_000L, records.getValue("2026-11-28").screenTimeMillis)
            assertEquals(UsageObservationStatus.COMPLETE, records.getValue("2026-11-28").usageObservationStatus)
            assertEquals(5_000_000L, records.getValue("2026-11-29").screenTimeMillis)
            assertEquals(UsageObservationStatus.PARTIAL, records.getValue("2026-11-29").usageObservationStatus)
            assertEquals(1_000_000L, records.getValue("2026-11-30").screenTimeMillis)
            assertEquals(UsageObservationStatus.PARTIAL, records.getValue("2026-11-30").usageObservationStatus)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun missingOrEmptyUsageQueryDoesNotDeleteOrRewriteSavedHistory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-usage-empty-${System.currentTimeMillis()}.db"
        val database = ResilioDatabase(context, databaseName)
        try {
            val original = DailyUsageSnapshot(
                "2026-11-28", 9_000_000L, 5, 1_000L, UsageObservationStatus.COMPLETE
            )
            database.saveUsageSnapshot(original)
            val written = database.mergeUsageSnapshots(
                snapshots = emptyList(),
                earliestEventTimestampMillis = null,
                todayDateKey = "2026-12-01",
                zoneId = java.time.ZoneId.of("UTC")
            )
            assertTrue(written.isEmpty())
            val saved = database.getRecentWellbeingRecords("2026-11-28").single()
            assertEquals(original.totalForegroundMillis, saved.screenTimeMillis)
            assertEquals(UsageObservationStatus.COMPLETE, saved.usageObservationStatus)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun collectionKeepsDetailedUsageAtThe180DayBoundaryAndDeletesOnlyOlderChildren() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-retention-${System.currentTimeMillis()}.db"
        val database = ResilioDatabase(context, databaseName)
        val today = java.time.LocalDate.parse("2026-12-16")
        val cutoff = today.minusDays(180)
        val older = today.minusDays(181)
        val zone = java.time.ZoneId.of("UTC")
        val earliest = older.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        try {
            val dates = listOf(older, cutoff, today.minusDays(1))
            val snapshots = dates.mapIndexed { index, date ->
                DailyUsageSnapshot(date.toString(), (index + 1) * 1_000L, 1, 10L, UsageObservationStatus.COMPLETE)
            }
            val apps = dates.map { date ->
                AppDailyUsage(date.toString(), "reader.app", "Reader", "PRODUCTIVITY", 1_000L)
            }
            val hours = dates.map { date ->
                HourlyUsage(date.toString(), 9, 1_000L)
            }
            database.mergeUsageSnapshots(
                snapshots = snapshots,
                earliestEventTimestampMillis = earliest,
                todayDateKey = today.toString(),
                zoneId = zone,
                appUsageByDate = apps.groupBy { it.dateKey },
                hourlyUsageByDate = hours.groupBy { it.dateKey }
            )

            assertEquals(listOf(cutoff.toString(), today.minusDays(1).toString()), database.getAllAppDailyUsage().map { it.dateKey })
            assertEquals(listOf(cutoff.toString(), today.minusDays(1).toString()), database.getAllHourlyUsage().map { it.dateKey })
            assertEquals(3, database.getAllWellbeingRecords().count { it.screenTimeMillis != null })
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun parentRefreshPreservesChildRowsUnlessThatDateHasNewChildData() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-child-refresh-${System.currentTimeMillis()}.db"
        val database = ResilioDatabase(context, databaseName)
        val date = java.time.LocalDate.parse("2026-11-28")
        val zone = java.time.ZoneId.of("UTC")
        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        try {
            database.mergeUsageSnapshots(
                snapshots = listOf(
                    DailyUsageSnapshot(
                        date.toString(), 5_000L, 1, 100L,
                        UsageObservationStatus.PARTIAL, collectorVersion = 1
                    )
                ),
                earliestEventTimestampMillis = dayStart,
                todayDateKey = "2026-12-01",
                zoneId = zone,
                appUsageByDate = mapOf(
                    date.toString() to listOf(AppDailyUsage(date.toString(), "reader.app", "Reader", null, 5_000L))
                ),
                hourlyUsageByDate = mapOf(
                    date.toString() to listOf(HourlyUsage(date.toString(), 9, 5_000L))
                )
            )

            // A complete aggregate refresh without child-attribution input must not
            // erase child rows collected by a different stage.
            database.mergeUsageSnapshots(
                snapshots = listOf(
                    DailyUsageSnapshot(
                        date.toString(), 6_000L, 1, 200L,
                        UsageObservationStatus.PARTIAL, collectorVersion = 1
                    )
                ),
                earliestEventTimestampMillis = dayStart - 1L,
                todayDateKey = "2026-12-01",
                zoneId = zone
            )
            assertEquals("reader.app", database.getAllAppDailyUsage().single().packageName)
            assertEquals(9, database.getAllHourlyUsage().single().hour)
            assertEquals(UsageObservationStatus.COMPLETE, database.getRecentWellbeingRecords(date.toString()).single().usageObservationStatus)

            // Explicitly supplied empty child lists mean this collector did collect
            // the attribution window and found no child rows. A newer collector
            // version writes that empty result transactionally with the parent.
            database.mergeUsageSnapshots(
                snapshots = listOf(
                    DailyUsageSnapshot(
                        date.toString(), 6_000L, 1, 300L,
                        UsageObservationStatus.PARTIAL, collectorVersion = 2
                    )
                ),
                earliestEventTimestampMillis = dayStart - 1L,
                todayDateKey = "2026-12-01",
                zoneId = zone,
                appUsageByDate = mapOf(date.toString() to emptyList()),
                hourlyUsageByDate = mapOf(date.toString() to emptyList())
            )
            assertTrue(database.getAllAppDailyUsage().isEmpty())
            assertTrue(database.getAllHourlyUsage().isEmpty())
            assertEquals(2, database.getRecentWellbeingRecords(date.toString()).single().collectorVersion)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun eventCoverageExactlyAtDayStartIsPartialNotComplete() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-coverage-boundary-${System.currentTimeMillis()}.db"
        val database = ResilioDatabase(context, databaseName)
        val date = java.time.LocalDate.parse("2026-11-28")
        val zone = java.time.ZoneId.of("UTC")
        val dayStart = date.atStartOfDay(zone).toInstant().toEpochMilli()
        try {
            database.mergeUsageSnapshots(
                snapshots = listOf(DailyUsageSnapshot(date.toString(), 1_000L, 1, 100L)),
                earliestEventTimestampMillis = dayStart,
                todayDateKey = "2026-12-01",
                zoneId = zone
            )
            val record = database.getRecentWellbeingRecords(date.toString()).single()
            assertEquals(1_000L, record.screenTimeMillis)
            assertEquals(UsageObservationStatus.PARTIAL, record.usageObservationStatus)

            database.mergeUsageSnapshots(
                snapshots = listOf(DailyUsageSnapshot(date.toString(), 2_000L, 1, 200L)),
                earliestEventTimestampMillis = dayStart - 1L,
                todayDateKey = "2026-12-01",
                zoneId = zone
            )
            val covered = database.getRecentWellbeingRecords(date.toString()).single()
            assertEquals(2_000L, covered.screenTimeMillis)
            assertEquals(UsageObservationStatus.COMPLETE, covered.usageObservationStatus)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun incompleteRefreshDoesNotReplaceDetailedRowsForACompleteParent() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "resilio-child-keep-${System.currentTimeMillis()}.db"
        val database = ResilioDatabase(context, databaseName)
        val zone = java.time.ZoneId.of("UTC")
        val date = java.time.LocalDate.parse("2026-11-28")
        val start = date.atStartOfDay(zone).toInstant().toEpochMilli()
        try {
            database.mergeUsageSnapshots(
                snapshots = listOf(DailyUsageSnapshot(date.toString(), 5_000L, 1, 100L)),
                earliestEventTimestampMillis = start - 1L,
                todayDateKey = "2026-12-01",
                zoneId = zone,
                appUsageByDate = mapOf(date.toString() to listOf(AppDailyUsage(date.toString(), "a.app", "App A", null, 5_000L))),
                hourlyUsageByDate = mapOf(date.toString() to listOf(HourlyUsage(date.toString(), 9, 5_000L)))
            )
            database.mergeUsageSnapshots(
                snapshots = listOf(DailyUsageSnapshot(date.toString(), 9_000L, 1, 200L)),
                earliestEventTimestampMillis = start + 1L,
                todayDateKey = "2026-12-01",
                zoneId = zone,
                appUsageByDate = mapOf(date.toString() to listOf(AppDailyUsage(date.toString(), "b.app", "App B", null, 9_000L))),
                hourlyUsageByDate = mapOf(date.toString() to listOf(HourlyUsage(date.toString(), 10, 9_000L)))
            )

            assertEquals("a.app", database.getAllAppDailyUsage().single().packageName)
            assertEquals(9, database.getAllHourlyUsage().single().hour)
            assertEquals(5_000L, database.getRecentWellbeingRecords(date.toString()).single().screenTimeMillis)
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun databaseVersionOneMigrationPreservesUsageAndAddsNewSchemaOnlyOnce() {
        val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(baseContext.cacheDir, "resilio-v1-migration-${System.currentTimeMillis()}").apply { mkdirs() }
        val databaseName = "resilio-v1.db"
        val legacy = SQLiteDatabase.openOrCreateDatabase(File(directory, databaseName), null)
        val dateKey = "2024-01-03"
        try {
            legacy.execSQL("""CREATE TABLE daily_usage (
                date_key TEXT PRIMARY KEY NOT NULL,
                screen_time_millis INTEGER NOT NULL,
                apps_with_usage INTEGER NOT NULL,
                sampled_at_millis INTEGER NOT NULL
            )""".trimIndent())
            legacy.execSQL("""CREATE TABLE daily_check_ins (
                date_key TEXT PRIMARY KEY NOT NULL, stress_level INTEGER NOT NULL,
                sleep_minutes INTEGER NOT NULL, sleep_quality INTEGER NOT NULL,
                updated_at_millis INTEGER NOT NULL
            )""".trimIndent())
            legacy.execSQL("INSERT INTO daily_usage VALUES (?, ?, ?, ?)", arrayOf<Any?>(dateKey, 3_600_000L, 4, 200L))
            legacy.execSQL("INSERT INTO daily_check_ins VALUES (?, ?, ?, ?, ?)", arrayOf<Any?>(dateKey, 6, 420, 3, 100L))
            legacy.version = 1
        } finally {
            legacy.close()
        }

        val migrated = ResilioDatabase(IsolatedDatabaseContext(baseContext, directory), databaseName)
        try {
            val record = migrated.getRecentWellbeingRecords(dateKey).single()
            assertEquals(3_600_000L, record.screenTimeMillis)
            assertEquals(UsageObservationStatus.LEGACY_UNVERIFIED, record.usageObservationStatus)
            assertEquals(6, record.stressLevel)
            assertEquals(420, record.sleepMinutes)
            assertEquals(3, record.sleepQuality)
            assertEquals(1, record.collectorVersion)
            migrated.saveUsageSnapshot(DailyUsageSnapshot(dateKey, 4_000_000L, 5, 300L))
            assertEquals(4_000_000L, migrated.getRecentWellbeingRecords(dateKey).single().screenTimeMillis)
        } finally {
            migrated.close()
            directory.deleteRecursively()
        }
    }

    @Test
    fun databaseVersionsNineAndTenMigrationPreserveExistingRowsAndAddChildTables() {
        val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
        listOf(9, 10).forEach { version ->
            val directory = File(baseContext.cacheDir, "resilio-v${version}-migration-${System.currentTimeMillis()}").apply { mkdirs() }
            val databaseName = "resilio-v${version}.db"
            val legacy = SQLiteDatabase.openOrCreateDatabase(File(directory, databaseName), null)
            val dateKey = "2024-02-02"
            try {
                legacy.execSQL("""CREATE TABLE daily_usage (
                    date_key TEXT PRIMARY KEY NOT NULL, screen_time_millis INTEGER NOT NULL,
                    apps_with_usage INTEGER NOT NULL, sampled_at_millis INTEGER NOT NULL,
                    observation_status TEXT NOT NULL DEFAULT 'LEGACY_UNVERIFIED'
                )""".trimIndent())
                legacy.execSQL("""CREATE TABLE daily_check_ins (
                    date_key TEXT PRIMARY KEY NOT NULL, stress_level INTEGER NOT NULL,
                    sleep_minutes INTEGER NOT NULL, sleep_quality INTEGER NOT NULL,
                    updated_at_millis INTEGER NOT NULL, late_night_phone_minutes INTEGER,
                    main_phone_purpose TEXT NOT NULL DEFAULT 'UNKNOWN'
                )""".trimIndent())
                val activityDetailColumn = if (version == 10) ", activity_detail TEXT" else ""
                legacy.execSQL("""CREATE TABLE late_night_usage (
                    date_key TEXT NOT NULL, package_name TEXT NOT NULL, app_label TEXT NOT NULL,
                    foreground_millis INTEGER NOT NULL, activity TEXT$activityDetailColumn,
                    intentional INTEGER, productive INTEGER, PRIMARY KEY(date_key, package_name)
                )""".trimIndent())
                legacy.execSQL("INSERT INTO daily_usage VALUES (?, ?, ?, ?, ?)", arrayOf<Any?>(dateKey, 5_400_000L, 6, 200L, "COMPLETE"))
                legacy.execSQL("INSERT INTO daily_check_ins VALUES (?, ?, ?, ?, ?, ?, ?)", arrayOf<Any?>(dateKey, 7, 390, 4, 100L, 45, "STUDY"))
                legacy.version = version
            } finally {
                legacy.close()
            }

            val migrated = ResilioDatabase(IsolatedDatabaseContext(baseContext, directory), databaseName)
            try {
                val record = migrated.getRecentWellbeingRecords(dateKey).single()
                assertEquals(5_400_000L, record.screenTimeMillis)
                assertEquals(UsageObservationStatus.COMPLETE, record.usageObservationStatus)
                assertEquals(7, record.stressLevel)
                assertEquals(390, record.sleepMinutes)
                assertEquals(4, record.sleepQuality)
                assertEquals(1, record.collectorVersion)
                assertTrue(migrated.getAllAppDailyUsage().isEmpty())
                assertTrue(migrated.getAllHourlyUsage().isEmpty())
            } finally {
                migrated.close()
                directory.deleteRecursively()
            }
        }
    }

    @Test
    fun databaseVersionSevenAddsLateNightUsageReviewStorage() {
        val baseContext = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = File(baseContext.cacheDir, "resilio-v7-migration-${System.currentTimeMillis()}").apply { mkdirs() }
        val databaseName = "resilio-v7.db"
        val legacy = SQLiteDatabase.openOrCreateDatabase(File(directory, databaseName), null)
        val usageDate = "2024-01-07"
        try {
            legacy.execSQL("""CREATE TABLE daily_usage (
                date_key TEXT PRIMARY KEY NOT NULL, screen_time_millis INTEGER NOT NULL,
                apps_with_usage INTEGER NOT NULL, sampled_at_millis INTEGER NOT NULL,
                observation_status TEXT NOT NULL DEFAULT 'LEGACY_UNVERIFIED'
            )""".trimIndent())
            legacy.execSQL("""CREATE TABLE daily_check_ins (
                date_key TEXT PRIMARY KEY NOT NULL, stress_level INTEGER NOT NULL,
                sleep_minutes INTEGER NOT NULL, sleep_quality INTEGER NOT NULL,
                updated_at_millis INTEGER NOT NULL, late_night_phone_minutes INTEGER,
                main_phone_purpose TEXT NOT NULL DEFAULT 'UNKNOWN'
            )""".trimIndent())
            legacy.execSQL("INSERT INTO daily_usage VALUES (?, ?, ?, ?, ?)", arrayOf<Any?>(usageDate, 2_700_000L, 3, 100L, "COMPLETE"))
            legacy.execSQL("INSERT INTO daily_check_ins VALUES (?, ?, ?, ?, ?, ?, ?)", arrayOf<Any?>(usageDate, 5, 420, 3, 90L, null, "STUDY"))
            legacy.version = 7
        } finally { legacy.close() }

        val migrated = ResilioDatabase(IsolatedDatabaseContext(baseContext, directory), databaseName)
        try {
            val preserved = migrated.getRecentWellbeingRecords(usageDate).single()
            assertEquals(2_700_000L, preserved.screenTimeMillis)
            assertEquals(UsageObservationStatus.COMPLETE, preserved.usageObservationStatus)
            assertEquals(5, preserved.stressLevel)
            assertEquals(1, preserved.collectorVersion)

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
            val zone = java.time.ZoneId.of("UTC")
            val usageDateKey = java.time.LocalDate.now(zone).minusDays(1).toString()
            database.mergeUsageSnapshots(
                snapshots = listOf(DailyUsageSnapshot(usageDateKey, 3_000L, 2, System.currentTimeMillis())),
                earliestEventTimestampMillis = java.time.Instant.parse("2026-01-01T00:00:00Z").toEpochMilli(),
                todayDateKey = java.time.LocalDate.now(zone).toString(),
                zoneId = zone,
                appUsageByDate = mapOf(usageDateKey to listOf(AppDailyUsage(usageDateKey, "example.app", "Example", null, 3_000L))),
                hourlyUsageByDate = mapOf(usageDateKey to listOf(HourlyUsage(usageDateKey, 9, 3_000L)))
            )
            database.saveLastBackgroundCollectionAt(System.currentTimeMillis())
            database.setHabitCompleted(dateKey, "phone_free_pause", true)
            database.addDailyPractice("Custom practice", "Remove this custom item", "10 minutes")
            database.addFocusTask("Remove this focus task")

            database.deleteAllWellbeingData()

            assertEquals(null, database.getCheckIn(dateKey))
            assertEquals(emptyList<com.team.wellbeing.data.DailyWellbeingRecord>(), database.getAllWellbeingRecords())
            assertEquals(emptyMap<String, Set<String>>(), database.getHabitCompletionsByDate())
            assertTrue(database.getAllAppDailyUsage().isEmpty())
            assertTrue(database.getAllHourlyUsage().isEmpty())
            assertNull(database.getLastBackgroundCollectionAt())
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
