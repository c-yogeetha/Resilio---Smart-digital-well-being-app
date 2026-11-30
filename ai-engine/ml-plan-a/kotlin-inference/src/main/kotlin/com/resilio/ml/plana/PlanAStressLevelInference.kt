package com.resilio.ml.plana

data class PlanAStressLevelInput(
    val screenTimeHours: Double,
    val sleepHours: Double,
)

fun interface StressLevelInference {
    fun predict(input: PlanAStressLevelInput): Double
}

/**
 * Pure Kotlin reproduction of the selected synthetic-data Experiment B + Ridge pipeline.
 *
 * This model is for inference-parity research only, not production or clinical use.
 */
object PlanAStressLevelRegressor : StressLevelInference {
    const val SCREEN_TIME_MEAN = 5.501120833333334
    const val SCREEN_TIME_SCALE = 2.5954220887425303
    const val SLEEP_MEAN = 6.497199999999999
    const val SLEEP_SCALE = 1.454402538272446

    const val SCREEN_TIME_COEFFICIENT = 2.417206765116795
    const val SLEEP_COEFFICIENT = -0.01571967314156104
    const val INTERCEPT = 6.9778175000000005
    const val RIDGE_ALPHA = 1.0
    const val FIT_INTERCEPT = true

    const val MIN_SCREEN_TIME_HOURS = 1.0
    const val MAX_SCREEN_TIME_HOURS = 10.0
    const val MIN_SLEEP_HOURS = 4.0
    const val MAX_SLEEP_HOURS = 9.0

    override fun predict(input: PlanAStressLevelInput): Double {
        validate(input)

        val standardizedScreenTime =
            (input.screenTimeHours - SCREEN_TIME_MEAN) / SCREEN_TIME_SCALE
        val standardizedSleep =
            (input.sleepHours - SLEEP_MEAN) / SLEEP_SCALE

        return INTERCEPT +
            SCREEN_TIME_COEFFICIENT * standardizedScreenTime +
            SLEEP_COEFFICIENT * standardizedSleep
    }

    private fun validate(input: PlanAStressLevelInput) {
        require(input.screenTimeHours.isFinite()) {
            "screen_time_hrs must be a finite Double."
        }
        require(
            input.screenTimeHours in MIN_SCREEN_TIME_HOURS..MAX_SCREEN_TIME_HOURS,
        ) {
            "screen_time_hrs must be within inclusive range " +
                "[$MIN_SCREEN_TIME_HOURS, $MAX_SCREEN_TIME_HOURS]."
        }
        require(input.sleepHours.isFinite()) {
            "sleep_hrs must be a finite Double."
        }
        require(input.sleepHours in MIN_SLEEP_HOURS..MAX_SLEEP_HOURS) {
            "sleep_hrs must be within inclusive range " +
                "[$MIN_SLEEP_HOURS, $MAX_SLEEP_HOURS]."
        }
    }
}
