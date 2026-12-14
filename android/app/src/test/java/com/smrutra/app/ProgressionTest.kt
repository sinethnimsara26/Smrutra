package com.smrutra.app

import org.junit.Assert.*
import org.junit.Test

class ProgressionTest {
    private fun review(item: String, day: Long, earned: Boolean = true) =
        Event(eventId = "$item-$day", itemId = item, utc = 0, day = day, earned = earned, payload = "")

    @Test fun levelsAndAchievementsDeriveFromHistory() {
        val empty = Progression(emptyList())
        assertEquals(1, empty.level)
        assertTrue(empty.achievements.none { it.earned })

        val history = (1..10).map { review("sense-$it", (it % 7).toLong()) }
        assertEquals(1, Progression(history.take(9)).level)
        val restored = Progression(history + history + review("assisted", 0, false))
        assertEquals(100, restored.xp)
        assertEquals(2, restored.level)
        assertEquals(200, restored.nextLevelAt)
        assertTrue(restored.achievements.all { it.earned })
        assertEquals(20, Progression(listOf(review("same", 1), review("same", 2))).xp)
    }

    @Test fun trainingPrioritizesDueAndFillsRemainingGoal() {
        fun item(id: String) = Item(id, id, 1, "en", id, id, "[]", "")
        val due = item("due")
        val fresh = item("fresh")
        val spare = item("spare")
        val library = Library(null, listOf(fresh, spare, due), mapOf("due" to Memory("due", 10L, "")),
            Settings(dailyGoal = 3), listOf(review("earlier", 2)))
        assertEquals(listOf(due, fresh), library.training(10, 2).primary)
        assertEquals(listOf(fresh, spare), library.training(9, 2).primary)
        assertEquals(listOf(due), library.copy(settings = Settings(dailyGoal = 1)).training(10, 2).primary)
        val retry = library.copy(activity = listOf(review("spare", 1, false)))
        assertEquals(listOf(fresh), retry.newItems())
        assertEquals(listOf(spare), retry.unscheduledItems())
        assertEquals(listOf(due, spare, fresh), retry.training(10, 2).primary)
    }
}
