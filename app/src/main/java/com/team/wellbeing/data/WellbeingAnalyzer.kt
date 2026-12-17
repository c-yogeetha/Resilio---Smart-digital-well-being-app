package com.team.wellbeing.data

import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Transparent, offline-first heuristics over the user's own recent records.
 *
 * The comparisons describe associations in self-reported/observed data only.
 * They must not be interpreted as causes, predictions, or clinical conclusions.
 */
object WellbeingAnalyzer {

    fun analyze(records: List<DailyWellbeingRecord>): WellbeingInsights {
        // Keep a 30-day, cleaned series available to the charts. Aggregates and
        // recommendation rules deliberately remain on the most recent 14 days.
        val chartRecords = records
            .distinctBy { it.dateKey }
            .sortedByDescending { it.dateKey }
            .take(CHART_HISTORY_DAYS)
            // Older database versions did not retain collection status. Do not display
            // those historical screen-time values as if they were verified measurements.
            .map { record ->
                if (
                    record.screenTimeMillis != null &&
                    record.usageObservationStatus != UsageObservationStatus.COMPLETE &&
                    record.usageObservationStatus != UsageObservationStatus.PARTIAL
                ) {
                    record.copy(screenTimeMillis = null)
                } else record
            }
        val recent = chartRecords.take(ANALYSIS_WINDOW_DAYS)

        // Partial totals are lower bounds. Keep them available to charts/logs,
        // but never use them in averages, recommendations or matched-day patterns.
        val screenRecords = recent.filter {
            it.screenTimeMillis != null && it.usageObservationStatus == UsageObservationStatus.COMPLETE
        }
        val checkIns = recent.filter {
            it.stressLevel != null && it.sleepMinutes != null && it.sleepQuality != null
        }
        val matched = recent.filter {
            it.screenTimeMillis != null &&
                it.usageObservationStatus == UsageObservationStatus.COMPLETE &&
                it.stressLevel != null
        }

        val averageScreenTime = screenRecords
            .mapNotNull { it.screenTimeMillis }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toLong()

        val averageSleep = checkIns
            .mapNotNull { it.sleepMinutes }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.roundToInt()

        val averageStress = checkIns
            .mapNotNull { it.stressLevel }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()

        val averageSleepQuality = checkIns
            .mapNotNull { it.sleepQuality }
            .takeIf { it.isNotEmpty() }
            ?.average()
            ?.toFloat()

        return WellbeingInsights(
            records = chartRecords,
            averageScreenTimeMillis = averageScreenTime,
            averageSleepMinutes = averageSleep,
            averageStress = averageStress,
            averageSleepQuality = averageSleepQuality,
            screenTimeDays = screenRecords.size,
            checkInDays = checkIns.size,
            matchedDays = matched.size,
            patternSummary = compareMatchedDays(matched),
            recommendations = buildRecommendations(
                screenTimeDays = screenRecords.size,
                checkInDays = checkIns.size,
                averageScreenTimeMillis = averageScreenTime,
                averageSleepMinutes = averageSleep,
                averageStress = averageStress
            )
        )
    }

    private fun compareMatchedDays(
        matchedDays: List<DailyWellbeingRecord>
    ): String {
        if (matchedDays.size < MIN_MATCHED_DAYS) {
            return "Not enough matched days yet. Keep recording screen time and check-ins; Resilio starts comparing your own higher- and lower-use days after at least four matched days."
        }

        val sorted = matchedDays.sortedBy { it.screenTimeMillis ?: 0L }
        val screenValues = sorted.mapNotNull { it.screenTimeMillis }
        val spread = (screenValues.maxOrNull() ?: 0L) - (screenValues.minOrNull() ?: 0L)
        if (spread < MIN_SCREEN_TIME_SPREAD_MILLIS) {
            return "Your recorded screen-time totals have been quite similar so far. Keep tracking; there is not yet enough variation to compare higher- and lower-use days."
        }

        val splitAt = sorted.size / 2
        val lowerUse = sorted.take(splitAt)
        val higherUse = sorted.drop(splitAt)
        val messages = mutableListOf<String>()

        val lowerStress = lowerUse.mapNotNull { it.stressLevel }.averageOrNull()
        val higherStress = higherUse.mapNotNull { it.stressLevel }.averageOrNull()
        if (lowerStress != null && higherStress != null) {
            val difference = higherStress - lowerStress
            if (abs(difference) >= 0.8) {
                val direction = if (difference > 0) "higher" else "lower"
                messages += "Your stress ratings averaged %.1f points %s on higher-screen-time days than on lower-screen-time days."
                    .format(java.util.Locale.getDefault(), abs(difference), direction)
            }
        }

        val lowerSleep = lowerUse.mapNotNull { it.sleepMinutes }.averageOrNull()
        val higherSleep = higherUse.mapNotNull { it.sleepMinutes }.averageOrNull()
        if (lowerSleep != null && higherSleep != null) {
            val differenceMinutes = higherSleep - lowerSleep
            if (abs(differenceMinutes) >= 45.0) {
                val direction = if (differenceMinutes > 0) "more" else "less"
                messages += "You reported about %d minutes %s sleep on higher-screen-time days."
                    .format(
                        java.util.Locale.getDefault(),
                        abs(differenceMinutes).roundToInt(),
                        direction
                    )
            }
        }

        return if (messages.isEmpty()) {
            "No clear difference has appeared between your higher- and lower-screen-time days in the data logged so far. Keep tracking; the comparison updates as new days are added."
        } else {
            messages.joinToString(" ") +
                " These are early associations in your entries, not evidence that one measure caused another."
        }
    }

    private fun buildRecommendations(
        screenTimeDays: Int,
        checkInDays: Int,
        averageScreenTimeMillis: Long?,
        averageSleepMinutes: Int?,
        averageStress: Float?
    ): List<WellbeingRecommendation> {
        val suggestions = mutableListOf<WellbeingRecommendation>()

        if (
            screenTimeDays >= MIN_RECOMMENDATION_DAYS &&
            averageScreenTimeMillis != null &&
            averageScreenTimeMillis >= FOUR_HOURS_MILLIS
        ) {
            suggestions += WellbeingRecommendation(
                title = "Protect one phone-free block",
                explanation = "Your recorded screen time has averaged ${UsageStatsRepository.formatDuration(averageScreenTimeMillis)} per tracked day. Screen time is not automatically good or bad; this is an option only if you want more offline time.",
                action = "Try one 20-minute phone-free window for an activity you choose."
            )
        }

        if (
            checkInDays >= MIN_RECOMMENDATION_DAYS &&
            averageSleepMinutes != null &&
            averageSleepMinutes < SEVEN_HOURS_MINUTES
        ) {
            suggestions += WellbeingRecommendation(
                title = "Experiment with a steadier wind-down",
                explanation = "Your self-reported sleep has averaged ${formatSleepDuration(averageSleepMinutes)} across recent check-ins.",
                action = "Try keeping a consistent wind-down time for the next few days, then compare your check-ins."
            )
        }

        if (
            checkInDays >= MIN_RECOMMENDATION_DAYS &&
            averageStress != null &&
            averageStress >= ELEVATED_STRESS_AVERAGE
        ) {
            suggestions += WellbeingRecommendation(
                title = "Add a small reset to your day",
                explanation = "Your recent self-reported stress ratings have averaged %.1f out of 10.".format(
                    java.util.Locale.getDefault(),
                    averageStress
                ),
                action = "Try a short pause that suits you, and note what was happening on days with higher ratings."
            )
        }

        if (suggestions.isEmpty()) {
            suggestions += WellbeingRecommendation(
                title = "Keep building your baseline",
                explanation = "Resilio will look for changes in your own screen-time and check-in history. A single day is not enough to identify a meaningful personal pattern.",
                action = "Keep Usage Access enabled and add a daily sleep and stress check-in."
            )
        }

        return suggestions
    }

    @JvmName("averageIntListOrNull")
    private fun List<Int>.averageOrNull(): Double? =
        if (isEmpty()) null else average()

    @JvmName("averageLongListOrNull")
    private fun List<Long>.averageOrNull(): Double? =
        if (isEmpty()) null else average()

    private const val CHART_HISTORY_DAYS = 30
    private const val ANALYSIS_WINDOW_DAYS = 14
    private const val MIN_MATCHED_DAYS = 4
    private const val MIN_RECOMMENDATION_DAYS = 3
    private const val MIN_SCREEN_TIME_SPREAD_MILLIS = 30L * 60L * 1000L
    private const val FOUR_HOURS_MILLIS = 4L * 60L * 60L * 1000L
    private const val SEVEN_HOURS_MINUTES = 7 * 60
    private const val ELEVATED_STRESS_AVERAGE = 7.0f
}
