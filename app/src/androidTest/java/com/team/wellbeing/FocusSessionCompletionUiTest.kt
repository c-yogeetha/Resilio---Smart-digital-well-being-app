package com.team.wellbeing

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.team.wellbeing.ui.screens.DashboardScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicLong

@RunWith(AndroidJUnit4::class)
class FocusSessionCompletionUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun finishingFocusSessionAutomaticallyChecksHabit() {
        val fakeElapsedRealtime = AtomicLong(10_000L)

        composeRule.setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFAA7BFF),
                    secondary = Color(0xFFD0B8FF),
                    background = Color(0xFF09080D),
                    surface = Color(0xFF17131F),
                    onBackground = Color(0xFFF7F3FF),
                    onSurface = Color(0xFFF7F3FF)
                )
            ) {
                DashboardScreen(focusNowElapsedMillis = fakeElapsedRealtime::get)
            }
        }
        composeRule.waitForIdle()

        // Select the shortest production duration, then start the real UI timer.
        composeRule.onNodeWithTag("focus-duration-slider")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
                setProgress(1f)
            }

        // Prevent Android 13+ notification permission UI from stealing focus
        // during this Compose UI test. The production flow is covered manually.
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .uiAutomation.executeShellCommand(
                "pm grant ${composeRule.activity.packageName} android.permission.POST_NOTIFICATIONS"
            ).close()

        composeRule.onNodeWithTag("focus-session-toggle")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick) { onClick ->
                onClick()
            }
        composeRule.onNodeWithTag("focus-session-toggle")
            .assertTextContains("Pause")

        // Advance the injected monotonic clock past the deadline. The real
        // LaunchedEffect polling loop detects expiry and writes to SQLite.
        fakeElapsedRealtime.addAndGet(60_000L)
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("Start again")
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithText("Habits").performClick()
        composeRule.waitUntil(5_000L) {
            composeRule.onAllNodesWithText("COMPLETED TODAY")
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("habit-focused_session-checkbox").assertIsOn()
    }
}
