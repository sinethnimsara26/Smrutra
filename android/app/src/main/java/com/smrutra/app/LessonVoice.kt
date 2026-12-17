package com.smrutra.app

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.compose.runtime.*

internal interface VoiceOutput {
    fun start(clip: VoiceClip, done: (Boolean) -> Unit)
    fun stop()
    fun cue(event: FeedbackEvent): Long
    fun later(ms: Long, done: () -> Unit)
    fun available(): Boolean
}

// All transitions run on the UI thread. Each callback belongs to one step of one question.
internal class LessonVoice(private val trace: (String) -> Unit = {}) {
    var output: VoiceOutput? = null
    var clips by mutableStateOf<List<VoiceClip>>(emptyList())
    var waiting by mutableStateOf(false)
        private set
    var locked by mutableStateOf(false)
        private set
    var playing by mutableStateOf(false)
        private set
    private var generation = 0L
    private var pending: FeedbackEvent? = null
    fun clip(item: Item, role: String) = clips.firstOrNull { it.role == role && it.fits(item) }
    fun stop(skip: Boolean = false) {
        generation++
        if (playing) trace("cancel")
        output?.stop()
        val reward = pending
        pending = null
        waiting = false
        locked = false
        playing = false
        if (skip && reward != null) output?.cue(reward)
    }

    private fun play(list: List<VoiceClip>, done: (Boolean) -> Unit) {
        val device = output
        val clip = list.firstOrNull()
        if (clip == null || device == null || !device.available()) {
            done(clip == null)
            return
        }
        playing = true
        val step = ++generation
        device.start(clip) { ok ->
            if (step == generation) {
                generation++
                playing = false
                if (ok) play(list.drop(1), done) else done(false)
            }
        }
    }

    fun speak(item: Item, vararg roles: String) {
        if (waiting || locked) return
        stop()
        play(roles.mapNotNull { clip(item, it) }) {}
    }

    fun result(item: Item, event: FeedbackEvent, recognition: Boolean = false) {
        stop()
        val device = output ?: return
        val target = clip(item, "target")
        val example = clip(item, "example")
        val rest = listOfNotNull(if (recognition) clip(item,"meaning") else null, example)
        waiting = !recognition && target != null && device.available()
        locked = waiting && event == FeedbackEvent.Missed && example != null
        pending = event
        fun reveal(ok: Boolean) {
            waiting = false
            pending = null
            trace("panel $event")
            val ms = device.cue(event)
            if (!ok || rest.isEmpty() || !device.available()) {
                locked = false
                return
            }
            val step = ++generation
            playing = true
            device.later(ms) {
                if (generation == step) {
                    playing = false
                    play(rest) {
                        locked = false
                        trace("unlocked")
                    }
                }
            }
        }
        if (waiting) play(listOfNotNull(target), ::reveal) else reveal(recognition)
    }
}

internal class PhoneVoice(context: Context, private val enabledVolume: () -> Float,
    private val effects: FeedbackPlayer, private val effect: (FeedbackEvent) -> Long,
    private val trace: (String) -> Unit) : VoiceOutput {
    private val handler = Handler(Looper.getMainLooper())
    private val manager = context.getSystemService(AudioManager::class.java)
    private val policy = context.getSystemService(NotificationManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var request: AudioFocusRequest? = null
    private var player: MediaPlayer? = null
    override fun available() = manager.getStreamVolume(AudioManager.STREAM_MUSIC) > 0 &&
        !manager.isStreamMute(AudioManager.STREAM_MUSIC) &&
        shouldPlaySound(enabledVolume(), manager.ringerMode, policy.currentInterruptionFilter, true)
    override fun cue(event: FeedbackEvent): Long = effect(event)
    override fun later(ms: Long, done: () -> Unit) {
        if (ms == 0L) done() else handler.postDelayed(done, ms)
    }
    override fun stop() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        request?.let { manager.abandonAudioFocusRequest(it) }
        request = null
    }
    override fun start(clip: VoiceClip, done: (Boolean) -> Unit) {
        stop()
        effects.silence()
        val active = runCatching { MediaPlayer() }.getOrNull() ?: return done(false)
        player = active
        fun finish(ok: Boolean) {
            if (player !== active) return
            trace("end ${clip.role} $ok")
            stop()
            done(ok)
        }
        try {
            val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                .setAudioAttributes(attributes).setOnAudioFocusChangeListener({ change ->
                    if (change < 0) finish(false)
                }, handler).build()
            request = focus
            if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return finish(false)
            active.setAudioAttributes(attributes)
            active.setOnErrorListener { _, _, _ -> finish(false); true }
            active.setOnCompletionListener { finish(true) }
            active.setOnPreparedListener {
                if (player === active) {
                    if (!available()) finish(false) else try {
                        val volume = enabledVolume()
                        active.setVolume(volume, volume)
                        active.start()
                        trace("start ${clip.role} ${clip.ms}")
                    } catch (_: Exception) { finish(false) }
                }
            }
            require(clip.file.length() == clip.size.toLong())
            active.setDataSource(clip.file.absolutePath)
            active.prepareAsync()
            val deadline = SystemClock.elapsedRealtime() + clip.ms + 1700
            fun monitor() {
                if (active !== player) return
                if (!available() || SystemClock.elapsedRealtime() >= deadline) finish(false)
                else handler.postDelayed({ monitor() }, 150)
            }
            monitor()
        } catch (_: Exception) { finish(false) }
    }
}

@Composable
internal fun VoiceControls(app: AppController, item: Item, reveal: Boolean, meaning: Boolean = false) {
    val voice = app.voice
    if (!app.isJourneyDemo || item.language != "en" || voice.clips.isEmpty()) return
    if (reveal) voice.clip(item, "example")?.let { androidx.compose.material3.Text(it.text) }
    if (!app.speechEnabled || app.speechVolume == 0f) return
    androidx.compose.foundation.layout.Row {
        if (voice.playing || voice.locked || voice.waiting) {
            androidx.compose.material3.TextButton(onClick = { voice.stop(skip = true) }) {
                androidx.compose.material3.Text("Listening · Stop audio")
            }
        } else {
            for ((role, label) in listOf("target" to "Play word", "meaning" to "Meaning", "example" to "Example")) {
                if ((role == "target" || reveal && (role != "meaning" || meaning)) && voice.clip(item,role) != null)
                    androidx.compose.material3.TextButton(onClick = { voice.speak(item, role) }) {
                        androidx.compose.material3.Text(label)
                    }
            }
        }
    }
}
