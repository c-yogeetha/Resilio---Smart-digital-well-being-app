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
    fun everyHabitHasUserFacingGuidance() {
        assertFalse(HabitCatalog.all.isEmpty())
        HabitCatalog.all.forEach { habit ->
            assertTrue(habit.title.isNotBlank())
            assertTrue(habit.description.isNotBlank())
            assertTrue(habit.suggestedDuration.isNotBlank())
        }
    }
}
