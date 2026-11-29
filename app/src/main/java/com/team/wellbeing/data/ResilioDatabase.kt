package com.team.wellbeing.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Small offline-first SQLite store for daily self-reported check-ins.
 * The date is the primary key so editing a check-in updates that day's record.
 */
class ResilioDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_CHECK_INS (
                $COLUMN_DATE_KEY TEXT PRIMARY KEY NOT NULL,
                $COLUMN_STRESS INTEGER NOT NULL,
                $COLUMN_SLEEP_MINUTES INTEGER NOT NULL,
                $COLUMN_SLEEP_QUALITY INTEGER NOT NULL,
                $COLUMN_UPDATED_AT INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Keep this method for future, explicit schema migrations.
    }

    fun saveCheckIn(checkIn: DailyCheckIn) {
        val values = ContentValues().apply {
            put(COLUMN_DATE_KEY, checkIn.dateKey)
            put(COLUMN_STRESS, checkIn.stressLevel.coerceIn(1, 10))
            put(COLUMN_SLEEP_MINUTES, checkIn.sleepMinutes.coerceIn(0, 12 * 60))
            put(COLUMN_SLEEP_QUALITY, checkIn.sleepQuality.coerceIn(1, 5))
            put(COLUMN_UPDATED_AT, checkIn.updatedAtMillis)
        }
        writableDatabase.insertWithOnConflict(
            TABLE_CHECK_INS,
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun getCheckIn(dateKey: String): DailyCheckIn? {
        readableDatabase.query(
            TABLE_CHECK_INS,
            arrayOf(
                COLUMN_DATE_KEY,
                COLUMN_STRESS,
                COLUMN_SLEEP_MINUTES,
                COLUMN_SLEEP_QUALITY,
                COLUMN_UPDATED_AT
            ),
            "$COLUMN_DATE_KEY = ?",
            arrayOf(dateKey),
            null,
            null,
            null,
            "1"
        ).use { cursor ->
            if (!cursor.moveToFirst()) return null
            return DailyCheckIn(
                dateKey = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_DATE_KEY)),
                stressLevel = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_STRESS)),
                sleepMinutes = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SLEEP_MINUTES)),
                sleepQuality = cursor.getInt(cursor.getColumnIndexOrThrow(COLUMN_SLEEP_QUALITY)),
                updatedAtMillis = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_UPDATED_AT))
            )
        }
    }

    companion object {
        private const val DATABASE_NAME = "resilio_local.db"
        private const val DATABASE_VERSION = 1

        private const val TABLE_CHECK_INS = "daily_check_ins"
        private const val COLUMN_DATE_KEY = "date_key"
        private const val COLUMN_STRESS = "stress_level"
        private const val COLUMN_SLEEP_MINUTES = "sleep_minutes"
        private const val COLUMN_SLEEP_QUALITY = "sleep_quality"
        private const val COLUMN_UPDATED_AT = "updated_at_millis"
    }
}
