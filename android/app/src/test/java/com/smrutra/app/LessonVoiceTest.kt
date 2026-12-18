package com.smrutra.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LessonVoiceTest {
    private val item = Item("i","learning-sense-0",1,"en","impulsive","meaning","[]","")
    private val events = mutableListOf<String>()
    private var active: ((Boolean) -> Unit)? = null
    private var timer: (() -> Unit)? = null
    private var enabled = true
    private val voice = LessonVoice().apply {
        clips = listOf("target","meaning","example").map {
            VoiceClip(File("test"),item.senseId,1,it,when(it) { "target" -> item.form; "example" -> demoExamples.getValue(item.senseId); else -> item.meaning },"",0,1)
        }
        output = object: VoiceOutput {
            override fun start(clip: VoiceClip, done: (Boolean)->Unit) {
                check(active == null)
                events += clip.role
                active = done
            }
            override fun stop() { active = null; timer = null }
            override fun cue(event: FeedbackEvent): Long { check(active == null); events += event.name; return 185 }
            override fun later(ms: Long, done: () -> Unit) { timer = done }
            override fun available() = enabled
        }
    }
    private var taps = 0L
    private fun replay(word: Item = item) {
        val q = SpokenQuestion("visit", word, SpokenPhase.Word)
        voice.visible(q, false)
        voice.tap(q, taps)
        taps += 500
    }
    private fun finish(ok: Boolean = true) { val cb = checkNotNull(active); active = null; cb(ok) }
    @Test fun continuousTapsCannotToggleOrRestartQueuedSpeech() {
        val q = SpokenQuestion("visit", item, SpokenPhase.Definition)
        voice.visible(q, true)
        for (t in 0L..1200L step 100) voice.tap(q, t)
        assertEquals(listOf("meaning"), events)
        val stale = checkNotNull(active)
        for (t in 1600L..2800L step 100) voice.tap(q, t)
        assertFalse(voice.playing)
        voice.tap(q, 3200)
        stale(true)
        assertEquals(listOf("meaning", "meaning"), events)
        finish()
        finish()
        assertEquals(listOf("meaning", "meaning", "example"), events)
        assertFalse(voice.playing)
    }

    @Test fun readinessLossBeforeStartAndProcessRecovery() {
        val q = SpokenQuestion("reopened", item, SpokenPhase.Word)
        val backend = voice.output!!
        var ready = true
        lateinit var accepted: () -> Unit
        lateinit var complete: (Boolean) -> Unit
        voice.output = object : VoiceOutput by backend {
            override fun ready() = ready
            override fun request(clip: VoiceClip, acceptedCallback: () -> Unit, done: (Boolean) -> Unit) {
                accepted = acceptedCallback
                complete = done
            }
        }
        voice.indexed = true
        voice.visible(q,true)
        val stale = accepted
        ready = false
        voice.visible(q,false)
        stale()
        complete(false)
        assertEquals("",voice.consumed)
        ready = true
        voice.visible(q,true)
        accepted()
        complete(true)
        assertEquals(q.key,voice.consumed)
        voice.interrupt()
        voice.visible(q,true)
        assertFalse(voice.playing)
        val restored = LessonVoice()
        restored.indexed = true
        restored.clips = voice.clips
        restored.output = backend
        restored.consumed = voice.consumed
        restored.visible(q,true)
        assertTrue(events.isEmpty())
        restored.visible(q.copy(visit="extra"),true)
        assertEquals(listOf("target"),events)
    }

    @Test fun mascotCannotDiscloseAnswerOrTriggerOldQuestion() {
        val q = SpokenQuestion("recall", item, SpokenPhase.Clue)
        voice.visible(q,true)
        assertTrue(events.isEmpty())
        voice.tap(q,0)
        finish()
        assertEquals(listOf("meaning"),events)
        val silent = q.copy(phase=SpokenPhase.Silent)
        voice.visible(silent,true)
        assertFalse(voice.legal(silent))
        voice.tap(q,1000)
        assertNull(active)
        voice.result(item,FeedbackEvent.Missed,visit="recall")
        val answer = q.copy(phase=SpokenPhase.Answer)
        voice.tap(answer,1500)
        voice.tap(answer,1510)
        assertFalse(voice.locked || voice.playing)
        voice.tap(answer,2000)
        finish()
        finish()
        assertEquals(listOf("meaning","target","Missed","target","example"),events)
        assertFalse(voice.locked)
    }

    @Test fun exactExamplesAndMissingClips() {
        val example = voice.clip(item,"example")!!
        assertFalse(example.copy(text="Another impulsive choice.").fits(item))
        assertFalse(example.fits(item.copy(revision=2)))
        voice.clips = listOf(example)
        voice.result(item,FeedbackEvent.Missed)
        assertFalse(voice.waiting || voice.locked)
        assertEquals(listOf("Missed"),events)
    }

    @Test fun readinessAndVisitIdentity() {
        val first = SpokenQuestion("one",item,SpokenPhase.Word)
        val out = voice.output
        voice.output = null
        voice.visible(first, true)
        voice.indexed = true
        voice.visible(first, true)
        voice.output = out
        voice.visible(first, false)
        assertTrue(events.isEmpty())
        voice.visible(first, true)
        finish()
        voice.visible(first, true)
        voice.interrupt()
        voice.visible(first, true)
        assertEquals(listOf("target"),events)
        voice.visible(first.copy(visit="two"), true)
        finish()
        assertEquals(listOf("target","target"),events)
    }
    @Test fun wrongWaitsForBothAndReplayNeverLocks() {
        voice.result(item,FeedbackEvent.Missed)
        assertTrue(voice.waiting && voice.locked)
        finish()
        assertTrue(!voice.waiting && voice.locked)
        timer!!()
        assertTrue(voice.locked)
        finish()
        assertFalse(voice.locked)
        replay()
        assertFalse(voice.locked)
        assertEquals(listOf("target","Missed","example","target"), events)
    }
    @Test fun correctAndAssistedAdvanceDuringExample() {
        for (event in listOf(FeedbackEvent.Correct,FeedbackEvent.Assisted)) {
            voice.result(item,event)
            finish()
            assertFalse(voice.locked || voice.waiting)
            timer!!()
            assertTrue(voice.playing)
            voice.stop()
            assertNull(active)
        }
    }
    @Test fun entryRevealEarlyGradeAndStaleCompletions() {
        replay()
        val old = active!!
        voice.stop()
        replay()
        old(true)
        assertEquals(listOf("target","target"),events)
        voice.result(item,FeedbackEvent.Correct,true)
        timer!!()
        finish()
        assertEquals("example",events.last())
        voice.stop()
        voice.reveal(SpokenQuestion("second", item, SpokenPhase.Definition))
        val stale = active!!
        voice.stop()
        stale(true)
        assertEquals("meaning",events.last())
        assertNull(active)
    }
    @Test fun staleCueTimerCannotRestartOnExitOrNewQuestion() {
        voice.result(item,FeedbackEvent.Missed)
        finish()
        val previous = timer!!
        voice.stop()
        replay()
        previous()
        assertEquals(listOf("target","Missed","target"),events)
        voice.stop()
        assertFalse(voice.waiting || voice.playing || voice.locked)
        replay(item.copy(language="hi"))
        assertNull(active)
    }
    @Test fun interruptionMuteMissingAndTimeoutUnlock() {
        voice.result(item,FeedbackEvent.Missed)
        finish(false)
        assertFalse(voice.locked)
        voice.result(item,FeedbackEvent.Missed)
        val stale = active!!
        voice.stop(true)
        stale(true)
        assertFalse(voice.locked || voice.waiting)
        voice.result(item,FeedbackEvent.Missed)
        finish()
        timer!!()
        finish(false)
        assertFalse(voice.locked)
        enabled = false
        voice.result(item,FeedbackEvent.Missed)
        assertFalse(voice.locked || voice.waiting)
        enabled = true
        voice.clips = voice.clips.filter { it.role != "example" }
        voice.result(item,FeedbackEvent.Missed)
        finish()
        assertFalse(voice.locked)
        assertNull(timer)
    }
}
