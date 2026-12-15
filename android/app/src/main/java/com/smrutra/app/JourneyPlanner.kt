package com.smrutra.app

import java.util.Locale

internal enum class JourneyActivity { Recall, Recognition, MeaningRating, Context }

internal data class JourneyCourse(val id: String, val label: String, val activities: Set<JourneyActivity>) {
    fun includes(language: String): Boolean = Locale.forLanguageTag(language).language == id
}

internal val journeyCourses = listOf(
    JourneyCourse("en", "English", JourneyActivity.entries.toSet()),
    JourneyCourse("hi", "Hindi", setOf(JourneyActivity.Recall)),
)

internal enum class JourneyDemand { Due, Retry, New }

/** Generation is the last primary review ID, or null for an unseen item. */
internal data class RecallOccurrence(val itemId: String, val generation: String?)

internal data class RecallCandidate(
    val occurrence: RecallOccurrence,
    val demand: JourneyDemand,
    val availableAt: Long,
)

internal data class CarrySlot(val occurrence: RecallOccurrence, val originDay: Long, val ordinal: Int)

internal fun planRecall(
    candidates: List<RecallCandidate>,
    outstanding: List<CarrySlot>,
    now: Long,
    day: Long,
    workload: Int,
    newBudget: Int = workload,
): List<RecallCandidate> {
    require(workload in 1..30 && newBudget in 0..workload)
    val eligible = candidates.filter { it.availableAt <= now }.associateBy(RecallCandidate::occurrence)
    val carried = outstanding.asSequence().filter { it.originDay < day }
        .sortedWith(compareBy(CarrySlot::originDay, CarrySlot::ordinal))
        .mapNotNull { eligible[it.occurrence] }
    val fresh = eligible.values.sortedWith(compareBy<RecallCandidate> { it.demand.ordinal }
        .thenBy { it.availableAt }.thenBy { it.occurrence.itemId })
    val selected = mutableListOf<RecallCandidate>()
    val selectedItems = mutableSetOf<String>()
    var newRemaining = newBudget
    for (candidate in carried + fresh.asSequence()) {
        if (selected.size == workload) break
        if (candidate.demand == JourneyDemand.New && newRemaining == 0) continue
        if (!selectedItems.add(candidate.occurrence.itemId)) continue
        selected.add(candidate)
        if (candidate.demand == JourneyDemand.New) newRemaining--
    }
    return selected
}

internal fun Library.recallCandidates(course: JourneyCourse): List<RecallCandidate> {
    val lastReview = primaryReviewActivity.associateBy(Event::itemId)
    return items.filter { course.includes(it.language) }.map { item ->
        val last = lastReview[item.id]
        val memory = memories[item.id]
        val demand = when {
            memory != null -> JourneyDemand.Due
            last != null -> JourneyDemand.Retry
            else -> JourneyDemand.New
        }
        RecallCandidate(RecallOccurrence(item.id, last?.eventId), demand, memory?.due ?: last?.utc ?: Long.MIN_VALUE)
    }
}
