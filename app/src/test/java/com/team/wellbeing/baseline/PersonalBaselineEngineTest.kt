package com.team.wellbeing.baseline

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalBaselineEngineTest {

    @Test
    fun calculatesStatisticsAndRobustRangeForEachMetric() {
        val history = (1..5).map { day ->
            observation(
                day = day,
                screenTimeMillis = listOf(60L, 120L, 120L, 180L, 6_000L)[day - 1],
                sleepMinutes = listOf(360, 390, 420, 450, 480)[day - 1],
                sleepQuality = listOf(2, 3, 3, 4, 5)[day - 1],
                stressLevel = listOf(2, 4, 4, 6, 8)[day - 1]
            )
        }

        val result = analyze(
            historical = history,
            current = BaselineObservation(comparisonDate, screenTimeMillis = 6_000L)
        )
        val screenTime = result.baseline.metrics.getValue(BaselineMetric.SCREEN_TIME)

        assertEquals(5, screenTime.observationCount)
        assertEquals(1_296.0, screenTime.average!!, 0.001)
        assertEquals(120.0, screenTime.median!!, 0.001)
        assertEquals(60.0, screenTime.minimum!!, 0.001)
        assertEquals(6_000.0, screenTime.maximum!!, 0.001)
        assertTrue(screenTime.standardDeviation!! > 0.0)
        assertTrue(screenTime.referenceRange!!.upperInclusive < screenTime.maximum!!)
        assertEquals(386.868, screenTime.referenceRange!!.upperInclusive, 0.001)
        assertEquals(
            BaselineComparisonStatus.HIGHER_THAN_REFERENCE_RANGE,
            result.comparisons.getValue(BaselineMetric.SCREEN_TIME).status
        )

        assertEquals(420.0, result.baseline.metrics.getValue(BaselineMetric.SLEEP_DURATION).median!!, 0.001)
        assertEquals(3.0, result.baseline.metrics.getValue(BaselineMetric.SLEEP_QUALITY).median!!, 0.001)
        assertEquals(4.0, result.baseline.metrics.getValue(BaselineMetric.STRESS).median!!, 0.001)
    }

    @Test
    fun calculatesEachMetricFromItsOwnAvailableDays() {
        val history = (1..5).map { day ->
            observation(
                day = day,
                screenTimeMillis = day * 60_000L,
                sleepMinutes = if (day < 5) day * 60 else null,
                sleepQuality = day,
                stressLevel = day
            )
        }

        val result = analyze(history)

        assertEquals(5, result.baseline.metrics.getValue(BaselineMetric.SCREEN_TIME).observationCount)
        assertEquals(4, result.baseline.metrics.getValue(BaselineMetric.SLEEP_DURATION).observationCount)
        assertFalse(result.baseline.metrics.getValue(BaselineMetric.SLEEP_DURATION).isAvailable)
        assertEquals(5, result.baseline.metrics.getValue(BaselineMetric.SLEEP_QUALITY).observationCount)
        assertEquals(5, result.baseline.metrics.getValue(BaselineMetric.STRESS).observationCount)
    }

    @Test
    fun ignoresNullAndOutOfDomainObservationsWithoutTreatingThemAsZero() {
        val history = (1..6).map { day ->
            observation(
                day = day,
                screenTimeMillis = when (day) {
                    1 -> null
                    2 -> -1L
                    else -> day * 60_000L
                },
                sleepMinutes = when (day) {
                    1 -> null
                    2 -> -1
                    3 -> 721
                    else -> 360
                },
                sleepQuality = when (day) {
                    1 -> null
                    2 -> 0
                    3 -> 6
                    else -> 3
                },
                stressLevel = when (day) {
                    1 -> null
                    2 -> 0
                    3 -> 11
                    else -> 5
                }
            )
        }

        val result = analyze(history)

        assertEquals(4, result.baseline.metrics.getValue(BaselineMetric.SCREEN_TIME).observationCount)
        assertEquals(3, result.baseline.metrics.getValue(BaselineMetric.SLEEP_DURATION).observationCount)
        assertEquals(3, result.baseline.metrics.getValue(BaselineMetric.SLEEP_QUALITY).observationCount)
        assertEquals(3, result.baseline.metrics.getValue(BaselineMetric.STRESS).observationCount)
        assertNull(result.baseline.metrics.getValue(BaselineMetric.SCREEN_TIME).average)
    }

    @Test
    fun requiresFiveValidObservationsByDefault() {
        val fourDays = (1..4).map { observation(day = it, screenTimeMillis = it.toLong()) }
        val fiveDays = fourDays + observation(day = 5, screenTimeMillis = 5L)

        val insufficient = analyze(fourDays).baseline.metrics.getValue(BaselineMetric.SCREEN_TIME)
        val sufficient = analyze(fiveDays).baseline.metrics.getValue(BaselineMetric.SCREEN_TIME)

        assertEquals(4, insufficient.observationCount)
        assertFalse(insufficient.isAvailable)
        assertNull(insufficient.median)
        assertEquals(5, sufficient.observationCount)
        assertTrue(sufficient.isAvailable)
    }

    @Test
    fun usesInclusiveFourteenDayStartAndExcludesComparisonAndFutureDates() {
        val comparisonDate = LocalDate.of(2026, 2, 15)
        val history = listOf(
            BaselineObservation(comparisonDate.minusDays(15), screenTimeMillis = 1L),
            BaselineObservation(comparisonDate.minusDays(14), screenTimeMillis = 10L),
            BaselineObservation(comparisonDate.minusDays(13), screenTimeMillis = 20L),
            BaselineObservation(comparisonDate.minusDays(12), screenTimeMillis = 30L),
            BaselineObservation(comparisonDate.minusDays(11), screenTimeMillis = 40L),
            BaselineObservation(comparisonDate.minusDays(10), screenTimeMillis = 50L),
            BaselineObservation(comparisonDate, screenTimeMillis = 900L),
            BaselineObservation(comparisonDate.plusDays(1), screenTimeMillis = 1_000L)
        )

        val result = PersonalBaselineEngine.analyze(
            historicalObservations = history,
            currentObservation = BaselineObservation(comparisonDate),
            policy = BaselinePolicy(windowDays = 14, minimumObservations = 5)
        )
        val baseline = result.baseline.metrics.getValue(BaselineMetric.SCREEN_TIME)

        assertEquals(comparisonDate.minusDays(14), result.baseline.windowStartInclusive)
        assertEquals(comparisonDate, result.baseline.windowEndExclusive)
        assertEquals(5, baseline.observationCount)
        assertEquals(30.0, baseline.median!!, 0.001)
        assertEquals(
            BaselineComparisonStatus.CURRENT_VALUE_UNAVAILABLE,
            result.comparisons.getValue(BaselineMetric.SCREEN_TIME).status
        )
    }

    @Test
    fun classifiesCurrentValuesRelativeToThePersonalRange() {
        val history = (1..5).map {
            observation(day = it, screenTimeMillis = 100L)
        }

        fun compare(value: Long) = analyze(
            historical = history,
            current = BaselineObservation(comparisonDate, screenTimeMillis = value)
        ).comparisons.getValue(BaselineMetric.SCREEN_TIME).status

        assertEquals(BaselineComparisonStatus.LOWER_THAN_REFERENCE_RANGE, compare(99L))
        assertEquals(BaselineComparisonStatus.WITHIN_REFERENCE_RANGE, compare(100L))
        assertEquals(BaselineComparisonStatus.HIGHER_THAN_REFERENCE_RANGE, compare(101L))
    }

    @Test
    fun reportsBaselineAndCurrentValueUnavailableSeparately() {
        val emptyBaseline = analyze(emptyList()).comparisons.getValue(BaselineMetric.STRESS)
        assertEquals(BaselineComparisonStatus.BASELINE_UNAVAILABLE, emptyBaseline.status)

        val history = (1..5).map { observation(day = it, stressLevel = 5) }
        val noCurrentStress = analyze(
            historical = history,
            current = BaselineObservation(comparisonDate)
        ).comparisons.getValue(BaselineMetric.STRESS)
        val invalidCurrentStress = analyze(
            historical = history,
            current = BaselineObservation(comparisonDate, stressLevel = 11)
        ).comparisons.getValue(BaselineMetric.STRESS)

        assertEquals(BaselineComparisonStatus.CURRENT_VALUE_UNAVAILABLE, noCurrentStress.status)
        assertEquals(BaselineComparisonStatus.CURRENT_VALUE_UNAVAILABLE, invalidCurrentStress.status)
        assertNull(invalidCurrentStress.currentValue)
    }

    @Test
    fun zeroVariabilityUsesObservedValuesAsRangeWithoutDivisionByZero() {
        val history = (1..5).map { observation(day = it, sleepQuality = 4) }
        val result = analyze(
            historical = history,
            current = BaselineObservation(comparisonDate, sleepQuality = 4)
        )
        val baseline = result.baseline.metrics.getValue(BaselineMetric.SLEEP_QUALITY)

        assertEquals(0.0, baseline.standardDeviation!!, 0.0)
        assertEquals(4.0, baseline.referenceRange!!.lowerInclusive, 0.0)
        assertEquals(4.0, baseline.referenceRange!!.upperInclusive, 0.0)
        assertEquals(
            BaselineComparisonStatus.WITHIN_REFERENCE_RANGE,
            result.comparisons.getValue(BaselineMetric.SLEEP_QUALITY).status
        )
    }

    @Test
    fun emptyHistoryReturnsUnavailableBaselinesForEveryMetric() {
        val result = analyze(emptyList())

        BaselineMetric.entries.forEach { metric ->
            val baseline = result.baseline.metrics.getValue(metric)
            assertEquals(0, baseline.observationCount)
            assertFalse(baseline.isAvailable)
            assertNull(baseline.average)
            assertEquals(
                BaselineComparisonStatus.BASELINE_UNAVAILABLE,
                result.comparisons.getValue(metric).status
            )
        }
    }

    @Test
    fun repeatedAnalysisIsDeterministicAndIgnoresDuplicateDates() {
        val history = (1..5).map { observation(day = it, stressLevel = it) } +
            observation(day = 5, stressLevel = 10)

        val first = analyze(history)
        val repeated = analyze(history)

        assertEquals(first, repeated)
        assertEquals(4, first.baseline.metrics.getValue(BaselineMetric.STRESS).observationCount)
    }

    @Test(expected = IllegalArgumentException::class)
    fun policyCannotUseFewerThanThreeObservations() {
        BaselinePolicy(minimumObservations = 2)
    }

    private fun analyze(
        historical: List<BaselineObservation>,
        current: BaselineObservation = BaselineObservation(comparisonDate)
    ): PersonalBaselineAnalysis = PersonalBaselineEngine.analyze(
        historicalObservations = historical,
        currentObservation = current
    )

    private fun observation(
        day: Int,
        screenTimeMillis: Long? = null,
        sleepMinutes: Int? = null,
        sleepQuality: Int? = null,
        stressLevel: Int? = null
    ) = BaselineObservation(
        date = LocalDate.of(2026, 2, day),
        screenTimeMillis = screenTimeMillis,
        sleepMinutes = sleepMinutes,
        sleepQuality = sleepQuality,
        stressLevel = stressLevel
    )

    companion object {
        private val comparisonDate = LocalDate.of(2026, 2, 15)
    }
}
