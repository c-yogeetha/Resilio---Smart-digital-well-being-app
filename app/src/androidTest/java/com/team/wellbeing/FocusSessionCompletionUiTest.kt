package com.team.wellbeing

import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.team.wellbeing.data.ResilioDatabase
import com.team.wellbeing.data.localDateKey
import com.team.wellbeing.ui.screens.DashboardScreen
import java.util.concurrent.atomic.AtomicLong
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FocusSessionCompletionUiTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun finishingFocusSessionAutomaticallyChecksHabit() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val todayKey = localDateKey()
        // Start from a known state so this test proves that this timer run persists completion.
        ResilioDatabase(context).use { database ->
            database.setHabitCompleted(todayKey, "focused_session", false)
        }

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

        // The timer now belongs to the unified To-do screen, not Home.
        composeRule.onNodeWithText("To-do").performClick()
        composeRule.onNodeWithTag("focus-duration-slider")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { setProgress ->
                setProgress(1f)
            }

        // Prevent Android 13+ notification permission UI from stealing focus during this test.
        instrumentation.uiAutomation.executeShellCommand(
            "pm grant ${composeRule.activity.packageName} android.permission.POST_NOTIFICATIONS"
        ).close()

        composeRule.onNodeWithTag("focus-session-toggle")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick) { onClick ->
                onClick()
            }
        // Starting a focus session returns to Home; its compact active-session card
        // is shown there instead of leaving the full timer on the To-do screen.
        composeRule.onNodeWithText("FOCUS SESSION IN PROGRESS").assertExists()

        // Advance the injected monotonic clock past the one-minute deadline.
        fakeElapsedRealtime.addAndGet(60_000L)
        composeRule.waitUntil(5_000L) {
            ResilioDatabase(context).use { database ->
                "focused_session" in database.getCompletedHabitIds(todayKey)
            }
        }

        // Verify the persisted result directly; the former standalone Habits tab no longer exists.
        ResilioDatabase(context).use { database ->
            assertTrue(
                "Focus-session completion must be saved locally",
                "focused_session" in database.getCompletedHabitIds(todayKey)
            )
        }
    }
}
