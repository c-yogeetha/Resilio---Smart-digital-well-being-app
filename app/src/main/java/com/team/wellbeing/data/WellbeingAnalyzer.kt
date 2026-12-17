package com.team.wellbeing.data

import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Transparent, offline-first comparisons over the user's own dated observations.
 * Missing dates and missing check-in fields are skipped, never imputed as zero.
 * The comparison describes association only; it is not a prediction or diagnosis.
 */
object WellbeingAnalyzer {

    fun analyze(
        records: List<DailyWellbeingRecord>,
        referenceDate: LocalDate? = null
    ): WellbeingInsights {
        val ordered = records.distinctBy { it.dateKey }.sortedByDescending { it.dateKey }
        val endDate = referenceDate ?: ordered.firstOrNull()?.dateKey?.let(LocalDate::parse)
        val startDate = endDate?.minusDays((ANALYSIS_WINDOW_DAYS - 1).toLong())

        // Use a calendar window, not the latest N rows. Sparse histories therefore
        // retain older valid observations without pretending missing dates existed.
        // Preserve migrated values for charts and daily logs. Their provenance is
        // explicit below; they are not silently erased from a returning user's UI.
        val chartRecords = ordered
            .filter { record ->
                val date = LocalDate.parse(record.dateKey)
                startDate == null || (date >= startDate && date <= endDate)
            }
            .take(CHART_HISTORY_DAYS)

        val screenRecords = chartRecords.filter {
            it.screenTimeMillis != null && it.usageObservationStatus == UsageObservationStatus.COMPLETE
        }
        val sleepRecords = chartRecords.mapNotNull { it.sleepMinutes?.let { value -> value.takeIf { it in 0..720 } } }
        val stressRecords = chartRecords.mapNotNull { it.stressLevel?.takeIf { value -> value in 1..10 } }
        val qualityRecords = chartRecords.mapNotNull { it.sleepQuality?.takeIf { value -> value in 1..5 } }
        val checkInDays = chartRecords.count {
            it.sleepMinutes != null || it.sleepQuality != null || it.stressLevel != null
        }
        // A matched day needs observed screen time and a self-reported stress value.
        // Sleep is compared independently and is not required for this pairing.
        val matched = chartRecords.filter {
            it.screenTimeMillis != null &&
                it.usageObservationStatus == UsageObservationStatus.COMPLETE &&
                it.stressLevel in 1..10
        }

        val averageScreenTime = screenRecords.mapNotNull { it.screenTimeMillis }
            .takeIf { it.isNotEmpty() }?.average()?.toLong()
        val averageSleep = sleepRecords.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val averageStress = stressRecords.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val averageSleepQuality = qualityRecords.takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val patternSections = buildPatternSections(chartRecords)

        return WellbeingInsights(
            records = chartRecords,
            averageScreenTimeMillis = averageScreenTime,
            averageSleepMinutes = averageSleep,
            averageStress = averageStress,
            averageSleepQuality = averageSleepQuality,
            screenTimeDays = screenRecords.size,
            checkInDays = checkInDays,
            matchedDays = matched.size,
            patternSummary = comparePatterns(patternSections),
            patternSections = patternSections,
            recommendations = buildRecommendations(
                screenTimeDays = screenRecords.size,
                sleepDays = sleepRecords.size,
                stressDays = stressRecords.size,
                averageScreenTimeMillis = averageScreenTime,
                averageSleepMinutes = averageSleep,
                averageStress = averageStress
            ),
            sleepDays = sleepRecords.size,
            stressDays = stressRecords.size
        )
    }

    private fun comparePatterns(sections: List<WellbeingPatternSection>): String = buildString {
        appendLine("30-day pattern check")
        sections.forEachIndexed { index, section ->
            appendLine("${index + 1}. ${section.title}")
            section.points.forEach { point -> appendLine("   • $point") }
        }
        append("These are descriptive associations in your recorded entries, not evidence that screen time caused a change in sleep or stress.")
    }

    private fun buildPatternSections(records: List<DailyWellbeingRecord>): List<WellbeingPatternSection> {
        val verifiedRecords = records.filter {
            it.usageObservationStatus == UsageObservationStatus.COMPLETE
        }
        val historicalRecords = records.filter {
            it.screenTimeMillis != null &&
                it.usageObservationStatus == UsageObservationStatus.LEGACY_UNVERIFIED
        }

        val overviewParts = buildObservedOverview(records).split(" Early direction: ", limit = 2)
        val recordedData = overviewParts.first()
            .removePrefix("Recorded-data picture:")
            .trim()
        val earlyDirection = overviewParts.getOrNull(1)?.trim()
            ?: "A more reliable day-to-day comparison will appear as more dated entries are saved."

        return buildList {
            add(WellbeingPatternSection("Recorded-data picture", listOf(recordedData)))
            add(WellbeingPatternSection("Early direction", listOf(earlyDirection)))
            add(WellbeingPatternSection("Screen-time comparison", comparePatternSource(verifiedRecords)))
            if (historicalRecords.isNotEmpty()) {
                add(
                    WellbeingPatternSection(
                        "Earlier Resilio records",
                        listOf(
                            "Earlier Resilio records contain ${historicalRecords.size} saved screen-time days, but their collection coverage was not recorded.",
                            "Exploratory historical check (not used in verified averages or baselines)."
                        ) + comparePatternSource(historicalRecords)
                    )
                )
            }
        }
    }

    /** Gives users a useful descriptive result before enough matched days exist for a paired comparison. */
    private fun buildObservedOverview(records: List<DailyWellbeingRecord>): String {
        val ordered = records.sortedBy { it.dateKey }
        val verifiedScreen = ordered.mapNotNull { record ->
            if (record.usageObservationStatus == UsageObservationStatus.COMPLETE) {
                record.screenTimeMillis?.let { record.dateKey to it.toDouble() }
            } else null
        }
        val sleep = ordered.mapNotNull { record ->
            record.sleepMinutes?.takeIf { it in 0..720 }?.let { record.dateKey to it.toDouble() }
        }
        val stress = ordered.mapNotNull { record ->
            record.stressLevel?.takeIf { it in 1..10 }?.let { record.dateKey to it.toDouble() }
        }
        val partialDays = ordered.count { it.screenTimeMillis != null && it.usageObservationStatus == UsageObservationStatus.PARTIAL }
        val legacyDays = ordered.count { it.screenTimeMillis != null && it.usageObservationStatus == UsageObservationStatus.LEGACY_UNVERIFIED }

        val summary = buildList {
            if (verifiedScreen.isNotEmpty()) {
                add("${verifiedScreen.size} verified screen-time days average ${UsageStatsRepository.formatDuration(verifiedScreen.map { it.second }.average().toLong())}.")
            }
            if (sleep.isNotEmpty()) {
                val latest = sleep.last()
                add("${sleep.size} self-reported sleep entries average ${formatSleepDuration(sleep.map { it.second }.average().roundToInt())}; latest ${formatSleepDuration(latest.second.roundToInt())} on ${latest.first}.")
            }
            if (stress.isNotEmpty()) {
                val latest = stress.last()
                add("${stress.size} self-reported stress entries average %.1f/10; latest ${latest.second.roundToInt()}/10 on ${latest.first}.".format(java.util.Locale.getDefault(), stress.map { it.second }.average()))
            }
            if (partialDays > 0) add("$partialDays screen-time readings are incomplete lower bounds and are not included in verified averages.")
            if (legacyDays > 0) add("$legacyDays older screen-time totals have unverified collection coverage and are kept separate.")
        }

        val earlyTrends = buildList {
            trendDescription("Sleep", sleep, 45.0, "minutes")?.let(::add)
            trendDescription("Stress", stress, 0.8, "points")?.let(::add)
            trendDescription("Screen time", verifiedScreen, 30.0 * 60.0 * 1000.0, "time")?.let(::add)
        }
        val summaryText = summary.joinToString(" ").ifBlank {
            "No valid screen-time, sleep or stress values were saved in this 30-day window yet."
        }
        val trendText = earlyTrends.takeIf { it.isNotEmpty() }?.joinToString(" ")
            ?: "A more reliable day-to-day comparison will appear as more dated entries are saved."
        return "Recorded-data picture: $summaryText Early direction: $trendText"
    }

    private fun trendDescription(
        label: String,
        values: List<Pair<String, Double>>,
        threshold: Double,
        unit: String
    ): String? {
        if (values.size < 4) return null
        val split = values.size / 2
        val earlier = values.take(split).map { it.second }.average()
        val recent = values.drop(split).map { it.second }.average()
        val difference = recent - earlier
        if (kotlin.math.abs(difference) < threshold) {
            return "$label entries were similar across the earlier and more recent halves of the recorded sample."
        }
        val direction = if (difference > 0) "higher" else "lower"
        val amount = when (unit) {
            "minutes" -> "${kotlin.math.abs(difference).roundToInt()} minutes"
            "points" -> "%.1f points".format(java.util.Locale.getDefault(), kotlin.math.abs(difference))
            else -> UsageStatsRepository.formatDuration(kotlin.math.abs(difference).toLong())
        }
        return "$label entries averaged $amount $direction in the more recent half of the recorded sample."
    }

    private fun comparePatternSource(records: List<DailyWellbeingRecord>): List<String> {
        val stressPairs = records.mapNotNull { record ->
            val screen = record.screenTimeMillis ?: return@mapNotNull null
            val stress = record.stressLevel?.takeIf { it in 1..10 } ?: return@mapNotNull null
            screen to stress.toDouble()
        }
        val sleepPairs = records.mapNotNull { record ->
            val screen = record.screenTimeMillis ?: return@mapNotNull null
            val sleep = record.sleepMinutes?.takeIf { it in 0..720 } ?: return@mapNotNull null
            screen to sleep.toDouble()
        }

        val stressResult = comparePair(
            label = "Stress",
            pairs = stressPairs,
            minimumDifference = 0.8
        ) { value -> "%.1f points".format(java.util.Locale.getDefault(), value) }
        val sleepResult = comparePair(
            label = "Sleep",
            pairs = sleepPairs,
            minimumDifference = 45.0
        ) { value -> "${value.roundToInt()} minutes" }

        return listOf(stressResult, sleepResult)
    }

    private fun comparePair(
        label: String,
        pairs: List<Pair<Long, Double>>,
        minimumDifference: Double,
        formatDifference: (Double) -> String
    ): String {
        if (pairs.size < MIN_MATCHED_DAYS) {
            return "$label: ${pairs.size} matched days; at least $MIN_MATCHED_DAYS are needed."
        }
        val sorted = pairs.sortedBy { it.first }
        val screenSpread = sorted.last().first - sorted.first().first
        if (screenSpread < MIN_SCREEN_TIME_SPREAD_MILLIS) {
            return "$label: ${pairs.size} matched days are recorded, but screen-time totals have too little variation for a useful comparison."
        }
        val splitAt = sorted.size / 2
        val lowerUse = sorted.take(splitAt).map { it.second }
        val higherUse = sorted.drop(splitAt).map { it.second }
        val difference = higherUse.average() - lowerUse.average()
        if (kotlin.math.abs(difference) < minimumDifference) {
            return "$label: across ${pairs.size} matched days, no clear difference was found between higher- and lower-screen-time days."
        }
        val direction = if (difference > 0) "higher" else "lower"
        return "$label: across ${pairs.size} matched days, averaged ${formatDifference(kotlin.math.abs(difference))} $direction on higher-screen-time days."
    }

    private fun buildRecommendations(
        screenTimeDays: Int,
        sleepDays: Int,
        stressDays: Int,
        averageScreenTimeMillis: Long?,
        averageSleepMinutes: Int?,
        averageStress: Float?
    ): List<WellbeingRecommendation> {
        val suggestions = mutableListOf<WellbeingRecommendation>()

        if (screenTimeDays >= MIN_RECOMMENDATION_DAYS && averageScreenTimeMillis != null && averageScreenTimeMillis >= FOUR_HOURS_MILLIS) {
            suggestions += WellbeingRecommendation(
                title = "Protect one phone-free block",
                explanation = "Your recorded screen time has averaged ${UsageStatsRepository.formatDuration(averageScreenTimeMillis)} per tracked day. Screen time is not automatically good or bad; this is an option only if you want more offline time.",
                action = "Try one 20-minute phone-free window for an activity you choose."
            )
        }

        if (sleepDays >= MIN_RECOMMENDATION_DAYS && averageSleepMinutes != null && averageSleepMinutes < SEVEN_HOURS_MINUTES) {
            suggestions += WellbeingRecommendation(
                title = "Experiment with a steadier wind-down",
                explanation = "Your self-reported sleep has averaged ${formatSleepDuration(averageSleepMinutes)} across available entries.",
                action = "Try keeping a consistent wind-down time for the next few days, then compare your check-ins."
            )
        }

        if (stressDays >= MIN_RECOMMENDATION_DAYS && averageStress != null && averageStress >= ELEVATED_STRESS_AVERAGE) {
            suggestions += WellbeingRecommendation(
                title = "Add a small reset to your day",
                explanation = "Your recent self-reported stress ratings have averaged %.1f out of 10.".format(java.util.Locale.getDefault(), averageStress),
                action = "Try a short pause that suits you, and note what was happening on days with higher ratings."
            )
        }

        if (suggestions.isEmpty()) {
            suggestions += WellbeingRecommendation(
                title = "Keep building your baseline",
                explanation = "Resilio compares only values you actually recorded. It skips missing dates and missing check-in fields instead of guessing them.",
                action = "Keep Usage Access enabled and add a check-in when it suits you."
            )
        }
        return suggestions
    }

    private const val CHART_HISTORY_DAYS = 30
    private const val ANALYSIS_WINDOW_DAYS = 30
    private const val MIN_MATCHED_DAYS = 4
    private const val MIN_RECOMMENDATION_DAYS = 3
    private const val MIN_SCREEN_TIME_SPREAD_MILLIS = 30L * 60L * 1000L
    private const val FOUR_HOURS_MILLIS = 4L * 60L * 60L * 1000L
    private const val SEVEN_HOURS_MINUTES = 7 * 60
    private const val ELEVATED_STRESS_AVERAGE = 7.0f
}
