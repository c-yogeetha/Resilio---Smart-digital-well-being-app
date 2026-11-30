package com.resilio.ml.plana

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanAStressLevelInferenceTest {
    private val tolerance = 1e-8

    @Test
    fun matchesAllPythonReferencePredictions() {
        val cases = listOf(
            Triple(PlanAStressLevelInput(5.0, 7.0), 6.505671825286081, "typical"),
            Triple(PlanAStressLevelInput(7.25, 6.5), 8.606579166636767, "fractional"),
            Triple(PlanAStressLevelInput(1.0, 4.0), 2.812757863330024, "minimum corner"),
            Triple(PlanAStressLevelInput(10.0, 9.0), 11.140728867931475, "maximum corner"),
            Triple(PlanAStressLevelInput(1.0, 9.0), 2.7587161770433877, "screen minimum, sleep maximum"),
            Triple(PlanAStressLevelInput(10.0, 4.0), 11.19477055421811, "screen maximum, sleep minimum"),
        )

        for ((input, expected, description) in cases) {
            val actual = PlanAStressLevelRegressor.predict(input)
            assertEquals(description, expected, actual, tolerance)
        }
    }

    @Test
    fun acceptsInclusiveInputBoundaries() {
        val minimum = PlanAStressLevelRegressor.predict(
            PlanAStressLevelInput(
                screenTimeHours = PlanAStressLevelRegressor.MIN_SCREEN_TIME_HOURS,
                sleepHours = PlanAStressLevelRegressor.MIN_SLEEP_HOURS,
            ),
        )
        val maximum = PlanAStressLevelRegressor.predict(
            PlanAStressLevelInput(
                screenTimeHours = PlanAStressLevelRegressor.MAX_SCREEN_TIME_HOURS,
                sleepHours = PlanAStressLevelRegressor.MAX_SLEEP_HOURS,
            ),
        )

        assertEquals(2.812757863330024, minimum, tolerance)
        assertEquals(11.140728867931475, maximum, tolerance)
    }

    @Test
    fun namedArgumentsPreserveFeatureMeaningRegardlessOfConstructionOrder() {
        val normalOrder = PlanAStressLevelInput(
            screenTimeHours = 5.0,
            sleepHours = 7.0,
        )
        val reversedNamedOrder = PlanAStressLevelInput(
            sleepHours = 7.0,
            screenTimeHours = 5.0,
        )

        assertEquals(
            PlanAStressLevelRegressor.predict(normalOrder),
            PlanAStressLevelRegressor.predict(reversedNamedOrder),
            0.0,
        )
    }

    @Test
    fun rejectsScreenTimeOutsideInclusiveRange() {
        assertInvalid(PlanAStressLevelInput(0.999, 7.0), "screen_time_hrs")
        assertInvalid(PlanAStressLevelInput(10.001, 7.0), "screen_time_hrs")
    }

    @Test
    fun rejectsSleepOutsideInclusiveRange() {
        assertInvalid(PlanAStressLevelInput(5.0, 3.999), "sleep_hrs")
        assertInvalid(PlanAStressLevelInput(5.0, 9.001), "sleep_hrs")
    }

    @Test
    fun rejectsNanAndBothInfinitiesForEachFeature() {
        val invalidValues = listOf(Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)

        for (invalid in invalidValues) {
            assertInvalid(PlanAStressLevelInput(invalid, 7.0), "screen_time_hrs")
            assertInvalid(PlanAStressLevelInput(5.0, invalid), "sleep_hrs")
        }
    }

    @Test
    fun doesNotRoundOrClampOutputsToTheTargetRange() {
        val aboveTargetMaximum = PlanAStressLevelRegressor.predict(
            PlanAStressLevelInput(10.0, 4.0),
        )
        val fractionalPrediction = PlanAStressLevelRegressor.predict(
            PlanAStressLevelInput(7.25, 6.5),
        )

        assertTrue(aboveTargetMaximum > 10.0)
        assertTrue(abs(fractionalPrediction - fractionalPrediction.toLong()) > 0.0)
        assertEquals(11.19477055421811, aboveTargetMaximum, tolerance)
        assertEquals(8.606579166636767, fractionalPrediction, tolerance)
    }

    private fun assertInvalid(
        input: PlanAStressLevelInput,
        expectedFeatureName: String,
    ) {
        try {
            PlanAStressLevelRegressor.predict(input)
            throw AssertionError("Expected invalid input to be rejected.")
        } catch (exception: IllegalArgumentException) {
            assertTrue(
                "Expected error to identify $expectedFeatureName, got: ${exception.message}",
                exception.message.orEmpty().contains(expectedFeatureName),
            )
        }
    }
}
