package com.smrutra.app

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

// Readiness belongs to the lesson, independent of alternate portrait layouts.
@Composable
internal fun ReportSpeech(app: AppController, q: SpokenQuestion) {
    if (!app.isJourneyDemo || q.item.language != "en") return
    val voice = app.voice
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(q, focused, voice.output, voice.indexed) {
        if (focused) withFrameNanos { }
        voice.visible(q, focused)
    }
}

@Composable
internal fun RachelSpeech(app: AppController, q: SpokenQuestion, reduced: Boolean, art: @Composable () -> Unit) {
    val voice = app.voice
    if (!app.isJourneyDemo || !app.speechEnabled || app.speechVolume <= 0f || !voice.legal(q)) {
        art()
        return
    }
    val active = voice.playing || voice.locked || voice.waiting
    val label = if (active) "Stop speech" else q.phase.label
    val pulse = if (!active || reduced || !android.animation.ValueAnimator.areAnimatorsEnabled()) null
        else remember(q.key) { Animatable(.45f) }
    // Show speech onset without scheduling full-rate draws throughout the sentence.
    if (pulse != null) LaunchedEffect(pulse) { pulse.animateTo(1f, tween(140)) }
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .semantics(mergeDescendants = true) { contentDescription = label }
        .clickable(role = Role.Button, onClickLabel = label) {
            if (!app.busy) voice.tap(q, SystemClock.elapsedRealtime())
        }.drawWithContent {
            drawContent()
            if (active) {
                val center = Offset(size.width - 15.dp.toPx(), 15.dp.toPx())
                drawCircle(Color(0xff163a49), 14.dp.toPx(), center)
                for (i in -1..1) {
                    val x = center.x + i * 5.dp.toPx()
                    val h = (if (i == 0) 8.dp else 4.dp).toPx() * (pulse?.value ?: 1f)
                    drawLine(Color(0xffa4ffe5), Offset(x, center.y-h), Offset(x, center.y+h),
                        2.5.dp.toPx(), StrokeCap.Round)
                }
            }
        }) { art() }
}

internal fun AuxiliarySession.safePhase(): SpokenPhase {
    val type = exercise.getString("type")
    if (type == "recall") return if (correct == null) SpokenPhase.Clue else SpokenPhase.Answer
    if (type != "cloze" || correct == null) return SpokenPhase.Silent
    val target = exercise.getJSONArray("answers").getString(0)
    val sentence = exercise.getString("before") + target + exercise.getString("after")
    return if (target == item.form && sentence == demoExamples[item.senseId]) SpokenPhase.Answer else SpokenPhase.Silent
}
