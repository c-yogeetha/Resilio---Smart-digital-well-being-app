package com.team.wellbeing.experimental

import com.resilio.ml.plana.PlanAStressLevelInput
import com.resilio.ml.plana.PlanAStressLevelRegressor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PlanAExperimentalInferenceIntegrationTest {
    @Test
    fun packagedInferenceIsAvailableToAndroidUnitTests() {
        val prediction = PlanAStressLevelRegressor.predict(
            PlanAStressLevelInput(screenTimeHours = 5.0, sleepHours = 7.0),
        )

        assertEquals(6.505671825286081, prediction, 1e-8)
    }

    @Test
    fun inclusiveFeatureBoundariesRemainValid() {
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

        assertEquals(2.812757863330024, minimum, 1e-8)
        assertEquals(11.140728867931475, maximum, 1e-8)
    }

    @Test
    fun invalidAndNonFiniteInputsAreRejectedAtTheAndroidTestBoundary() {
        val invalidInputs = listOf(
            PlanAStressLevelInput(0.999, 7.0),
            PlanAStressLevelInput(10.001, 7.0),
            PlanAStressLevelInput(5.0, 3.999),
            PlanAStressLevelInput(5.0, 9.001),
            PlanAStressLevelInput(Double.NaN, 7.0),
            PlanAStressLevelInput(Double.POSITIVE_INFINITY, 7.0),
            PlanAStressLevelInput(Double.NEGATIVE_INFINITY, 7.0),
            PlanAStressLevelInput(5.0, Double.NaN),
            PlanAStressLevelInput(5.0, Double.POSITIVE_INFINITY),
            PlanAStressLevelInput(5.0, Double.NEGATIVE_INFINITY),
        )

        invalidInputs.forEach { input ->
            assertThrows(IllegalArgumentException::class.java) {
                PlanAStressLevelRegressor.predict(input)
            }
        }
    }
}
