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
import kotlinx.coroutines.*

internal interface VoiceOutput {
    fun start(clip: VoiceClip, done: (Boolean) -> Unit)
    fun request(clip: VoiceClip, accepted: () -> Unit, done: (Boolean) -> Unit) {
        accepted()
        start(clip, done)
    }
    fun stop()
    fun cue(event: FeedbackEvent): Long
    fun later(ms: Long, done: () -> Unit)
    fun ready(): Boolean = true
    fun available(): Boolean
}

internal enum class SpokenPhase(val label: String, vararg val roles: String) {
    Word("Replay word", "target"),
    Definition("Replay meaning and example", "meaning", "example"),
    Rated("Replay meaning and example", "meaning", "example"),
    Clue("Replay clue", "meaning"),
    Answer("Replay answer and example", "target", "example"),
    Silent("")
}

internal data class SpokenQuestion(val visit: String, val item: Item, val phase: SpokenPhase) {
    val key get() = "$visit/${item.senseId}/${item.revision}/$phase"
}

// A phase is consumed on accepted playback or a terminal decision, never on composition.
internal class LessonVoice(private val trace: (String) -> Unit = {}) {
    var output by mutableStateOf<VoiceOutput?>(null)
    var clips by mutableStateOf<List<VoiceClip>>(emptyList())
    var indexed by mutableStateOf(false)
    var waiting by mutableStateOf(false)
        private set
    var locked by mutableStateOf(false)
        private set
    var playing by mutableStateOf(false)
        private set
    var consumed = ""
    var persist: (String) -> Unit = {}
    private var generation = 0L
    private var pending: FeedbackEvent? = null
    private var preparing: String? = null
    private var lastTap = Long.MIN_VALUE
    var current: SpokenQuestion? = null
        private set

    fun clip(item: Item, role: String) = clips.firstOrNull { it.role == role && it.fits(item) }

    private fun resolve(q: SpokenQuestion): List<VoiceClip> = buildList {
        if (q.item.language != "en") return@buildList
        for (role in q.phase.roles) {
            val c = clip(q.item, role)
            if (c == null) trace("missing ${q.item.senseId} $role")
            else add(c)
        }
    }

    fun legal(q: SpokenQuestion) = q.phase.roles.any { clip(q.item, it) != null }

    private fun consume(key: String, reason: String) {
        preparing = null
        consumed = key
        persist(key)
        trace("phase $key $reason")
    }

    fun visible(q: SpokenQuestion, focused: Boolean) {
        if (current != q && (preparing != null || current?.visit != q.visit && playing)) stop()
        current = q
        if (!focused && preparing == q.key) interrupt()
        if (q.phase != SpokenPhase.Word || q.item.language != "en" || consumed == q.key) return
        if (!focused || output?.ready() != true || !indexed) {
            trace("pending ${q.key}")
            return
        }
        if (preparing == q.key) return
        stop()
        val audio = resolve(q)
        if (audio.isEmpty()) return consume(q.key, "unavailable")
        preparing = q.key
        play(audio, accepted = { consume(q.key, "started") }) { ok ->
            if (preparing == q.key) {
                if (output?.ready() == true) consume(q.key, "disabled-or-error")
                else {
                    preparing = null
                    trace("deferred ${q.key}")
                }
            }
            trace("terminal ${q.key} $ok")
        }
    }

    fun interrupt() {
        // Background before accepted start keeps the same word eligible on return.
        preparing = null
        stop()
    }

    fun stop(skip: Boolean = false) {
        preparing?.let { consume(it, "cancelled") }
        generation++
        if (playing) trace("cancel")
        output?.stop()
        val reward = pending
        pending = null
        waiting = false
        locked = false
        playing = false
        if (skip && reward != null) {
            trace("panel $reward skipped")
            output?.cue(reward)
        }
    }

    private fun play(list: List<VoiceClip>, accepted: () -> Unit = {}, done: (Boolean) -> Unit) {
        val device = output
        val clip = list.firstOrNull()
        if (clip == null || device == null || !device.available()) {
            if (clip != null) trace("disabled-or-unavailable ${clip.role}")
            done(clip == null)
            return
        }
        playing = true
        val step = ++generation
        device.request(clip, {
            if (generation == step) {
                trace("accepted ${clip.id} ${clip.role}")
                accepted()
            }
        }) { ok ->
            if (step == generation) {
                generation++
                playing = false
                trace("finished ${clip.id} ${clip.role} $ok")
                if (ok) play(list.drop(1), done = done) else done(false)
            }
        }
    }

    fun tap(q: SpokenQuestion, now: Long) {
        if (current != q) return
        // Extend the quiet period on every tap so a long burst cannot toggle repeatedly.
        val previous = lastTap
        lastTap = now
        if (previous != Long.MIN_VALUE && now - previous < 320) return
        if (playing || locked || waiting) {
            stop(skip = true)
            return
        }
        if (q.phase == SpokenPhase.Word && consumed != q.key) consume(q.key, "manual")
        stop()
        play(resolve(q)) {}
    }

    fun reveal(q: SpokenQuestion) {
        if (q.phase != SpokenPhase.Definition || consumed == q.key) return
        stop()
        current = q
        val audio = resolve(q)
        play(audio, accepted = { consume(q.key, "started") }) {
            if (consumed != q.key) consume(q.key, "unavailable")
        }
    }

    fun result(item: Item, event: FeedbackEvent, recognition: Boolean = false, visit: String = item.id,
        phase: SpokenPhase = if (recognition) SpokenPhase.Definition else SpokenPhase.Answer) {
        stop()
        val q = SpokenQuestion(visit, item, phase)
        current = q
        val device = output ?: return trace("no-output ${q.key}")
        val legal = resolve(q)
        val target = legal.firstOrNull { it.role == "target" }
        val rest = legal.filterNot { it.role == "target" }
        waiting = target != null && device.available()
        locked = waiting && event == FeedbackEvent.Missed && rest.isNotEmpty()
        pending = event
        fun show(ok: Boolean) {
            waiting = false
            pending = null
            trace("panel $event")
            val ms = device.cue(event)
            if (!ok || rest.isEmpty() || !device.available()) {
                locked = false
                trace("terminal ${q.key} no-followup")
                return
            }
            val step = ++generation
            playing = true
            device.later(ms) {
                if (generation == step) {
                    trace("cue complete")
                    playing = false
                    play(rest) {
                        locked = false
                        trace("unlocked")
                    }
                }
            }
        }
        if (waiting) play(listOfNotNull(target), done = ::show) else show(recognition)
    }
}

internal class PhoneVoice(context: Context, private val enabledVolume: () -> Float,
    private val effects: FeedbackPlayer, private val effect: (FeedbackEvent) -> Long,
    private val trace: (String) -> Unit, private val windowReady: () -> Boolean) : VoiceOutput {
    private val handler = Handler(Looper.getMainLooper())
    private val manager = context.getSystemService(AudioManager::class.java)
    private val policy = context.getSystemService(NotificationManager::class.java)
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private var request: AudioFocusRequest? = null
    private var player: MediaPlayer? = null
    override fun ready() = windowReady()
    override fun available() = ready() && manager.getStreamVolume(AudioManager.STREAM_MUSIC) > 0 &&
        !manager.isStreamMute(AudioManager.STREAM_MUSIC) &&
        shouldPlaySound(enabledVolume(), manager.ringerMode, policy.currentInterruptionFilter, true)
    override fun cue(event: FeedbackEvent): Long = effect(event)
    override fun later(ms: Long, done: () -> Unit) {
        if (ms == 0L) done() else handler.postDelayed(done, ms)
    }
    private var prepare: Job? = null
    override fun stop() {
        prepare?.cancel()
        prepare = null
        effects.silence()
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        request?.let { manager.abandonAudioFocusRequest(it) }
        request = null
    }
    override fun start(clip: VoiceClip, done: (Boolean) -> Unit) = request(clip, {}, done)
    override fun request(clip: VoiceClip, accepted: () -> Unit, done: (Boolean) -> Unit) {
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
                    if (change < 0 && player === active) { trace("focus-lost"); finish(false) }
                }, handler).build()
            request = focus
            if (manager.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) { trace("focus-denied"); return finish(false) }
            active.setAudioAttributes(attributes)
            active.setOnErrorListener { _, code, _ -> trace("decode-error $code"); finish(false); true }
            active.setOnCompletionListener { finish(true) }
            active.setOnPreparedListener {
                if (player === active) {
                    if (!available()) finish(false) else try {
                        val volume = enabledVolume()
                        active.setVolume(volume, volume)
                        active.start()
                        accepted()
                        trace("start ${clip.role} ${clip.ms}")
                    } catch (_: Exception) { finish(false) }
                }
            }
            prepare = CoroutineScope(Dispatchers.Main.immediate).launch {
                try {
                    // Opening a private clip can page in storage. Only transfer the FD on Main.
                    withContext(Dispatchers.IO) {
                        clip.file.inputStream().use { stream ->
                            withContext(Dispatchers.Main.immediate) {
                                if (player === active) {
                                    active.setDataSource(stream.fd)
                                    active.prepareAsync()
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) { throw e }
                catch (_: Exception) { trace("open-error"); finish(false) }
            }
            val deadline = SystemClock.elapsedRealtime() + clip.ms + 1700
            fun monitor() {
                if (active !== player) return
                if (!available()) { trace("policy-or-window"); finish(false) }
                else if (SystemClock.elapsedRealtime() >= deadline) { trace("timeout"); finish(false) }
                else handler.postDelayed({ monitor() }, 150)
            }
            monitor()
        } catch (_: Exception) { finish(false) }
    }
}
