package com.team.wellbeing.baseline

import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.sqrt

data class BaselineObservation(
    val date: LocalDate,
    val screenTimeMillis: Long? = null,
    val sleepMinutes: Int? = null,
    val sleepQuality: Int? = null,
    val stressLevel: Int? = null
)

enum class BaselineMetric {
    SCREEN_TIME,
    SLEEP_DURATION,
    SLEEP_QUALITY,
    STRESS
}

enum class BaselineComparisonStatus {
    WITHIN_REFERENCE_RANGE,
    HIGHER_THAN_REFERENCE_RANGE,
    LOWER_THAN_REFERENCE_RANGE,
    BASELINE_UNAVAILABLE,
    CURRENT_VALUE_UNAVAILABLE
}

data class BaselinePolicy(
    val windowDays: Int = DEFAULT_WINDOW_DAYS,
    val minimumObservations: Int = DEFAULT_MINIMUM_OBSERVATIONS
) {
    init {
        require(windowDays > 0) { "windowDays must be positive" }
        require(minimumObservations >= 3) { "minimumObservations must be at least three" }
        require(minimumObservations <= windowDays) {
            "minimumObservations cannot exceed the number of calendar days in the window"
        }
    }

    companion object {
        const val DEFAULT_WINDOW_DAYS = 14
        const val DEFAULT_MINIMUM_OBSERVATIONS = 5
    }
}

data class BaselineReferenceRange(
    val lowerInclusive: Double,
    val upperInclusive: Double
)

data class MetricBaseline(
    val metric: BaselineMetric,
    val observationCount: Int,
    val average: Double?,
    val median: Double?,
    val minimum: Double?,
    val maximum: Double?,
    val standardDeviation: Double?,
    val referenceRange: BaselineReferenceRange?
) {
    val isAvailable: Boolean
        get() = referenceRange != null
}

data class PersonalBaseline(
    val comparisonDate: LocalDate,
    val windowStartInclusive: LocalDate,
    val windowEndExclusive: LocalDate,
    val policy: BaselinePolicy,
    val metrics: Map<BaselineMetric, MetricBaseline>
)

data class BaselineComparison(
    val metric: BaselineMetric,
    val status: BaselineComparisonStatus,
    val currentValue: Double?,
    val referenceRange: BaselineReferenceRange?
)

data class PersonalBaselineAnalysis(
    val baseline: PersonalBaseline,
    val comparisons: Map<BaselineMetric, BaselineComparison>
)

/**
 * Calculates independent per-metric reference ranges from dated daily observations.
 * The comparison date is excluded; the historical window is [date - windowDays, date).
 * Missing dates are not synthesized, and duplicate historical dates are excluded.
 * With enough values, the range is median ± 3 × 1.4826 × MAD, clipped to the metric's
 * valid domain. A zero MAD falls back to the historical minimum and maximum.
 */
object PersonalBaselineEngine {
    private const val MAD_TO_STANDARD_DEVIATION = 1.4826
    private const val MAD_RANGE_MULTIPLIER = 3.0

    fun analyze(
        historicalObservations: List<BaselineObservation>,
        currentObservation: BaselineObservation,
        policy: BaselinePolicy = BaselinePolicy()
    ): PersonalBaselineAnalysis {
        val windowStart = currentObservation.date.minusDays(policy.windowDays.toLong())
        val uniqueHistoricalDays = historicalObservations
            .filter { it.date >= windowStart && it.date < currentObservation.date }
            .groupBy { it.date }
            .values
            .filter { it.size == 1 }
            .map { it.single() }

        val baselines = BaselineMetric.entries.associateWith { metric ->
            calculateMetricBaseline(
                metric = metric,
                observations = uniqueHistoricalDays,
                minimumObservations = policy.minimumObservations
            )
        }
        val baseline = PersonalBaseline(
            comparisonDate = currentObservation.date,
            windowStartInclusive = windowStart,
            windowEndExclusive = currentObservation.date,
            policy = policy,
            metrics = baselines
        )
        val comparisons = BaselineMetric.entries.associateWith { metric ->
            compare(
                metric = metric,
                currentValue = currentObservation.valueFor(metric),
                baseline = baselines.getValue(metric)
            )
        }

        return PersonalBaselineAnalysis(baseline, comparisons)
    }

    private fun calculateMetricBaseline(
        metric: BaselineMetric,
        observations: List<BaselineObservation>,
        minimumObservations: Int
    ): MetricBaseline {
        val values = observations
            .mapNotNull { it.valueFor(metric) }
            .filter { metric.isValid(it) }
            .sorted()
        if (values.size < minimumObservations) {
            return MetricBaseline(
                metric = metric,
                observationCount = values.size,
                average = null,
                median = null,
                minimum = null,
                maximum = null,
                standardDeviation = null,
                referenceRange = null
            )
        }

        val average = values.average()
        val median = median(values)
        val mad = median(values.map { abs(it - median) }.sorted())
        val range = if (mad == 0.0) {
            BaselineReferenceRange(values.first(), values.last())
        } else {
            val radius = MAD_RANGE_MULTIPLIER * MAD_TO_STANDARD_DEVIATION * mad
            val lower = (median - radius).coerceAtLeast(metric.minimumValue)
            val upper = metric.maximumValue?.let {
                (median + radius).coerceAtMost(it)
            } ?: (median + radius)
            BaselineReferenceRange(lower, upper)
        }

        return MetricBaseline(
            metric = metric,
            observationCount = values.size,
            average = average,
            median = median,
            minimum = values.first(),
            maximum = values.last(),
            standardDeviation = sampleStandardDeviation(values, average),
            referenceRange = range
        )
    }

    private fun compare(
        metric: BaselineMetric,
        currentValue: Double?,
        baseline: MetricBaseline
    ): BaselineComparison {
        if (!baseline.isAvailable) {
            return BaselineComparison(
                metric = metric,
                status = BaselineComparisonStatus.BASELINE_UNAVAILABLE,
                currentValue = currentValue?.takeIf { metric.isValid(it) },
                referenceRange = null
            )
        }

        val validCurrentValue = currentValue?.takeIf { metric.isValid(it) }
        val range = baseline.referenceRange!!
        val status = when {
            validCurrentValue == null -> BaselineComparisonStatus.CURRENT_VALUE_UNAVAILABLE
            validCurrentValue < range.lowerInclusive -> BaselineComparisonStatus.LOWER_THAN_REFERENCE_RANGE
            validCurrentValue > range.upperInclusive -> BaselineComparisonStatus.HIGHER_THAN_REFERENCE_RANGE
            else -> BaselineComparisonStatus.WITHIN_REFERENCE_RANGE
        }
        return BaselineComparison(metric, status, validCurrentValue, range)
    }

    private fun sampleStandardDeviation(values: List<Double>, average: Double): Double {
        val squaredDifferences = values.sumOf { value ->
            val difference = value - average
            difference * difference
        }
        return sqrt(squaredDifferences / (values.size - 1))
    }

    private fun median(sortedValues: List<Double>): Double {
        val middle = sortedValues.size / 2
        return if (sortedValues.size % 2 == 0) {
            (sortedValues[middle - 1] + sortedValues[middle]) / 2.0
        } else {
            sortedValues[middle]
        }
    }

    private fun BaselineObservation.valueFor(metric: BaselineMetric): Double? =
        when (metric) {
            BaselineMetric.SCREEN_TIME -> screenTimeMillis?.toDouble()
            BaselineMetric.SLEEP_DURATION -> sleepMinutes?.toDouble()
            BaselineMetric.SLEEP_QUALITY -> sleepQuality?.toDouble()
            BaselineMetric.STRESS -> stressLevel?.toDouble()
        }

    private fun BaselineMetric.isValid(value: Double): Boolean {
        val maximum = maximumValue
        return value.isFinite() &&
            value >= minimumValue &&
            (maximum == null || value <= maximum)
    }

    private val BaselineMetric.minimumValue: Double
        get() = when (this) {
            BaselineMetric.SCREEN_TIME, BaselineMetric.SLEEP_DURATION -> 0.0
            BaselineMetric.SLEEP_QUALITY, BaselineMetric.STRESS -> 1.0
        }

    private val BaselineMetric.maximumValue: Double?
        get() = when (this) {
            BaselineMetric.SCREEN_TIME -> null
            BaselineMetric.SLEEP_DURATION -> 12.0 * 60.0
            BaselineMetric.SLEEP_QUALITY -> 5.0
            BaselineMetric.STRESS -> 10.0
        }
}
