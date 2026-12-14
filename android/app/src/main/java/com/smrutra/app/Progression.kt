package com.smrutra.app

internal data class Achievement(val title: String, val count: Int, val target: Int) {
    val earned get() = count >= target
}

internal class Progression(events: List<Event>) {
    private val xpAwards = xpKeys(events)
    val xp = xpAwards.size * 10
    val level = xp / 100 + 1
    val nextLevelAt = level * 100
    val achievements = listOf(
        Achievement("First unaided recall", xpAwards.size, 1),
        Achievement("Recall ten distinct senses", xpAwards.map { it.first }.toSet().size, 10),
        Achievement("Practice on seven days", events.map { it.day }.toSet().size, 7),
    )
}

internal data class TrainingPlan(
    val due: List<Item>, val fresh: List<Item>, val remaining: Int, val unscheduled: List<Item> = emptyList(),
) {
    val primary get() = (due + (unscheduled + fresh).take((remaining - due.size).coerceAtLeast(0))).take(12)
}

internal fun Library.training(now: Long, day: Long, deckId: String? = null) =
    TrainingPlan(due(now, deckId), newItems(deckId), (settings.dailyGoal - done(day)).coerceAtLeast(0), unscheduledItems(deckId))
