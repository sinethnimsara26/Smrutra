package com.smrutra.app

import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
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
    val interactions = remember(q.key) { MutableInteractionSource() }
    val halo = remember { Brush.radialGradient(
        0f to Color(0x8052ffe3), .53f to Color(0x4855e8fc), 1f to Color(0x0055e8fc)
    ) }
    val glow = animateFloatAsState(if (active) 1f else 0f,
        animationSpec = if (reduced) snap() else tween(if (active) 140 else 180),
        label = "Rachel speech glow")
    Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
        .semantics(mergeDescendants = true) { contentDescription = label }
        .clickable(interactionSource = interactions, indication = null,
            role = Role.Button, onClickLabel = label) {
            if (!app.busy) voice.tap(q, SystemClock.elapsedRealtime())
        }.drawWithContent {
            val alpha = glow.value
            if (alpha > 0f) drawCircle(halo, radius = size.minDimension / 2, alpha = alpha)
            drawContent()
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
