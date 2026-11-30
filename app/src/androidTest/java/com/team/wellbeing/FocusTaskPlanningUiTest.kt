package com.team.wellbeing

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.team.wellbeing.data.HabitCatalog
import com.team.wellbeing.data.WellbeingInsights
import com.team.wellbeing.ui.screens.HabitsScreen
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class FocusTaskPlanningUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun addingTodoOffersStartNowAndStartsTheChosenTask() {
        val addedTask = AtomicReference<Triple<String, Long?, Int>?>(null)
        composeRule.setContent {
            MaterialTheme {
                HabitsScreen(
                    insights = WellbeingInsights.empty(),
                    habits = HabitCatalog.all,
                    completedHabitIds = emptySet(),
                    focusTasks = emptyList(),
                    onHabitCheckedChange = { _, _ -> },
                    onDeleteHabit = {},
                    onAddFocusTask = { title, scheduledAt, duration ->
                        addedTask.set(Triple(title, scheduledAt, duration))
                    },
                    onToggleFocusTask = { _, _ -> },
                    onDeleteFocusTask = {}
                )
            }
        }

        composeRule.onNodeWithText("Add to-do").performClick()
        composeRule.onNodeWithText("Add a to-do").assertIsDisplayed()
        composeRule.onNodeWithTag("focus-task-input").performTextInput("Finish project report")
        composeRule.onNodeWithText("Start now").performClick()

        composeRule.runOnIdle {
            assertEquals(Triple("Finish project report", -1L, 25), addedTask.get())
        }
    }
    @Test
    fun addingTodoForLaterSavesWithoutStartingATimer() {
        val addedTask = AtomicReference<Triple<String, Long?, Int>?>(null)
        composeRule.setContent {
            MaterialTheme {
                HabitsScreen(
                    insights = WellbeingInsights.empty(), habits = HabitCatalog.all,
                    completedHabitIds = emptySet(), focusTasks = emptyList(),
                    onHabitCheckedChange = { _, _ -> }, onDeleteHabit = {},
                    onAddFocusTask = { title, scheduledAt, duration -> addedTask.set(Triple(title, scheduledAt, duration)) },
                    onToggleFocusTask = { _, _ -> }, onDeleteFocusTask = {}
                )
            }
        }
        composeRule.onNodeWithText("Add to-do").performClick()
        composeRule.onNodeWithTag("focus-task-input").performTextInput("Read chapter")
        composeRule.onNodeWithText("Later").performClick()
        composeRule.runOnIdle { assertEquals(Triple("Read chapter", null, 25), addedTask.get()) }
    }

}
