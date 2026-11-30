package com.team.wellbeing

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.team.wellbeing.ai.WellbeingAdvisor
import com.team.wellbeing.baseline.BaselineObservation
import com.team.wellbeing.baseline.BaselinePolicy
import com.team.wellbeing.baseline.PersonalBaselineEngine
import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.PhoneUsePurpose
import com.team.wellbeing.data.UsageObservationStatus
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
                    aiAdvisor = aiAdvisor
                )
            }
        }

        composeRule.onNodeWithTag("resilio-ai-advisor-card").assertIsDisplayed()
        composeRule.onNodeWithText("RESILIO AI ADVISOR").assertIsDisplayed()
        composeRule.onNodeWithText("Your next step").assertIsDisplayed()
        composeRule.onNodeWithText("Try reducing non-essential late-night phone use by about 15 minutes.")
            .assertIsDisplayed()
        composeRule.onNodeWithText("Late-night use was 85 min", substring = true).assertIsDisplayed()
    }
}
