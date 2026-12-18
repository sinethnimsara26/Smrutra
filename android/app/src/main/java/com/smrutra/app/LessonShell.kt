package com.smrutra.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val LocalDeparture = androidx.compose.runtime.compositionLocalOf<androidx.compose.animation.core.Animatable<Float, androidx.compose.animation.core.AnimationVector1D>?> { null }
internal val LocalQuestionLight = androidx.compose.runtime.compositionLocalOf<(() -> Float)?> { null }

@Composable
internal fun Modifier.questionGlass(background: Boolean = false, pressure: () -> Float = { 0f }): Modifier {
    val phase = LocalQuestionLight.current ?: return this
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val viewport = with(LocalDensity.current) {
        Offset(config.screenWidthDp.dp.toPx(), config.screenHeightDp.dp.toPx())
    }
    return finishLight(if (background) 0 else 1, viewport, phase, pressure)
}

internal val LocalLessonReduced = androidx.compose.runtime.compositionLocalOf { false }

@Composable
internal fun LessonShell(
    completed: Int,
    total: Int,
    reducedMotion: Boolean,
    closeEnabled: Boolean,
    closeLabel: String,
    onClose: () -> Unit,
    questionKey: String,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val largeText = LocalDensity.current.fontScale >= 1.6f
    val target = (completed.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    val animated by animateFloatAsState(target, tween(if (reducedMotion) 0 else 280), label = "Lesson progress")
    val pulse = lessonClock(completed, reducedMotion || completed == 0, 510)
    val light = lessonClock(completed, reducedMotion, 650)
    val enter = lessonClock(questionKey, reducedMotion, 360)
    val exit = androidx.compose.runtime.remember(questionKey) { androidx.compose.animation.core.Animatable(0f) }
    val body = Modifier.graphicsLayer {
        val remaining = 1f - enter.value.progress(0, 360)
        val offset = remaining * remaining * remaining
        translationX = size.width * (.21f * offset - .14f * exit.value)
        scaleX = 1f - .035f * (offset + exit.value)
        scaleY = scaleX
        alpha = 1f - .72f * offset - .65f * exit.value
        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalLessonReduced provides reducedMotion,
        LocalDeparture provides exit, LocalQuestionLight provides { light.value.progress(0, 650) }) {
    BoxWithConstraints(Modifier.fillMaxSize().questionGlass(background = true)) {
        val footerLimit = (maxHeight * .53f).coerceAtLeast(90.dp)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.padding(horizontal = 18.dp).fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconButton(onClick = onClose, enabled = closeEnabled, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_close), closeLabel, Modifier.size(31.dp))
                }
                val progressColor = if (completed > 0 && completed == total) Color(0xFFFFCF48) else Lime
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                androidx.compose.foundation.Canvas(Modifier.weight(1f).height(18.dp)
                    .semantics {
                        contentDescription = "$completed of $total completed"
                        progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(target, 0f..1f)
                    }) {
                    val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                    drawRoundRect(trackColor, cornerRadius = radius)
                    if (animated > 0f) drawRoundRect(progressColor,
                        size = androidx.compose.ui.geometry.Size(size.width * animated, size.height),
                        cornerRadius = radius)
                    if (animated > 0f) {
                        val w = size.width * animated
                        drawRoundRect(Color.White.copy(.36f), Offset(3.dp.toPx(), 3.dp.toPx()),
                            androidx.compose.ui.geometry.Size((w - 6.dp.toPx()).coerceAtLeast(0f), 4.dp.toPx()), radius)
                        val glow = pulse.value.arc(80, 500)
                        drawCircle(progressColor.copy(.25f * glow), 15.dp.toPx() * glow,
                            Offset((w - radius.x).coerceAtLeast(0f), center.y))
                    }
                }
            }
            if (footer == null) {
                Column(body.weight(1f).fillMaxWidth().verticalScroll(androidx.compose.runtime.key(questionKey) { rememberScrollState() })
                    .padding(horizontal = if (largeText) 12.dp else 18.dp,
                            vertical = if (largeText) 4.dp else 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val minContent = if (LocalDensity.current.fontScale <= 1.2f) maxHeight else 0.dp
                    Column(body.fillMaxWidth().verticalScroll(androidx.compose.runtime.key(questionKey) { rememberScrollState() })
                        .heightIn(min = minContent).padding(horizontal = if (largeText) 12.dp else 18.dp,
                            vertical = if (largeText) 4.dp else 12.dp),
                        verticalArrangement = Arrangement.spacedBy(if (largeText) 6.dp else 12.dp), content = content)
                }
                Column(Modifier.fillMaxWidth().heightIn(max = footerLimit)
                    .verticalScroll(rememberScrollState()).padding(18.dp, 6.dp, 18.dp, 12.dp)) { footer() }
            }
        }
    }
}

}

@Composable
internal fun LessonAnswerFeedback(
    correct: Boolean,
    reducedMotion: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val entering = androidx.compose.runtime.remember { androidx.compose.animation.core.MutableTransitionState(false) }
    entering.targetState = true
    val animated = !reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled()
    AnimatedVisibility(entering, enter = if (animated) fadeIn(tween(200)) + expandVertically(tween(260), expandFrom = Alignment.Bottom)
        else androidx.compose.animation.EnterTransition.None) {
        DeckSurface(if (correct) 1 else 2) {
            Text(if (correct) "Correct" else "Not quite",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleLarge,
                color = if (correct) IdentitySuccess else MaterialTheme.colorScheme.error)
            content()
        }
    }
}

/** Keeps the answer and the learner's next action together at the foot of the lesson. */
@Composable
internal fun LessonResponseDock(
    correct: Boolean,
    reducedMotion: Boolean,
    headline: String,
    detail: String?,
    enabled: Boolean,
    onContinue: () -> Unit,
    action: String = "Continue",
    rewardClock: androidx.compose.runtime.State<Float>? = null,
    ratingAccent: Color? = null,
    selfRating: String? = null,
) {
    val quiet = selfRating == "Again" || selfRating == "Hard"
    val tint = if (ratingAccent != null) androidx.compose.ui.graphics.lerp(Color(0xFF101B25), ratingAccent, .08f)
        else if (correct) Color(0xFF112D24) else Color(0xFF472331)
    val accent = ratingAccent ?: if (correct) Lime else Color(0xFFFFB8BE)
    val phase = rewardClock ?: responsePhase(correct && !reducedMotion)
    Column(Modifier.fillMaxWidth().padding(top = if (correct) 34.dp else 4.dp)
        .drawBehind {
            val edge = 18.dp.toPx()
            val width = size.width + 2 * edge
            val ms = phase.value
            val t = ms.progress(0, 460)
            val rise = (1f - t * 3f).coerceAtLeast(0f)
            val y = rise * rise * size.height
            val crest = (minOf(t * 4f, (1f - t) * 1.6f, 1f)).coerceAtLeast(0f)
            val h = crest * (if (quiet) 6.dp else 32.dp).toPx()
            val wave = androidx.compose.ui.graphics.Path().apply {
                moveTo(-edge - 6.dp.toPx(), y)
                lineTo(width * .13f - edge, y)
                quadraticBezierTo(width * .22f - edge, y - h, width * .34f - edge, y - h * .32f)
                quadraticBezierTo(width * .5f - edge, y - h * 1.65f, width * .66f - edge, y - h * .32f)
                quadraticBezierTo(width * .78f - edge, y - h, width * .87f - edge, y)
                lineTo(size.width + edge + 6.dp.toPx(), y)
                lineTo(size.width + edge + 6.dp.toPx(), size.height + 18.dp.toPx())
                lineTo(-edge - 6.dp.toPx(), size.height + 18.dp.toPx())
                close()
            }
            drawPath(wave, tint)
            if (correct) {
                val glow = ms.arc(0, 282)
                drawPath(wave, androidx.compose.ui.graphics.Brush.verticalGradient(
                    listOf((ratingAccent ?: Color(0xFF77E6A4)).copy(alpha = .045f + .075f * glow),
                        (ratingAccent ?: Color(0xFF297A66)).copy(alpha = .04f + .06f * glow), Color.Transparent),
                    startY = y - h, endY = y + 88.dp.toPx()))
                drawPath(wave, Color.White.copy(alpha = .24f + .38f * glow),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(1.5.dp.toPx()))
            }
            if (ratingAccent != null && !quiet) ratingSparks(ms, accent)
            if (crest > 0f) drawPath(wave, accent.copy(alpha = .45f * crest),
                style = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx()))
        }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.heightIn(min = 54.dp).graphicsLayer {
            translationY = size.height * (1f - phase.value.progress(0, 148)) -
                4.dp.toPx() * phase.value.arc(148, 271)
        }, verticalAlignment = Alignment.CenterVertically) {
            if (correct && !quiet) {
                androidx.compose.foundation.Canvas(Modifier.size(24.dp)) {
                    val pulse = phase.value.arc(68, 229)
                    drawCircle(accent.copy(alpha = .22f * pulse), radius = size.width * (.5f + pulse * .38f))
                    drawCircle(accent, radius = size.width * (.5f + .09f * pulse))
                    val w = size.width
                    val joint = Offset(w * .43f, w * .66f)
                    drawLine(tint, Offset(w * .24f, w * .47f), joint, w * .12f, androidx.compose.ui.graphics.StrokeCap.Round)
                    drawLine(tint, joint, Offset(w * .76f, w * .32f), w * .12f, androidx.compose.ui.graphics.StrokeCap.Round)
                }
                Spacer(Modifier.width(8.dp))
            }
            Text(headline, Modifier.arrive(phase, 50, 6f).semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleLarge, color = androidx.compose.ui.graphics.lerp(accent, Color.White, .35f), fontWeight = FontWeight.ExtraBold)
        }
        if (detail != null) Text(detail, color = Color(0xFFF4F8F6))
        val departure = LocalDeparture.current
        val scope = androidx.compose.runtime.rememberCoroutineScope()
        LessonAction(action, {
            if (reducedMotion || !android.animation.ValueAnimator.areAnimatorsEnabled() || departure == null) onContinue()
            else if (!departure.isRunning && departure.value == 0f) scope.launch {
                departure.animateTo(1f, tween(105, easing = androidx.compose.animation.core.FastOutLinearInEasing))
                onContinue()
                // A failed save can leave the same question visible.
                kotlinx.coroutines.delay(250)
                departure.animateTo(0f, tween(180))
            }
        }, Modifier.fillMaxWidth(), enabled, accent, reward = if (correct && !quiet) phase else null)
    }
}
@Composable
internal fun PromptBubble(above: Boolean, content: @Composable () -> Unit) {
    val fill = Color(0xFF253F4A)
    Box(Modifier.padding(start = if (above) 0.dp else 8.dp, top = if (above) 8.dp else 0.dp)
        .drawBehind {
            val r = 8.dp.toPx()
            val tail = androidx.compose.ui.graphics.Path().apply {
                if (above) {
                    moveTo(center.x - r, 1f)
                    lineTo(center.x, -r)
                    lineTo(center.x + r, 1f)
                } else {
                    moveTo(1f, center.y - r)
                    lineTo(-r, center.y)
                    lineTo(1f, center.y + r)
                }
                close()
            }
            drawPath(tail, fill)
        }.clip(RoundedCornerShape(28.dp)).questionGlass().padding(horizontal = 13.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center) { content() }
}
