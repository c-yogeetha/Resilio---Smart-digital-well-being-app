package com.team.wellbeing

import com.team.wellbeing.data.HabitCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HabitTrackingTest {
    @Test
    fun habitIdsAreStableAndUnique() {
        val ids = HabitCatalog.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertTrue(ids.all { it.isNotBlank() })
    }

    @Test
    fun focusSessionHabitIsClearlyLinkedToHomeTimer() {
        val focusHabit = HabitCatalog.all.first { it.id == "focused_session" }
        assertTrue(focusHabit.title.contains("focus", ignoreCase = true))
        assertTrue(focusHabit.description.contains("timer", ignoreCase = true))
        assertTrue(focusHabit.description.contains("finishes", ignoreCase = true))
    }

    @Test
    fun everyHabitHasUserFacingGuidance() {
        assertFalse(HabitCatalog.all.isEmpty())
        HabitCatalog.all.forEach { habit ->
            assertTrue(habit.title.isNotBlank())
            assertTrue(habit.description.isNotBlank())
            assertTrue(habit.suggestedDuration.isNotBlank())
        }
    }
}
