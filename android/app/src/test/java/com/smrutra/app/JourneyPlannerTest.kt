package com.smrutra.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyPlannerTest {
    private fun candidate(id: Int, demand: JourneyDemand = JourneyDemand.New, at: Long = 0) =
        RecallCandidate(RecallOccurrence("item-$id", if (demand == JourneyDemand.New) null else "event-$id"), demand, at)

    @Test fun carrySubstitutesForFreshSlotsAtAllCompletionFractions() {
        val yesterday = (1..4).map { candidate(it) }
        val freshDue = (5..8).map { candidate(it, JourneyDemand.Due) }
        for (completed in listOf(0, 1, 4)) {
            val unfinished = yesterday.drop(completed)
            val carry = unfinished.mapIndexed { index, candidate -> CarrySlot(candidate.occurrence, 10, index) }
            assertEquals(unfinished + freshDue.take(completed), planRecall(
                unfinished + freshDue, carry.reversed(), now = 100, day = 11, workload = 4,
            ))
        }
    }

    @Test fun ineligibleOrReplacedOccurrencesDoNotClaimSlots() {
        val due = candidate(1, JourneyDemand.Due, at = 20)
        val future = candidate(2, JourneyDemand.Due, at = 80)
        val retry = candidate(3, JourneyDemand.Retry)
        val new = candidate(4)
        val previous = due.occurrence.copy(generation = "older-review")
        val carry = listOf(CarrySlot(previous, 8, 0), CarrySlot(future.occurrence, 9, 0))
        assertEquals(listOf(due, retry), planRecall(listOf(new, future, retry, due), carry, 20, 10, 5, 0))
        assertEquals(listOf(future), planRecall(listOf(new, future, retry, due), carry, 80, 10, 1))
    }

    @Test fun carriedUnseenCardsConsumeNewBudget() {
        val prior = candidate(1)
        val fresh = candidate(2)
        val due = candidate(3, JourneyDemand.Due)
        val carry = listOf(CarrySlot(prior.occurrence, 1, 0))
        assertEquals(listOf(prior, due), planRecall(listOf(prior, fresh, due), carry, 50, 2, 4, 1))
    }

    @Test fun courseMembershipUsesPrimaryLanguageAndRetainsDifferentModes() {
        val (english, hindi) = journeyCourses
        assertTrue(english.includes("en-GB"))
        assertTrue(hindi.includes("hi-Deva-IN"))
        assertFalse(english.includes("hi-IN"))
        assertFalse(hindi.includes("fr"))
        assertEquals(setOf(JourneyActivity.Recall), hindi.activities)
        assertEquals(4, english.activities.size)
    }
}
