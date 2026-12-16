package com.team.wellbeing.data

/**
 * Builds a portable CSV export from locally stored wellbeing records.
 * Empty measurements remain empty cells; no values are inferred or imputed.
 */
object WellbeingCsvExporter {
    fun build(
        records: List<DailyWellbeingRecord>,
        completedHabitIdsByDate: Map<String, Set<String>>,
        lateNightUsage: List<LateNightAppUsage> = emptyList(),
        appDailyUsage: List<AppDailyUsage> = emptyList(),
        hourlyUsage: List<HourlyUsage> = emptyList()
    ): String = buildString {
        appendLine(
            listOf(
                "date",
                "screen_time_millis",
                "self_reported_stress_1_to_10",
                "self_reported_sleep_minutes",
                "self_reported_sleep_quality_1_to_5",
                "self_reported_late_night_phone_minutes",
                "self_reported_main_phone_purpose",
                "completed_habit_ids",
                "collector_version",
                "unlock_count",
                "first_use_minute",
                "last_use_minute",
                "longest_session_millis"
            ).joinToString(",")
        )

        records.sortedBy { it.dateKey }.forEach { record ->
            val fields = listOf(
                record.dateKey,
                record.screenTimeMillis?.toString().orEmpty(),
                record.stressLevel?.toString().orEmpty(),
                record.sleepMinutes?.toString().orEmpty(),
                record.sleepQuality?.toString().orEmpty(),
                record.lateNightPhoneMinutes?.toString().orEmpty(),
                record.mainPhonePurpose.takeIf { it != PhoneUsePurpose.UNKNOWN }?.name.orEmpty(),
                completedHabitIdsByDate[record.dateKey]
                    .orEmpty()
                    .sorted()
                    .joinToString(";"),
                record.collectorVersion?.toString().orEmpty(),
                record.unlockCount?.toString().orEmpty(),
                record.firstUseMinute?.toString().orEmpty(),
                record.lastUseMinute?.toString().orEmpty(),
                record.longestSessionMillis?.toString().orEmpty()
            )
            appendLine(fields.joinToString(",") { escape(it) })
        }
        if (lateNightUsage.isNotEmpty()) {
            appendLine()
            appendLine("late_night_app_usage")
            appendLine("date,app_name,package_name,foreground_millis,productive,flagged")
            lateNightUsage.sortedWith(compareBy<LateNightAppUsage> { it.dateKey }.thenByDescending { it.foregroundMillis }).forEach { row ->
                appendLine(listOf(
                    row.dateKey, row.appLabel, row.packageName, row.foregroundMillis.toString(),
                    row.productive?.toString().orEmpty(),
                    if (!row.isReviewed) "unreviewed" else row.shouldFlag.toString()
                ).joinToString(",") { escape(it) })
            }
        }
        if (appDailyUsage.isNotEmpty()) {
            appendLine()
            appendLine("app_daily_usage")
            appendLine("date,app_name,package_name,category,foreground_millis")
            appDailyUsage.sortedWith(compareBy<AppDailyUsage> { it.dateKey }.thenByDescending { it.foregroundMillis }).forEach { row ->
                appendLine(listOf(
                    row.dateKey, row.appLabel, row.packageName, row.category.orEmpty(), row.foregroundMillis.toString()
                ).joinToString(",") { escape(it) })
            }
        }
        if (hourlyUsage.isNotEmpty()) {
            appendLine()
            appendLine("hourly_usage")
            appendLine("date,hour,foreground_millis")
            hourlyUsage.sortedWith(compareBy<HourlyUsage> { it.dateKey }.thenBy { it.hour }).forEach { row ->
                appendLine(listOf(
                    row.dateKey, row.hour.toString(), row.foregroundMillis.toString()
                ).joinToString(",") { escape(it) })
            }
        }
    }

    private fun escape(value: String): String {
        val escaped = value.replace("\"", "\"\"")
        return if (escaped.any { it == ',' || it == '"' || it == '\n' || it == '\r' }) {
            "\"" + escaped + "\""
        } else {
            escaped
        }
    }
}
