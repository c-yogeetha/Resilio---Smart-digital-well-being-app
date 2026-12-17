package com.team.wellbeing.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.time.LocalDate
import java.time.ZoneId

/**
 * Offline-first SQLite store for check-ins and privacy-preserving daily usage totals.
 * The date is the primary key so a refresh updates that day's aggregate.
 */
class ResilioDatabase(context: Context, databaseName: String = DATABASE_NAME) :
    SQLiteOpenHelper(context.applicationContext, databaseName, null, DATABASE_VERSION),
    UsageSnapshotStore {

    override fun onCreate(db: SQLiteDatabase) {
        createCheckInsTable(db)
        createDailyUsageTable(db)
        createHabitCompletionsTable(db)
        createDailyPracticesTable(db)
        createFocusTasksTable(db)
        seedDefaultPractices(db)
        createLateNightUsageTable(db)
        createLateNightWindowsTable(db)
        createAppDailyUsageTable(db)
        createHourlyUsageTable(db)
        createCollectionMetadataTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Ensure the table exists before checking or adding columns. IF NOT EXISTS
        // preserves the records and columns of every existing installation.
        createDailyUsageTable(db)
        if (oldVersion < 3) {
            createHabitCompletionsTable(db)
        }
        if (oldVersion < 4) {
            createDailyPracticesTable(db)
            createFocusTasksTable(db)
            seedDefaultPractices(db)
        }
        // IF NOT EXISTS may leave a pre-existing table unchanged, so inspect columns.
        addColumnIfMissing(
            db, TABLE_DAILY_USAGE, COLUMN_USAGE_STATUS,
            "TEXT NOT NULL DEFAULT '${UsageObservationStatus.LEGACY_UNVERIFIED.name}'"
        )
        if (oldVersion in 4..6) {
            addColumnIfMissing(db, TABLE_FOCUS_TASKS, "scheduled_at_millis", "INTEGER")
            addColumnIfMissing(db, TABLE_FOCUS_TASKS, "duration_minutes", "INTEGER NOT NULL DEFAULT 25")
            addColumnIfMissing(db, TABLE_FOCUS_TASKS, "session_started_at_millis", "INTEGER")
            addColumnIfMissing(db, TABLE_FOCUS_TASKS, "session_completed_at_millis", "INTEGER")
        }
        if (oldVersion < 8) {
            createLateNightUsageTable(db)
        }
        if (oldVersion < 9) {
            createLateNightWindowsTable(db)
        }
        if (oldVersion in 8..9) {
            addColumnIfMissing(db, TABLE_LATE_NIGHT_USAGE, "activity_detail", "TEXT")
        }
        if (oldVersion < 6) {
            addColumnIfMissing(db, TABLE_CHECK_INS, COLUMN_LATE_NIGHT_MINUTES, "INTEGER")
            addColumnIfMissing(
                db, TABLE_CHECK_INS, COLUMN_MAIN_PHONE_PURPOSE,
                "TEXT NOT NULL DEFAULT '${PhoneUsePurpose.UNKNOWN.name}'"
            )
        }

        if (oldVersion < 11) {
            // Very old migrations may already have created daily_usage with the new
            // schema. Guard every ALTER TABLE with PRAGMA table_info to avoid duplicates.
            addColumnIfMissing(db, TABLE_DAILY_USAGE, COLUMN_COLLECTOR_VERSION, "INTEGER NOT NULL DEFAULT 1")
            addColumnIfMissing(db, TABLE_DAILY_USAGE, COLUMN_UNLOCK_COUNT, "INTEGER")
            addColumnIfMissing(db, TABLE_DAILY_USAGE, COLUMN_FIRST_USE_MINUTE, "INTEGER")
            addColumnIfMissing(db, TABLE_DAILY_USAGE, COLUMN_LAST_USE_MINUTE, "INTEGER")
            addColumnIfMissing(db, TABLE_DAILY_USAGE, COLUMN_LONGEST_SESSION_MILLIS, "INTEGER")
            createAppDailyUsageTable(db)
            createHourlyUsageTable(db)
            createCollectionMetadataTable(db)
        }
    }

    private fun addColumnIfMissing(
        db: SQLiteDatabase,
        table: String,
        column: String,
        definition: String
    ) {
        val exists = db.rawQuery("PRAGMA table_info($table)", null).use { cursor ->
            val nameIndex = cursor.getColumnIndexOrThrow("name")
            var found = false
            while (cursor.moveToNext()) {
                if (cursor.getString(nameIndex) == column) {
                    found = true
                    break
                }
            }
            found
        }
        if (!exists) db.execSQL("ALTER TABLE $table ADD COLUMN $column $definition")
    }

    private fun createCheckInsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_CHECK_INS (
                $COLUMN_DATE_KEY TEXT PRIMARY KEY NOT NULL,
                $COLUMN_STRESS INTEGER NOT NULL,
                $COLUMN_SLEEP_MINUTES INTEGER NOT NULL,
                $COLUMN_SLEEP_QUALITY INTEGER NOT NULL,
                $COLUMN_UPDATED_AT INTEGER NOT NULL,
                $COLUMN_LATE_NIGHT_MINUTES INTEGER,
                $COLUMN_MAIN_PHONE_PURPOSE TEXT NOT NULL DEFAULT '${PhoneUsePurpose.UNKNOWN.name}'
            )
            """.trimIndent()
        )
    }

    private fun createDailyUsageTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_DAILY_USAGE (
                $COLUMN_DATE_KEY TEXT PRIMARY KEY NOT NULL,
                $COLUMN_SCREEN_TIME_MILLIS INTEGER NOT NULL,
                $COLUMN_APPS_WITH_USAGE INTEGER NOT NULL,
                $COLUMN_SAMPLED_AT INTEGER NOT NULL,
                $COLUMN_USAGE_STATUS TEXT NOT NULL DEFAULT '${UsageObservationStatus.LEGACY_UNVERIFIED.name}',
                $COLUMN_COLLECTOR_VERSION INTEGER NOT NULL DEFAULT 1,
                $COLUMN_UNLOCK_COUNT INTEGER,
                $COLUMN_FIRST_USE_MINUTE INTEGER,
                $COLUMN_LAST_USE_MINUTE INTEGER,
                $COLUMN_LONGEST_SESSION_MILLIS INTEGER
            )
            """.trimIndent()
        )
    }



    private fun createAppDailyUsageTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_APP_DAILY_USAGE (
            date_key TEXT NOT NULL,
            package_name TEXT NOT NULL,
            app_label TEXT NOT NULL,
            category TEXT,
            foreground_millis INTEGER NOT NULL,
            PRIMARY KEY(date_key, package_name)
        )""".trimIndent())
    }

    private fun createHourlyUsageTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_HOURLY_USAGE (
            date_key TEXT NOT NULL,
            hour INTEGER NOT NULL CHECK(hour >= 0 AND hour <= 23),
            foreground_millis INTEGER NOT NULL,
            PRIMARY KEY(date_key, hour)
        )""".trimIndent())
    }

    private fun createCollectionMetadataTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_COLLECTION_METADATA (
            key TEXT PRIMARY KEY NOT NULL,
            long_value INTEGER NOT NULL
        )""".trimIndent())
    }

    private fun createHabitCompletionsTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS $TABLE_HABIT_COMPLETIONS (
                $COLUMN_DATE_KEY TEXT NOT NULL,
                $COLUMN_HABIT_ID TEXT NOT NULL,
                $COLUMN_HABIT_COMPLETED_AT INTEGER NOT NULL,
                PRIMARY KEY ($COLUMN_DATE_KEY, $COLUMN_HABIT_ID)
            )
            """.trimIndent()
        )
    }


    private fun createDailyPracticesTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_DAILY_PRACTICES (
            id TEXT PRIMARY KEY NOT NULL, title TEXT NOT NULL, description TEXT NOT NULL,
            duration TEXT NOT NULL, is_focus_linked INTEGER NOT NULL DEFAULT 0
        )""".trimIndent())
    }

    private fun createFocusTasksTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_FOCUS_TASKS (
            id INTEGER PRIMARY KEY AUTOINCREMENT, title TEXT NOT NULL,
            is_completed INTEGER NOT NULL DEFAULT 0, created_at_millis INTEGER NOT NULL,
            scheduled_at_millis INTEGER, duration_minutes INTEGER NOT NULL DEFAULT 25,
            session_started_at_millis INTEGER, session_completed_at_millis INTEGER
        )""".trimIndent())
    }

    private fun createLateNightWindowsTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_LATE_NIGHT_WINDOWS (
            date_key TEXT PRIMARY KEY NOT NULL, collected_at_millis INTEGER NOT NULL
        )""".trimIndent())
    }

    fun markLateNightWindowCollected(dateKey: String, collectedAtMillis: Long) {
        val values = ContentValues().apply { put("date_key", dateKey); put("collected_at_millis", collectedAtMillis) }
        writableDatabase.insertWithOnConflict(TABLE_LATE_NIGHT_WINDOWS, null, values, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun wasLateNightWindowCollected(dateKey: String): Boolean = readableDatabase.query(
        TABLE_LATE_NIGHT_WINDOWS, arrayOf("date_key"), "date_key = ?", arrayOf(dateKey), null, null, null
    ).use { it.moveToFirst() }

    private fun createLateNightUsageTable(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE IF NOT EXISTS $TABLE_LATE_NIGHT_USAGE (
            date_key TEXT NOT NULL, package_name TEXT NOT NULL, app_label TEXT NOT NULL,
            foreground_millis INTEGER NOT NULL, activity TEXT, activity_detail TEXT, intentional INTEGER, productive INTEGER,
            PRIMARY KEY(date_key, package_name)
        )""".trimIndent())
    }

    fun replaceLateNightUsage(rows: List<LateNightAppUsage>) {
        val dateKey = rows.firstOrNull()?.dateKey ?: return
        replaceLateNightUsage(dateKey, rows)
    }

    /** Replaces one collected night, removing stale/zero-minute app rows while retaining saved productivity choices. */
    fun replaceLateNightUsage(dateKey: String, rows: List<LateNightAppUsage>) {
        writableDatabase.beginTransaction()
        try {
            val packageNames = rows.map { it.packageName }.distinct()
            if (packageNames.isEmpty()) {
                writableDatabase.delete(TABLE_LATE_NIGHT_USAGE, "date_key = ?", arrayOf(dateKey))
            } else {
                val placeholders = packageNames.joinToString(",") { "?" }
                writableDatabase.delete(
                    TABLE_LATE_NIGHT_USAGE,
                    "date_key = ? AND package_name NOT IN ($placeholders)",
                    arrayOf(dateKey, *packageNames.toTypedArray())
                )
            }
            rows.forEach { row ->
                val values = ContentValues().apply {
                    put("app_label", row.appLabel)
                    put("foreground_millis", row.foregroundMillis)
                    row.productive?.let { put("productive", if (it) 1 else 0) }
                }
                val updated = writableDatabase.update(
                    TABLE_LATE_NIGHT_USAGE, values, "date_key = ? AND package_name = ?", arrayOf(row.dateKey, row.packageName)
                )
                if (updated == 0) {
                    values.put("date_key", row.dateKey)
                    values.put("package_name", row.packageName)
                    writableDatabase.insertOrThrow(TABLE_LATE_NIGHT_USAGE, null, values)
                }
            }
            writableDatabase.setTransactionSuccessful()
        } finally { writableDatabase.endTransaction() }
    }

    fun getLateNightUsage(dateKey: String): List<LateNightAppUsage> = readableDatabase.query(
        TABLE_LATE_NIGHT_USAGE, arrayOf("date_key", "package_name", "app_label", "foreground_millis", "activity", "activity_detail", "intentional", "productive"),
        "date_key = ? AND foreground_millis >= 60000", arrayOf(dateKey), null, null, "foreground_millis DESC"
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(LateNightAppUsage(
            dateKey = cursor.getString(0), packageName = cursor.getString(1), appLabel = cursor.getString(2), foregroundMillis = cursor.getLong(3),
            activity = if (cursor.isNull(4)) null else cursor.getString(4),
            activityDetail = if (cursor.isNull(5)) null else cursor.getString(5),
            intentional = if (cursor.isNull(6)) null else cursor.getInt(6) == 1,
            productive = if (cursor.isNull(7)) null else cursor.getInt(7) == 1
        ))
    } }

    fun getAllLateNightUsage(): List<LateNightAppUsage> = readableDatabase.query(
        TABLE_LATE_NIGHT_USAGE, arrayOf("date_key", "package_name", "app_label", "foreground_millis", "activity", "activity_detail", "intentional", "productive"),
        "foreground_millis >= 60000", null, null, null, "date_key ASC, foreground_millis DESC"
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(LateNightAppUsage(
            dateKey = cursor.getString(0), packageName = cursor.getString(1), appLabel = cursor.getString(2), foregroundMillis = cursor.getLong(3),
            activity = if (cursor.isNull(4)) null else cursor.getString(4),
            activityDetail = if (cursor.isNull(5)) null else cursor.getString(5),
            intentional = if (cursor.isNull(6)) null else cursor.getInt(6) == 1,
            productive = if (cursor.isNull(7)) null else cursor.getInt(7) == 1
        ))
    } }

    fun getLatestLateNightUsage(): List<LateNightAppUsage> {
        val latestDate = readableDatabase.rawQuery("SELECT MAX(date_key) FROM $TABLE_LATE_NIGHT_USAGE", null).use { cursor ->
            if (cursor.moveToFirst() && !cursor.isNull(0)) cursor.getString(0) else null
        } ?: return emptyList()
        return getLateNightUsage(latestDate)
    }

    fun getPendingLateNightReviews(): List<LateNightAppUsage> = readableDatabase.query(
        TABLE_LATE_NIGHT_USAGE, arrayOf("date_key", "package_name", "app_label", "foreground_millis", "activity", "activity_detail", "intentional", "productive"),
        "productive IS NULL", null, null, null, "date_key DESC, foreground_millis DESC"
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(LateNightAppUsage(
            dateKey = cursor.getString(0), packageName = cursor.getString(1), appLabel = cursor.getString(2), foregroundMillis = cursor.getLong(3),
            activity = if (cursor.isNull(4)) null else cursor.getString(4),
            activityDetail = if (cursor.isNull(5)) null else cursor.getString(5),
            intentional = if (cursor.isNull(6)) null else cursor.getInt(6) == 1,
            productive = if (cursor.isNull(7)) null else cursor.getInt(7) == 1
        ))
    } }

    fun saveLateNightReview(row: LateNightAppUsage) {
        val values = ContentValues().apply {
            put("activity", row.activity); put("activity_detail", row.activityDetail)
            row.intentional?.let { put("intentional", if (it) 1 else 0) }
            row.productive?.let { put("productive", if (it) 1 else 0) }
        }
        writableDatabase.update(TABLE_LATE_NIGHT_USAGE, values, "date_key = ? AND package_name = ?", arrayOf(row.dateKey, row.packageName))
    }

    private fun seedDefaultPractices(db: SQLiteDatabase) {
        HabitCatalog.all.forEach { habit ->
            val values = ContentValues().apply {
                put("id", habit.id); put("title", habit.title); put("description", habit.description)
                put("duration", habit.suggestedDuration); put("is_focus_linked", if (habit.isFocusLinked) 1 else 0)
            }
            db.insertWithOnConflict(TABLE_DAILY_PRACTICES, null, values, SQLiteDatabase.CONFLICT_IGNORE)
        }
    }

    fun getDailyPractices(): List<HabitDefinition> = readableDatabase.query(
        TABLE_DAILY_PRACTICES, arrayOf("id", "title", "description", "duration", "is_focus_linked"),
        null, null, null, null, "is_focus_linked DESC, title COLLATE NOCASE ASC"
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(HabitDefinition(
            cursor.getString(0), cursor.getString(1), cursor.getString(2), cursor.getString(3), cursor.getInt(4) == 1
        ))
    } }

    fun addDailyPractice(title: String, description: String, duration: String) {
        val values = ContentValues().apply {
            put("id", "practice_" + java.util.UUID.randomUUID().toString())
            put("title", title.trim()); put("description", description.trim()); put("duration", duration.trim())
            put("is_focus_linked", 0)
        }
        writableDatabase.insertOrThrow(TABLE_DAILY_PRACTICES, null, values)
    }

    fun deleteDailyPractice(id: String) {
        if (id == "focused_session") return
        writableDatabase.delete(TABLE_DAILY_PRACTICES, "id = ?", arrayOf(id))
        writableDatabase.delete(TABLE_HABIT_COMPLETIONS, "$COLUMN_HABIT_ID = ?", arrayOf(id))
    }

    fun getFocusTasks(): List<FocusTask> = readableDatabase.query(
        TABLE_FOCUS_TASKS,
        arrayOf("id", "title", "is_completed", "scheduled_at_millis", "duration_minutes", "session_started_at_millis", "session_completed_at_millis"),
        null, null, null, null, "id DESC"
    ).use { cursor -> buildList {
        while (cursor.moveToNext()) add(
            FocusTask(
                id = cursor.getLong(0),
                title = cursor.getString(1),
                isCompleted = cursor.getInt(2) == 1,
                scheduledAtMillis = if (cursor.isNull(3)) null else cursor.getLong(3),
                durationMinutes = cursor.getInt(4),
                sessionStartedAtMillis = if (cursor.isNull(5)) null else cursor.getLong(5),
                sessionCompletedAtMillis = if (cursor.isNull(6)) null else cursor.getLong(6)
            )
        )
    } }

    fun addFocusTask(title: String, scheduledAtMillis: Long? = null, durationMinutes: Int = FocusSessionTimer.DEFAULT_DURATION_MINUTES): Long {
        val values = ContentValues().apply {
            put("title", title.trim()); put("is_completed", 0); put("created_at_millis", System.currentTimeMillis())
            if (scheduledAtMillis == null) putNull("scheduled_at_millis") else put("scheduled_at_millis", scheduledAtMillis)
            put("duration_minutes", durationMinutes.coerceIn(FocusSessionTimer.MIN_DURATION_MINUTES, FocusSessionTimer.MAX_DURATION_MINUTES))
        }
        return writableDatabase.insertOrThrow(TABLE_FOCUS_TASKS, null, values)
    }

    fun markFocusTaskStarted(id: Long, startedAtMillis: Long) {
        val values = ContentValues().apply {
            put("session_started_at_millis", startedAtMillis)
            putNull("session_completed_at_millis")
            putNull("scheduled_at_millis")
        }
        writableDatabase.update(TABLE_FOCUS_TASKS, values, "id = ?", arrayOf(id.toString()))
    }

    fun markFocusTaskSessionCompleted(id: Long, completedAtMillis: Long) {
        val values = ContentValues().apply {
            put("session_completed_at_millis", completedAtMillis)
            put("is_completed", 1)
        }
        writableDatabase.update(TABLE_FOCUS_TASKS, values, "id = ?", arrayOf(id.toString()))
    }

    fun getActiveFocusTask(): FocusTask? = getFocusTasks().firstOrNull {
        it.sessionStartedAtMillis != null && it.sessionCompletedAtMillis == null
    }

    fun cancelFocusTaskSession(id: Long) {
        val values = ContentValues().apply {
            putNull("session_started_at_millis")
            putNull("session_completed_at_millis")
        }
        writableDatabase.update(TABLE_FOCUS_TASKS, values, "id = ?", arrayOf(id.toString()))
    }

    fun setFocusTaskCompleted(id: Long, completed: Boolean) {
        val values = ContentValues().apply {
            put("is_completed", if (completed) 1 else 0)
            if (completed) {
                put("session_completed_at_millis", System.currentTimeMillis())
                putNull("scheduled_at_millis")
            } else {
                putNull("session_started_at_millis")
                putNull("session_completed_at_millis")
            }
        }
        writableDatabase.update(TABLE_FOCUS_TASKS, values, "id = ?", arrayOf(id.toString()))
    }

    fun deleteFocusTask(id: Long) {
        writableDatabase.delete(TABLE_FOCUS_TASKS, "id = ?", arrayOf(id.toString()))
    }

    /** Returns the habit IDs completed for the requested local calendar day. */
    fun getCompletedHabitIds(dateKey: String): Set<String> =
        readableDatabase.query(
            TABLE_HABIT_COMPLETIONS,
            arrayOf(COLUMN_HABIT_ID),
            "$COLUMN_DATE_KEY = ?",
            arrayOf(dateKey),
            null,
            null,
            null
        ).use { cursor ->
            buildSet {
                while (cursor.moveToNext()) {
                    add(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_HABIT_ID)))
                }
            }
        }

    /** Upserts a completion or removes it when the user unticks the habit. */
    fun setHabitCompleted(dateKey: String, habitId: String, completed: Boolean) {
        if (completed) {
            val values = ContentValues().apply {
                put(COLUMN_DATE_KEY, dateKey)
                put(COLUMN_HABIT_ID, habitId)
                put(COLUMN_HABIT_COMPLETED_AT, System.currentTimeMillis())
            }
            writableDatabase.insertWithOnConflict(
                TABLE_HABIT_COMPLETIONS,
                null,
                values,
                SQLiteDatabase.CONFLICT_REPLACE
            )
        } else {
            writableDatabase.delete(
                TABLE_HABIT_COMPLETIONS,
                "$COLUMN_DATE_KEY = ? AND $COLUMN_HABIT_ID = ?",
                arrayOf(dateKey, habitId)
            )
        }
    }

    fun saveCheckIn(checkIn: DailyCheckIn) {
        val values = ContentValues().apply {
            put(COLUMN_DATE_KEY, checkIn.dateKey)
            put(COLUMN_STRESS, checkIn.stressLevel.coerceIn(1, 10))
            put(COLUMN_SLEEP_MINUTES, checkIn.sleepMinutes.coerceIn(0, 12 * 60))
            put(COLUMN_SLEEP_QUALITY, checkIn.sleepQuality.coerceIn(1, 5))
            put(COLUMN_UPDATED_AT, checkIn.updatedAtMillis)
            if (checkIn.lateNightPhoneMinutes == null) putNull(COLUMN_LATE_NIGHT_MINUTES)
            else put(COLUMN_LATE_NIGHT_MINUTES, checkIn.lateNightPhoneMinutes.coerceIn(0, 12 * 60))
            put(COLUMN_MAIN_PHONE_PURPOSE, checkIn.mainPhonePurpose.name)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_CHECK_INS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getCheckIn(dateKey: String): DailyCheckIn? =
        readableDatabase.query(
            TABLE_CHECK_INS,
            arrayOf(
                COLUMN_DATE_KEY,
                COLUMN_STRESS,
                COLUMN_SLEEP_MINUTES,
                COLUMN_SLEEP_QUALITY,
                COLUMN_UPDATED_AT,
                COLUMN_LATE_NIGHT_MINUTES,
                COLUMN_MAIN_PHONE_PURPOSE
            ),
            "$COLUMN_DATE_KEY = ?",
            arrayOf(dateKey),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            DailyCheckIn(
                dateKey = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_DATE_KEY)),
                stressLevel = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_STRESS)),
                sleepMinutes = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SLEEP_MINUTES)),
                sleepQuality = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SLEEP_QUALITY)),
                updatedAtMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_UPDATED_AT)),
                lateNightPhoneMinutes = cursor.getColumnIndexOrThrow(COLUMN_LATE_NIGHT_MINUTES)
                    .let { index -> if (cursor.isNull(index)) null else cursor.getInt(index) },
                mainPhonePurpose = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_MAIN_PHONE_PURPOSE))
                    .let { value -> runCatching { PhoneUsePurpose.valueOf(value) }.getOrDefault(PhoneUsePurpose.UNKNOWN) }
            )
        }

    /**
     * Merges only observations supported by their event coverage. Collection never
     * deletes a daily_usage row; explicit Delete all local data is the only purge.
     *
     * Child app/hour rows are replaced only when their parent aggregate is written,
     * in the same SQLite transaction.
     */
    override fun mergeUsageSnapshots(
        snapshots: List<DailyUsageSnapshot>,
        earliestEventTimestampMillis: Long?,
        todayDateKey: String,
        zoneId: ZoneId,
        appUsageByDate: Map<String, List<AppDailyUsage>>?,
        hourlyUsageByDate: Map<String, List<HourlyUsage>>?
    ): Set<String> {
        if (earliestEventTimestampMillis == null || snapshots.isEmpty()) return emptySet()
        val db = writableDatabase
        val writtenDates = linkedSetOf<String>()
        db.beginTransaction()
        try {
            snapshots.forEach { incoming ->
                val existing = getUsageSnapshot(incoming.dateKey, db)
                val dayStart = LocalDate.parse(incoming.dateKey)
                    .atStartOfDay(zoneId).toInstant().toEpochMilli()
                val decision = mergeUsage(
                    existing = existing,
                    incoming = incoming,
                    isToday = incoming.dateKey == todayDateKey,
                    isFullyCovered = earliestEventTimestampMillis < dayStart
                )
                if (decision.action == UsageMergeAction.WRITE) {
                    val snapshot = requireNotNull(decision.snapshot)
                    db.insertWithOnConflict(
                        TABLE_DAILY_USAGE,
                        null,
                        usageSnapshotValues(snapshot),
                        SQLiteDatabase.CONFLICT_REPLACE
                    )

                    // Keep aggregate and attribution rows transactionally consistent.
                    appUsageByDate?.let { dailyRows ->
                        if (snapshot.dateKey in dailyRows) {
                            db.delete(TABLE_APP_DAILY_USAGE, "$COLUMN_DATE_KEY = ?", arrayOf(snapshot.dateKey))
                            dailyRows[snapshot.dateKey].orEmpty().forEach { row ->
                                require(row.dateKey == snapshot.dateKey) { "App usage child date must match its daily snapshot" }
                                val values = ContentValues().apply {
                                    put(COLUMN_DATE_KEY, row.dateKey)
                                    put(COLUMN_PACKAGE_NAME, row.packageName)
                                    put(COLUMN_APP_LABEL, row.appLabel)
                                    put(COLUMN_CATEGORY, row.category)
                                    put(COLUMN_FOREGROUND_MILLIS, row.foregroundMillis.coerceAtLeast(0L))
                                }
                                db.insertOrThrow(TABLE_APP_DAILY_USAGE, null, values)
                            }
                        }
                    }
                    hourlyUsageByDate?.let { hourlyRows ->
                        if (snapshot.dateKey in hourlyRows) {
                            db.delete(TABLE_HOURLY_USAGE, "$COLUMN_DATE_KEY = ?", arrayOf(snapshot.dateKey))
                            hourlyRows[snapshot.dateKey].orEmpty().forEach { row ->
                                require(row.dateKey == snapshot.dateKey) { "Hourly usage child date must match its daily snapshot" }
                                require(row.hour in 0..23) { "hour must be between 0 and 23" }
                                val values = ContentValues().apply {
                                    put(COLUMN_DATE_KEY, row.dateKey)
                                    put(COLUMN_HOUR, row.hour)
                                    put(COLUMN_FOREGROUND_MILLIS, row.foregroundMillis.coerceAtLeast(0L))
                                }
                                db.insertOrThrow(TABLE_HOURLY_USAGE, null, values)
                            }
                        }
                    }
                    writtenDates += snapshot.dateKey
                }
            }

            // Detailed attribution is retained for 180 days; daily aggregates remain
            // available for long-term trends and check-in comparisons.
            val retentionCutoff = LocalDate.parse(todayDateKey).minusDays(180).toString()
            db.delete(TABLE_APP_DAILY_USAGE, "$COLUMN_DATE_KEY < ?", arrayOf(retentionCutoff))
            db.delete(TABLE_HOURLY_USAGE, "$COLUMN_DATE_KEY < ?", arrayOf(retentionCutoff))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return writtenDates
    }

    private fun getUsageSnapshot(dateKey: String, db: SQLiteDatabase): DailyUsageSnapshot? =
        db.query(
            TABLE_DAILY_USAGE,
            arrayOf(
                COLUMN_DATE_KEY, COLUMN_SCREEN_TIME_MILLIS, COLUMN_APPS_WITH_USAGE,
                COLUMN_SAMPLED_AT, COLUMN_USAGE_STATUS, COLUMN_COLLECTOR_VERSION,
                COLUMN_UNLOCK_COUNT, COLUMN_FIRST_USE_MINUTE, COLUMN_LAST_USE_MINUTE,
                COLUMN_LONGEST_SESSION_MILLIS
            ),
            "$COLUMN_DATE_KEY = ?",
            arrayOf(dateKey),
            null, null, null, "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            DailyUsageSnapshot(
                dateKey = cursor.getString(0),
                totalForegroundMillis = cursor.getLong(1),
                appsWithUsage = cursor.getInt(2),
                sampledAtMillis = cursor.getLong(3),
                observationStatus = UsageObservationStatus.valueOf(cursor.getString(4)),
                collectorVersion = cursor.getInt(5),
                unlockCount = if (cursor.isNull(6)) null else cursor.getInt(6),
                firstUseMinute = if (cursor.isNull(7)) null else cursor.getInt(7),
                lastUseMinute = if (cursor.isNull(8)) null else cursor.getInt(8),
                longestSessionMillis = if (cursor.isNull(9)) null else cursor.getLong(9)
            )
        }

    private fun usageSnapshotValues(snapshot: DailyUsageSnapshot) = ContentValues().apply {
        put(COLUMN_DATE_KEY, snapshot.dateKey)
        put(COLUMN_SCREEN_TIME_MILLIS, snapshot.totalForegroundMillis.coerceAtLeast(0L))
        put(COLUMN_APPS_WITH_USAGE, snapshot.appsWithUsage.coerceAtLeast(0))
        put(COLUMN_SAMPLED_AT, snapshot.sampledAtMillis)
        put(COLUMN_USAGE_STATUS, snapshot.observationStatus.name)
        put(COLUMN_COLLECTOR_VERSION, snapshot.collectorVersion.coerceAtLeast(1))
        snapshot.unlockCount?.let { put(COLUMN_UNLOCK_COUNT, it) } ?: putNull(COLUMN_UNLOCK_COUNT)
        snapshot.firstUseMinute?.let { put(COLUMN_FIRST_USE_MINUTE, it) } ?: putNull(COLUMN_FIRST_USE_MINUTE)
        snapshot.lastUseMinute?.let { put(COLUMN_LAST_USE_MINUTE, it) } ?: putNull(COLUMN_LAST_USE_MINUTE)
        snapshot.longestSessionMillis?.let { put(COLUMN_LONGEST_SESSION_MILLIS, it) } ?: putNull(COLUMN_LONGEST_SESSION_MILLIS)
    }

    fun saveUsageSnapshot(snapshot: DailyUsageSnapshot) {
        writableDatabase.insertWithOnConflict(
            TABLE_DAILY_USAGE,
            null,
            usageSnapshotValues(snapshot),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    override fun saveLastBackgroundCollectionAt(timestampMillis: Long) {
        val values = ContentValues().apply {
            put(COLUMN_METADATA_KEY, LAST_BACKGROUND_COLLECTION_KEY)
            put(COLUMN_METADATA_LONG_VALUE, timestampMillis)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_COLLECTION_METADATA, null, values, SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getLastBackgroundCollectionAt(): Long? =
        readableDatabase.query(
            TABLE_COLLECTION_METADATA,
            arrayOf(COLUMN_METADATA_LONG_VALUE),
            "$COLUMN_METADATA_KEY = ?",
            arrayOf(LAST_BACKGROUND_COLLECTION_KEY),
            null, null, null, "1"
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else null }

    fun getAllAppDailyUsage(): List<AppDailyUsage> =
        readableDatabase.query(
            TABLE_APP_DAILY_USAGE,
            arrayOf(COLUMN_DATE_KEY, COLUMN_PACKAGE_NAME, COLUMN_APP_LABEL, COLUMN_CATEGORY, COLUMN_FOREGROUND_MILLIS),
            null, null, null, null, "$COLUMN_DATE_KEY ASC, $COLUMN_FOREGROUND_MILLIS DESC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    AppDailyUsage(
                        dateKey = cursor.getString(0),
                        packageName = cursor.getString(1),
                        appLabel = cursor.getString(2),
                        category = if (cursor.isNull(3)) null else cursor.getString(3),
                        foregroundMillis = cursor.getLong(4)
                    )
                )
            }
        }

    fun getAllHourlyUsage(): List<HourlyUsage> =
        readableDatabase.query(
            TABLE_HOURLY_USAGE,
            arrayOf(COLUMN_DATE_KEY, COLUMN_HOUR, COLUMN_FOREGROUND_MILLIS),
            null, null, null, null, "$COLUMN_DATE_KEY ASC, $COLUMN_HOUR ASC"
        ).use { cursor ->
            buildList {
                while (cursor.moveToNext()) add(
                    HourlyUsage(cursor.getString(0), cursor.getInt(1), cursor.getLong(2))
                )
            }
        }

    fun getRecentWellbeingRecords(
        sinceDateKey: String,
        limit: Int = 14,
        untilDateKeyExclusive: String? = null
    ): List<DailyWellbeingRecord> {
        val upperBoundClause = if (untilDateKeyExclusive == null) "" else "AND dates.$COLUMN_DATE_KEY < ?"
        val sql = """
            SELECT
                dates.$COLUMN_DATE_KEY AS date_key,
                usage.$COLUMN_SCREEN_TIME_MILLIS AS screen_time_millis,
                usage.$COLUMN_USAGE_STATUS AS usage_status,
                usage.$COLUMN_COLLECTOR_VERSION AS collector_version,
                usage.$COLUMN_UNLOCK_COUNT AS unlock_count,
                usage.$COLUMN_FIRST_USE_MINUTE AS first_use_minute,
                usage.$COLUMN_LAST_USE_MINUTE AS last_use_minute,
                usage.$COLUMN_LONGEST_SESSION_MILLIS AS longest_session_millis,
                checkins.$COLUMN_STRESS AS stress_level,
                checkins.$COLUMN_SLEEP_MINUTES AS sleep_minutes,
                checkins.$COLUMN_SLEEP_QUALITY AS sleep_quality,
                checkins.$COLUMN_LATE_NIGHT_MINUTES AS late_night_phone_minutes,
                checkins.$COLUMN_MAIN_PHONE_PURPOSE AS main_phone_purpose
            FROM (
                SELECT $COLUMN_DATE_KEY FROM $TABLE_DAILY_USAGE
                UNION
                SELECT $COLUMN_DATE_KEY FROM $TABLE_CHECK_INS
            ) AS dates
            LEFT JOIN $TABLE_DAILY_USAGE AS usage
                ON usage.$COLUMN_DATE_KEY = dates.$COLUMN_DATE_KEY
            LEFT JOIN $TABLE_CHECK_INS AS checkins
                ON checkins.$COLUMN_DATE_KEY = dates.$COLUMN_DATE_KEY
            WHERE dates.$COLUMN_DATE_KEY >= ? $upperBoundClause
            ORDER BY dates.$COLUMN_DATE_KEY DESC
            LIMIT ?
        """.trimIndent()
        val args = if (untilDateKeyExclusive == null) {
            arrayOf(sinceDateKey, limit.coerceIn(1, 60).toString())
        } else {
            arrayOf(sinceDateKey, untilDateKeyExclusive, limit.coerceIn(1, 60).toString())
        }
        return readableDatabase.rawQuery(sql, args).use { cursor ->
            buildList {
                val date = cursor.getColumnIndexOrThrow("date_key")
                val screen = cursor.getColumnIndexOrThrow("screen_time_millis")
                val status = cursor.getColumnIndexOrThrow("usage_status")
                val collectorVersion = cursor.getColumnIndexOrThrow("collector_version")
                val unlockCount = cursor.getColumnIndexOrThrow("unlock_count")
                val firstUseMinute = cursor.getColumnIndexOrThrow("first_use_minute")
                val lastUseMinute = cursor.getColumnIndexOrThrow("last_use_minute")
                val longestSessionMillis = cursor.getColumnIndexOrThrow("longest_session_millis")
                val stress = cursor.getColumnIndexOrThrow("stress_level")
                val sleep = cursor.getColumnIndexOrThrow("sleep_minutes")
                val quality = cursor.getColumnIndexOrThrow("sleep_quality")
                val lateNight = cursor.getColumnIndexOrThrow("late_night_phone_minutes")
                val purpose = cursor.getColumnIndexOrThrow("main_phone_purpose")
                while (cursor.moveToNext()) add(
                    DailyWellbeingRecord(
                        dateKey = cursor.getString(date),
                        screenTimeMillis = if (cursor.isNull(screen)) null else cursor.getLong(screen),
                        stressLevel = if (cursor.isNull(stress)) null else cursor.getInt(stress),
                        sleepMinutes = if (cursor.isNull(sleep)) null else cursor.getInt(sleep),
                        sleepQuality = if (cursor.isNull(quality)) null else cursor.getInt(quality),
                        usageObservationStatus = if (cursor.isNull(status)) null else UsageObservationStatus.valueOf(cursor.getString(status)),
                        lateNightPhoneMinutes = if (cursor.isNull(lateNight)) null else cursor.getInt(lateNight),
                        mainPhonePurpose = if (cursor.isNull(purpose)) PhoneUsePurpose.UNKNOWN else
                            runCatching { PhoneUsePurpose.valueOf(cursor.getString(purpose)) }.getOrDefault(PhoneUsePurpose.UNKNOWN),
                        collectorVersion = if (cursor.isNull(collectorVersion)) null else cursor.getInt(collectorVersion),
                        unlockCount = if (cursor.isNull(unlockCount)) null else cursor.getInt(unlockCount),
                        firstUseMinute = if (cursor.isNull(firstUseMinute)) null else cursor.getInt(firstUseMinute),
                        lastUseMinute = if (cursor.isNull(lastUseMinute)) null else cursor.getInt(lastUseMinute),
                        longestSessionMillis = if (cursor.isNull(longestSessionMillis)) null else cursor.getLong(longestSessionMillis)
                    )
                )
            }
        }
    }

    /** Returns the complete local history for a user-requested export. */
    fun getAllWellbeingRecords(): List<DailyWellbeingRecord> {
        val sql = """
            SELECT
                dates.$COLUMN_DATE_KEY AS date_key,
                usage.$COLUMN_SCREEN_TIME_MILLIS AS screen_time_millis,
                usage.$COLUMN_USAGE_STATUS AS usage_status,
                usage.$COLUMN_COLLECTOR_VERSION AS collector_version,
                usage.$COLUMN_UNLOCK_COUNT AS unlock_count,
                usage.$COLUMN_FIRST_USE_MINUTE AS first_use_minute,
                usage.$COLUMN_LAST_USE_MINUTE AS last_use_minute,
                usage.$COLUMN_LONGEST_SESSION_MILLIS AS longest_session_millis,
                checkins.$COLUMN_STRESS AS stress_level,
                checkins.$COLUMN_SLEEP_MINUTES AS sleep_minutes,
                checkins.$COLUMN_SLEEP_QUALITY AS sleep_quality,
                checkins.$COLUMN_LATE_NIGHT_MINUTES AS late_night_phone_minutes,
                checkins.$COLUMN_MAIN_PHONE_PURPOSE AS main_phone_purpose
            FROM (
                SELECT $COLUMN_DATE_KEY FROM $TABLE_DAILY_USAGE
                UNION
                SELECT $COLUMN_DATE_KEY FROM $TABLE_CHECK_INS
                UNION
                SELECT $COLUMN_DATE_KEY FROM $TABLE_HABIT_COMPLETIONS
                UNION
                SELECT $COLUMN_DATE_KEY FROM $TABLE_APP_DAILY_USAGE
                UNION
                SELECT $COLUMN_DATE_KEY FROM $TABLE_HOURLY_USAGE
            ) AS dates
            LEFT JOIN $TABLE_DAILY_USAGE AS usage
                ON usage.$COLUMN_DATE_KEY = dates.$COLUMN_DATE_KEY
            LEFT JOIN $TABLE_CHECK_INS AS checkins
                ON checkins.$COLUMN_DATE_KEY = dates.$COLUMN_DATE_KEY
            ORDER BY dates.$COLUMN_DATE_KEY ASC
        """.trimIndent()

        return readableDatabase.rawQuery(sql, null).use { cursor ->
            buildList {
                val dateIndex = cursor.getColumnIndexOrThrow("date_key")
                val screenTimeIndex = cursor.getColumnIndexOrThrow("screen_time_millis")
                val usageStatusIndex = cursor.getColumnIndexOrThrow("usage_status")
                val collectorVersionIndex = cursor.getColumnIndexOrThrow("collector_version")
                val unlockCountIndex = cursor.getColumnIndexOrThrow("unlock_count")
                val firstUseMinuteIndex = cursor.getColumnIndexOrThrow("first_use_minute")
                val lastUseMinuteIndex = cursor.getColumnIndexOrThrow("last_use_minute")
                val longestSessionMillisIndex = cursor.getColumnIndexOrThrow("longest_session_millis")
                val stressIndex = cursor.getColumnIndexOrThrow("stress_level")
                val sleepIndex = cursor.getColumnIndexOrThrow("sleep_minutes")
                val qualityIndex = cursor.getColumnIndexOrThrow("sleep_quality")
                val lateNightIndex = cursor.getColumnIndexOrThrow("late_night_phone_minutes")
                val purposeIndex = cursor.getColumnIndexOrThrow("main_phone_purpose")
                while (cursor.moveToNext()) {
                    add(
                        DailyWellbeingRecord(
                            dateKey = cursor.getString(dateIndex),
                            screenTimeMillis = if (cursor.isNull(screenTimeIndex)) null else cursor.getLong(screenTimeIndex),
                            stressLevel = if (cursor.isNull(stressIndex)) null else cursor.getInt(stressIndex),
                            sleepMinutes = if (cursor.isNull(sleepIndex)) null else cursor.getInt(sleepIndex),
                            sleepQuality = if (cursor.isNull(qualityIndex)) null else cursor.getInt(qualityIndex),
                            usageObservationStatus = if (cursor.isNull(usageStatusIndex)) null else UsageObservationStatus.valueOf(cursor.getString(usageStatusIndex)),
                            lateNightPhoneMinutes = if (cursor.isNull(lateNightIndex)) null else cursor.getInt(lateNightIndex),
                            mainPhonePurpose = if (cursor.isNull(purposeIndex)) PhoneUsePurpose.UNKNOWN else
                                runCatching { PhoneUsePurpose.valueOf(cursor.getString(purposeIndex)) }.getOrDefault(PhoneUsePurpose.UNKNOWN),
                            collectorVersion = if (cursor.isNull(collectorVersionIndex)) null else cursor.getInt(collectorVersionIndex),
                            unlockCount = if (cursor.isNull(unlockCountIndex)) null else cursor.getInt(unlockCountIndex),
                            firstUseMinute = if (cursor.isNull(firstUseMinuteIndex)) null else cursor.getInt(firstUseMinuteIndex),
                            lastUseMinute = if (cursor.isNull(lastUseMinuteIndex)) null else cursor.getInt(lastUseMinuteIndex),
                            longestSessionMillis = if (cursor.isNull(longestSessionMillisIndex)) null else cursor.getLong(longestSessionMillisIndex)
                        )
                    )
                }
            }
        }
    }

    /** Returns completed habit IDs grouped by local calendar date for CSV export. */
    fun getHabitCompletionsByDate(): Map<String, Set<String>> =
        readableDatabase.query(
            TABLE_HABIT_COMPLETIONS,
            arrayOf(COLUMN_DATE_KEY, COLUMN_HABIT_ID),
            null,
            null,
            null,
            null,
            "$COLUMN_DATE_KEY ASC, $COLUMN_HABIT_ID ASC"
        ).use { cursor ->
            buildMap {
                val dateIndex = cursor.getColumnIndexOrThrow(COLUMN_DATE_KEY)
                val habitIndex = cursor.getColumnIndexOrThrow(COLUMN_HABIT_ID)
                while (cursor.moveToNext()) {
                    val date = cursor.getString(dateIndex)
                    val habitId = cursor.getString(habitIndex)
                    put(date, get(date).orEmpty() + habitId)
                }
            }
        }

    /** Removes all user-generated records without changing the database schema. */
    fun deleteAllWellbeingData() {
        writableDatabase.beginTransaction()
        try {
            writableDatabase.delete(TABLE_CHECK_INS, null, null)
            writableDatabase.delete(TABLE_DAILY_USAGE, null, null)
            writableDatabase.delete(TABLE_LATE_NIGHT_USAGE, null, null)
            writableDatabase.delete(TABLE_LATE_NIGHT_WINDOWS, null, null)
            writableDatabase.delete(TABLE_APP_DAILY_USAGE, null, null)
            writableDatabase.delete(TABLE_HOURLY_USAGE, null, null)
            writableDatabase.delete(TABLE_COLLECTION_METADATA, null, null)
            writableDatabase.delete(TABLE_HABIT_COMPLETIONS, null, null)
            writableDatabase.delete(TABLE_FOCUS_TASKS, null, null)
            writableDatabase.delete(TABLE_DAILY_PRACTICES, null, null)
            seedDefaultPractices(writableDatabase)
            writableDatabase.setTransactionSuccessful()
        } finally {
            writableDatabase.endTransaction()
        }
    }

    companion object {
        private const val DATABASE_NAME = "resilio_local.db"
        private const val DATABASE_VERSION = 11

        private const val TABLE_CHECK_INS = "daily_check_ins"
        private const val TABLE_DAILY_USAGE = "daily_usage"
        private const val TABLE_HABIT_COMPLETIONS = "habit_completions"
        private const val TABLE_DAILY_PRACTICES = "daily_practices"
        private const val TABLE_FOCUS_TASKS = "focus_tasks"
        private const val TABLE_LATE_NIGHT_USAGE = "late_night_usage"
        private const val TABLE_LATE_NIGHT_WINDOWS = "late_night_windows"
        private const val TABLE_APP_DAILY_USAGE = "app_daily_usage"
        private const val TABLE_HOURLY_USAGE = "hourly_usage"
        private const val TABLE_COLLECTION_METADATA = "collection_metadata"

        private const val COLUMN_DATE_KEY = "date_key"
        private const val COLUMN_STRESS = "stress_level"
        private const val COLUMN_SLEEP_MINUTES = "sleep_minutes"
        private const val COLUMN_SLEEP_QUALITY = "sleep_quality"
        private const val COLUMN_UPDATED_AT = "updated_at_millis"
        private const val COLUMN_LATE_NIGHT_MINUTES = "late_night_phone_minutes"
        private const val COLUMN_MAIN_PHONE_PURPOSE = "main_phone_purpose"

        private const val COLUMN_SCREEN_TIME_MILLIS = "screen_time_millis"
        private const val COLUMN_APPS_WITH_USAGE = "apps_with_usage"
        private const val COLUMN_SAMPLED_AT = "sampled_at_millis"
        private const val COLUMN_USAGE_STATUS = "observation_status"
        private const val COLUMN_COLLECTOR_VERSION = "collector_version"
        private const val COLUMN_UNLOCK_COUNT = "unlock_count"
        private const val COLUMN_FIRST_USE_MINUTE = "first_use_minute"
        private const val COLUMN_LAST_USE_MINUTE = "last_use_minute"
        private const val COLUMN_LONGEST_SESSION_MILLIS = "longest_session_millis"
        private const val COLUMN_PACKAGE_NAME = "package_name"
        private const val COLUMN_APP_LABEL = "app_label"
        private const val COLUMN_CATEGORY = "category"
        private const val COLUMN_FOREGROUND_MILLIS = "foreground_millis"
        private const val COLUMN_HOUR = "hour"
        private const val COLUMN_METADATA_KEY = "key"
        private const val COLUMN_METADATA_LONG_VALUE = "long_value"
        private const val LAST_BACKGROUND_COLLECTION_KEY = "last_background_collection_millis"
        private const val COLUMN_HABIT_ID = "habit_id"
        private const val COLUMN_HABIT_COMPLETED_AT = "completed_at_millis"
    }
}
