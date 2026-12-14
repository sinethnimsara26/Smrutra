package com.smrutra.app

import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.*
import org.junit.Test

class FeedbackTest {
    @Test fun eventsAreDeduplicatedAndNeverReplayedToNewCollectors() = runBlocking {
        val dispatcher = FeedbackDispatcher()
        val observed = mutableListOf<FeedbackEvent>()
        dispatcher.send("inactive", FeedbackEvent.Hint)
        val listener = launch(start = CoroutineStart.UNDISPATCHED) {
            dispatcher.events.collect { observed.add(it) }
        }
        dispatcher.send("first", FeedbackEvent.Correct)
        dispatcher.send("first", FeedbackEvent.Correct)
        dispatcher.send("first", FeedbackEvent.Achievement)
        dispatcher.send("second", FeedbackEvent.Missed)
        yield()
        listener.cancelAndJoin()
        assertEquals(listOf(FeedbackEvent.Correct, FeedbackEvent.Achievement, FeedbackEvent.Missed), observed)
        val replacement = launch(start = CoroutineStart.UNDISPATCHED) {
            dispatcher.events.collect { observed.add(it) }
        }
        yield()
        replacement.cancelAndJoin()
        assertEquals(3, observed.size)
    }

    @Test fun expressionContractHasCoverageAndFallback() {
        assertEquals(104, Expressions.plannedIds.size)
        assertEquals(8, Expressions.pilot.size)
        assertEquals(Gesture.Rest, Expressions.resolve("missing").gesture)
        assertEquals("try_again", Expressions.forFeedback(FeedbackEvent.Missed).id)
        val asset = ExpressionAsset(guides.first().id, "face.neutral", 1, "full", .5f, .5f,
            "characters/guide.webp", "a".repeat(64), "Original pilot")
        assertTrue(Expressions.validateAssets(listOf(asset)))
        assertFalse(Expressions.validateAssets(listOf(asset, asset)))
        assertFalse(Expressions.validateAssets(listOf(asset.copy(path = "characters/../bad.webp"))))
    }
}
