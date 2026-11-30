package com.team.wellbeing.data

/**
 * Builds a portable CSV export from locally stored wellbeing records.
 * Empty measurements remain empty cells; no values are inferred or imputed.
 */
object WellbeingCsvExporter {
    fun build(
        records: List<DailyWellbeingRecord>,
        completedHabitIdsByDate: Map<String, Set<String>>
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
                "completed_habit_ids"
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
                    .joinToString(";")
            )
            appendLine(fields.joinToString(",") { escape(it) })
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
