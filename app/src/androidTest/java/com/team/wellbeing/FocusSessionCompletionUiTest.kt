package com.team.wellbeing

import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusSessionCompletionUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun finishingOneMinuteFocusSessionAutomaticallyChecksHabit() {
        composeRule.waitForIdle()

        // Use the slider's minimum supported duration so this test exercises the
        // real countdown and database write without taking several minutes.
        composeRule.onNodeWithTag("focus-duration-slider")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
                setProgress(1f)
            }

        composeRule.onNodeWithText("Start 1 min")
            .performScrollTo()
            .performClick()

        // Advance Compose's test clock so the real LaunchedEffect countdown and
        // its coroutine delays run deterministically without sleeping the test thread.
        composeRule.mainClock.advanceTimeBy(65_000L)

        composeRule.onNodeWithText("Habits").performClick()
        composeRule.waitUntil(10_000L) {
            composeRule.onAllNodesWithText("COMPLETED TODAY")
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("habit-focused_session-checkbox").assertIsOn()
    }
}
