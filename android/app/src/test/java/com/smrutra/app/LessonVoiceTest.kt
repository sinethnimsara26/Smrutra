package com.smrutra.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class LessonVoiceTest {
    private val item = Item("i","s",1,"en","word","meaning","[]","")
    private val events = mutableListOf<String>()
    private var active: ((Boolean) -> Unit)? = null
    private var timer: (() -> Unit)? = null
    private var enabled = true
    private val voice = LessonVoice().apply {
        clips = listOf("target","meaning","example").map {
            VoiceClip(File("test"),"s",1,it,if (it=="target") "word" else "meaning word".takeIf { _ -> it=="example" } ?: "meaning","",0,1)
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
    private fun finish(ok: Boolean = true) { val cb = checkNotNull(active); active = null; cb(ok) }
    @Test fun wrongWaitsForBothAndReplayNeverLocks() {
        voice.result(item,FeedbackEvent.Missed)
        assertTrue(voice.waiting && voice.locked)
        finish()
        assertTrue(!voice.waiting && voice.locked)
        timer!!()
        assertTrue(voice.locked)
        finish()
        assertFalse(voice.locked)
        voice.speak(item,"target")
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
        voice.speak(item,"target")
        val old = active!!
        voice.speak(item,"target")
        old(true)
        assertEquals(listOf("target","target"),events)
        voice.result(item,FeedbackEvent.Correct,true)
        timer!!()
        finish()
        assertEquals("example",events.last())
        voice.stop()
        voice.speak(item,"meaning","example")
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
        voice.speak(item, "target")
        previous()
        assertEquals(listOf("target","Missed","target"),events)
        voice.stop()
        assertFalse(voice.waiting || voice.playing || voice.locked)
        voice.speak(item.copy(language="hi"), "target")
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
