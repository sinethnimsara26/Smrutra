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

    @Test fun soundRespectsMuteLoadStateAndDevicePreferences() {
        val normal = android.media.AudioManager.RINGER_MODE_NORMAL
        val all = android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        assertTrue(shouldPlaySound(.5f, normal, all, true))
        assertFalse(shouldPlaySound(0f, normal, all, true))
        assertFalse(shouldPlaySound(.5f, normal, all, false))
        assertFalse(shouldPlaySound(.5f, android.media.AudioManager.RINGER_MODE_SILENT, all, true))
        assertTrue(shouldPlaySound(.5f, normal, android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY, true))
        assertFalse(shouldPlaySound(.5f, normal, android.app.NotificationManager.INTERRUPTION_FILTER_NONE, true))
        assertFalse(shouldPlaySound(.5f, normal, android.app.NotificationManager.INTERRUPTION_FILTER_ALARMS, true))
        assertFalse(shouldPlaySound(.5f, normal, null, true))
    }

    @Test fun priorityModeWithSilentExternalRingerUsesMediaPolicy() {
        val silent = android.media.AudioManager.RINGER_MODE_SILENT
        val priority = android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
        assertTrue(shouldPlaySound(.65f, silent, priority, true))
        assertFalse(shouldPlaySound(0f, silent, priority, true))
        assertFalse(shouldPlaySound(.65f, silent, priority, false))
    }

    @Test fun celebrationContinuesBeyondTheDockAndLoopsWithoutAJump() {
        val end = REWARD_END_MS.toFloat()
        val loop = CHEER_LOOP_MS.toFloat()
        assertEquals(listOf(0, 1, 2, 3, 4, 5),
            listOf(0f, 80f, 125f, 285f, 410f, end).map { victoryCel(it, 0f) })
        assertEquals(listOf(5, 4, 3, 4, 5, 5),
            listOf(0f, 810f, 1050f, 1300f, 1650f, loop).map { victoryCel(end, it) })
        assertEquals(cheerBreath(0f), cheerBreath(loop), .001f)
        assertEquals(1f, cheerBreath(600f), .001f)
    }

    @Test fun rewardLiftPeaksAtSecondPulseThenSettles() {
        assertEquals(0f, rewardLift(0f), .001f)
        assertEquals(1f, rewardLift(successTimings().take(2).sum().toFloat()), .001f)
        assertEquals(0f, rewardLift(332f), .001f)
        assertTrue(rewardLift(385f) in .05f..0.10f)
        assertEquals(0f, rewardLift(REWARD_END_MS.toFloat()), .001f)
    }

    @Test fun pulseFollowsBothNotes() {
        val timings = successTimings()
        assertEquals(115L, timings[0] + timings[1])
        assertTrue(timings[2] > timings[0])
        assertTrue(timings.sum() < 200)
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
