package com.smrutra.app

import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow

internal enum class FeedbackEvent(val sound: Int) {
    Correct(R.raw.cue_correct), Assisted(R.raw.cue_assisted), Missed(R.raw.cue_missed),
    Hint(R.raw.cue_hint), Next(R.raw.cue_next), Complete(R.raw.cue_complete),
    Achievement(R.raw.cue_achievement), Preview(R.raw.cue_correct),
}

internal class FeedbackDispatcher {
    private val sent = mutableSetOf<Pair<String, FeedbackEvent>>()
    private val effects = MutableSharedFlow<FeedbackEvent>(extraBufferCapacity = 8)
    val events = effects.asSharedFlow()

    fun startSession() = sent.clear()

    fun send(id: String?, event: FeedbackEvent) {
        if (id == null || sent.add(id to event)) effects.tryEmit(event)
    }
}

internal class FeedbackPlayer(context: Context, soundEnabled: Boolean) : AutoCloseable {
    @Suppress("DEPRECATION")
    private val motor = if (Build.VERSION.SDK_INT >= 31)
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    else context.getSystemService(Vibrator::class.java)
    private val audio = context.getSystemService(AudioManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    private val pool = if (soundEnabled) SoundPool.Builder().setMaxStreams(1).setAudioAttributes(
        AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
    ).build() else null
    private val ready = mutableSetOf<Int>()
    private val samples: Map<Int, Int>
    private var stream = 0

    init {
        pool?.setOnLoadCompleteListener { _, sample, status -> if (status == 0) ready.add(sample) }
        samples = pool?.let { player ->
            FeedbackEvent.entries.map(FeedbackEvent::sound).distinct().associateWith { player.load(context, it, 1) }
        }.orEmpty()
    }

    fun silence() {
        if (stream != 0) pool?.stop(stream)
        stream = 0
    }

    fun play(event: FeedbackEvent, view: View, volume: Float, haptics: Boolean): Long {
        if (!view.hasWindowFocus()) return 0L
        if (haptics) {
            when (event) {
                FeedbackEvent.Correct, FeedbackEvent.Preview -> successPulse(view)
                FeedbackEvent.Hint, FeedbackEvent.Next -> Unit
                else -> view.performHapticFeedback(haptic(event))
            }
        }
        val player = pool ?: return 0L
        val sound = samples[event.sound] ?: return 0L
        if (shouldPlaySound(volume, audio?.ringerMode, notifications?.currentInterruptionFilter, sound in ready)) {
            if (stream != 0) player.stop(stream)
            stream = player.play(sound, volume, volume, 1, 0, 1f)
            if (stream != 0) return when (event) {
                FeedbackEvent.Correct, FeedbackEvent.Preview -> 1000L
                FeedbackEvent.Assisted, FeedbackEvent.Missed -> 185L
                FeedbackEvent.Next, FeedbackEvent.Hint -> 56L
                else -> 277L
            }
        }
        return 0L
    }

    // The reward is part of game playback. Android applies the media vibration policy.
    @Suppress("DEPRECATION")
    private fun successPulse(view: View) {
        val vibrator = motor
        if (vibrator == null || !vibrator.hasVibrator()) {
            view.performHapticFeedback(haptic(FeedbackEvent.Correct))
            return
        }
        val effect = VibrationEffect.createWaveform(successTimings(), intArrayOf(155, 0, 230), -1)
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator.vibrate(effect, VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_MEDIA).build())
        } else {
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).build())
        }
    }

    override fun close() {
        pool?.setOnLoadCompleteListener(null)
        pool?.release()
    }

    private fun haptic(event: FeedbackEvent) = when (event) {
        FeedbackEvent.Correct, FeedbackEvent.Assisted, FeedbackEvent.Complete,
        FeedbackEvent.Achievement -> if (Build.VERSION.SDK_INT >= 30)
            HapticFeedbackConstants.CONFIRM else HapticFeedbackConstants.VIRTUAL_KEY
        FeedbackEvent.Missed -> if (Build.VERSION.SDK_INT >= 30)
            HapticFeedbackConstants.REJECT else HapticFeedbackConstants.LONG_PRESS
        FeedbackEvent.Hint, FeedbackEvent.Next, FeedbackEvent.Preview -> HapticFeedbackConstants.CLOCK_TICK
    }
}

internal fun shouldPlaySound(volume: Float, ringer: Int?, interruption: Int?, loaded: Boolean): Boolean =
    volume > 0f && loaded && when (interruption) {
        // Priority DND can expose a silent external ringer while permitting media.
        // Let the OS apply its media policy to the game stream.
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> true
        NotificationManager.INTERRUPTION_FILTER_ALL -> ringer == AudioManager.RINGER_MODE_NORMAL
        else -> false
    }
// Match the 115 ms interval in generate-feedback-audio.ps1.
internal fun successTimings() = longArrayOf(32, SECOND_NOTE_MS - 32L, 48)
