package com.resilio.ml.plana

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

class PythonPipelineParityTest {
    private val tolerance = 1e-8

    @Test
    fun matchesPredictionsFromPythonArtifactForConstructedInputs() {
        val inputValue = System.getenv("RESILIO_PARITY_CASES")
        assumeTrue("Set RESILIO_PARITY_CASES to run cross-language parity.", inputValue != null)
        val inputPath = Path.of(requireNotNull(inputValue))
        val outputPath = inputPath.resolveSibling("kotlin_predictions.tsv")
        val lines = Files.readAllLines(inputPath)
        assertTrue("Parity input must include a header and at least one case.", lines.size > 1)

        val output = mutableListOf(
            "case_id\tscreen_time_hrs\tsleep_hrs\tpython_prediction\tkotlin_prediction\tabsolute_difference",
        )
        val differences = mutableListOf<Double>()

        for ((index, line) in lines.drop(1).withIndex()) {
            val fields = line.split('\t')
            require(fields.size == 4) { "Invalid parity row: $line" }
            val (caseId, screenValue, sleepValue, pythonValue) = fields
            val screenTime = screenValue.toDouble()
            val sleep = sleepValue.toDouble()
            val pythonPrediction = pythonValue.toDouble()
            val input = if (index % 2 == 0) {
                PlanAStressLevelInput(
                    screenTimeHours = screenTime,
                    sleepHours = sleep,
                )
            } else {
                PlanAStressLevelInput(
                    sleepHours = sleep,
                    screenTimeHours = screenTime,
                )
            }
            val kotlinPrediction = PlanAStressLevelRegressor.predict(input)
            val difference = kotlin.math.abs(pythonPrediction - kotlinPrediction)
            differences += difference
            output += listOf(
                caseId,
                screenTime.toString(),
                sleep.toString(),
                pythonPrediction.toString(),
                kotlinPrediction.toString(),
                difference.toString(),
            ).joinToString("\t")
        }

        Files.write(outputPath, output)
        val maximumDifference = differences.maxOrNull() ?: Double.POSITIVE_INFINITY
        assertTrue(
            "Maximum Python/Kotlin difference $maximumDifference exceeds $tolerance.",
            maximumDifference <= tolerance,
        )
    }

    @Test
    fun rejectsTheSameInvalidNumericInputsAsPython() {
        val inputValue = System.getenv("RESILIO_PARITY_INVALID_CASES")
        assumeTrue(
            "Set RESILIO_PARITY_INVALID_CASES to run validation parity.",
            inputValue != null,
        )
        val inputPath = Path.of(requireNotNull(inputValue))
        val outputPath = inputPath.resolveSibling("kotlin_invalid_results.tsv")
        val lines = Files.readAllLines(inputPath)
        assertTrue("Invalid-input file must include cases.", lines.size > 1)
        val output = mutableListOf("case_id\tkotlin_rejected\texception_type\tmessage")

        for (line in lines.drop(1)) {
            val fields = line.split('\t')
            require(fields.size == 3) { "Invalid validation row: $line" }
            val (caseId, featureName, valueToken) = fields
            val invalidValue = parseValue(valueToken)
            val input = when (featureName) {
                "screen_time_hrs" -> PlanAStressLevelInput(
                    screenTimeHours = invalidValue,
                    sleepHours = 7.0,
                )
                "sleep_hrs" -> PlanAStressLevelInput(
                    screenTimeHours = 5.0,
                    sleepHours = invalidValue,
                )
                else -> error("Unknown feature in validation case: $featureName")
            }
            val result = try {
                PlanAStressLevelRegressor.predict(input)
                "false\t\t"
            } catch (exception: IllegalArgumentException) {
                "true\t${exception::class.simpleName}\t${exception.message.orEmpty().replace('\t', ' ')}"
            }
            output += "$caseId\t$result"
            assertTrue("$caseId must be rejected by Kotlin.", result.startsWith("true\t"))
        }

        Files.write(outputPath, output)
    }

    private fun parseValue(token: String): Double = when (token) {
        "nan" -> Double.NaN
        "positive_infinity" -> Double.POSITIVE_INFINITY
        "negative_infinity" -> Double.NEGATIVE_INFINITY
        else -> token.toDouble()
    }
}
