package com.team.wellbeing

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import com.team.wellbeing.data.DailyWellbeingRecord
import com.team.wellbeing.data.UsageObservationStatus
import com.team.wellbeing.ui.screens.WellbeingCalendarSection
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test

class WellbeingCalendarUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun selectedDayShowsSavedMetricsInsightAndBaseline() {
        val today = LocalDate.now()
        val record = DailyWellbeingRecord(
            dateKey = today.toString(),
            screenTimeMillis = 3L * 60L * 60L * 1000L,
            stressLevel = 6,
            sleepMinutes = 420,
            sleepQuality = 4,
            usageObservationStatus = UsageObservationStatus.COMPLETE
        )

        composeRule.setContent {
            MaterialTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    WellbeingCalendarSection(listOf(record))
                }
            }
        }

        composeRule.onNodeWithTag("wellbeing-calendar").assertIsDisplayed()
        composeRule.onNodeWithText("YOUR WELLBEING CALENDAR").assertIsDisplayed()
        composeRule.onNodeWithTag("calendar-screen-time-value").performScrollTo().assertTextEquals("3h 0m")
        composeRule.onNodeWithText("Verified completed-day total").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("calendar-sleep-value").performScrollTo().assertTextEquals("7h")
        composeRule.onNodeWithTag("calendar-stress-value").performScrollTo().assertTextEquals("6 / 10")
        composeRule.onNodeWithText("DAILY INSIGHT").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("PERSONAL BASELINE · PRIOR 30 DAYS").performScrollTo().assertIsDisplayed()
    }
}
