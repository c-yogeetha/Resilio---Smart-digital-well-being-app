package com.team.wellbeing

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.team.wellbeing.ai.WellbeingAdvisor
import com.team.wellbeing.baseline.BaselineObservation
import com.team.wellbeing.baseline.BaselinePolicy
import com.team.wellbeing.baseline.PersonalBaselineEngine
import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.data.WellbeingAnalyzer
import com.team.wellbeing.data.WellbeingInsights
import com.team.wellbeing.ui.screens.InsightsScreen
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class AiAdvisorUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun insightsDisplaysTheRecommendationProducedFromSavedData() {
        val baseline = PersonalBaselineEngine.analyze(
            historicalObservations = emptyList(),
            currentObservation = BaselineObservation(LocalDate.parse("2026-11-30")),
            policy = BaselinePolicy()
        )
        val aiAdvisor = WellbeingAdvisor.evaluate(
            DailyWellbeingRecord(
                dateKey = "2026-11-30",
                screenTimeMillis = 22_320_000L,
                stressLevel = 7,
                sleepMinutes = 348,
                sleepQuality = 2,
                usageObservationStatus = UsageObservationStatus.COMPLETE,
                lateNightPhoneMinutes = 85,
                mainPhonePurpose = PhoneUsePurpose.LEISURE
            )
        )

        composeRule.setContent {
            MaterialTheme {
                InsightsScreen(
                    insights = WellbeingInsights.empty(),
                    baseline = baseline,
                    usageCoverage = null,
                    aiAdvisor = aiAdvisor,
                    allRecords = emptyList()
                )
            }
        }

        composeRule.onNodeWithTag("resilio-ai-advisor-card").assertIsDisplayed()
        composeRule.onNodeWithText("RESILIO AI ADVISOR").assertIsDisplayed()
        composeRule.onNodeWithText("Your next step").assertIsDisplayed()
        val expectedAction = requireNotNull(aiAdvisor.advice.recommendation).action
        composeRule.onNodeWithText(expectedAction).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Late-night use was 85 min", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
    }
    @Test
    fun recentLogsShowFiveEntriesAndSeeMoreOpensScrollableWindow() {
        val records = (0..7).map { daysAgo ->
            val date = LocalDate.parse("2026-11-30").minusDays(daysAgo.toLong())
            DailyWellbeingRecord(
                dateKey = date.toString(),
                screenTimeMillis = (2L + daysAgo) * 60L * 60L * 1000L,
                stressLevel = 4 + (daysAgo % 4),
                sleepMinutes = 420,
                sleepQuality = 4,
                usageObservationStatus = UsageObservationStatus.COMPLETE
            )
        }
        val insights = WellbeingAnalyzer.analyze(records)
        val baseline = PersonalBaselineEngine.analyze(
            historicalObservations = emptyList(),
            currentObservation = BaselineObservation(LocalDate.parse("2026-11-30")),
            policy = BaselinePolicy()
        )

        composeRule.setContent {
            MaterialTheme {
                InsightsScreen(
                    insights = insights,
                    baseline = baseline,
                    usageCoverage = null,
                    aiAdvisor = WellbeingAdvisor.evaluate(records.first()),
                    allRecords = records
                )
            }
        }

        composeRule.onAllNodesWithTag("daily-log-card").assertCountEquals(5)
        composeRule.onNodeWithText("See more (3 older logs)").performScrollTo().performClick()
        composeRule.onNodeWithText("All recent logs").assertIsDisplayed()
        composeRule.onAllNodesWithTag("daily-log-card").assertCountEquals(13)
        composeRule.onNodeWithText("23-11-2026").performScrollTo().assertIsDisplayed()
    }

}
