package com.smrutra.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.zIndex
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


internal val Lime = Color(0xFF9CDA34)

// All reward surfaces sample the same frame. The second note begins at the lift apex.
internal const val SECOND_NOTE_MS = 115
internal const val REWARD_END_MS = 680

internal fun Float.progress(start: Int, end: Int) = ((this - start) / (end - start)).coerceIn(0f, 1f)
internal fun Float.arc(start: Int, end: Int): Float {
    val p = progress(start, end)
    return 4f * p * (1f - p)
}

internal fun rewardLift(ms: Float): Float {
    val up = ms.progress(0, SECOND_NOTE_MS)
    val down = ms.progress(SECOND_NOTE_MS, 332)
    return up * (2 - up) - down * down + .095f * ms.arc(332, 438)
}

@Composable
internal fun responsePhase(play: Boolean): State<Float> {
    val active = play && android.animation.ValueAnimator.areAnimatorsEnabled()
    val clock = remember(active) { Animatable(if (active) 0f else REWARD_END_MS.toFloat()) }
    LaunchedEffect(clock) {
        if (active) clock.animateTo(REWARD_END_MS.toFloat(), tween(REWARD_END_MS, easing = LinearEasing))
    }
    return clock.asState()
}

// A soft caustic, a narrow specular edge and a second weaker reflection across the glass.
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.glint(p: Float, strength: Float) {
    if (p <= 0f || p >= 1f) return
    val w = size.height * 1.42f
    val x = -w + p * (size.width + 2 * w)
    drawRect(glintBrush(w, x), alpha = strength)
}

internal fun glintBrush(w: Float, x: Float = 0f) = Brush.linearGradient(
        0f to Color.Transparent, .18f to Color.White.copy(.12f),
        .22f to Color.White.copy(.66f), .26f to Color.White.copy(.26f),
        .63f to Color.White.copy(.42f), .65f to Color.Transparent,
        .72f to Color.Transparent, .74f to Color.White.copy(.38f),
        .81f to Color.White.copy(.16f), 1f to Color.Transparent,
        start = Offset(x, 0f), end = Offset(x + w, w * .42f)
    )

@Composable
internal fun LessonAction(label: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean,
                          accent: Color = Lime, ready: Boolean = enabled, reward: State<Float>? = null) {
    val shape = RoundedCornerShape(28.dp)
    val available = androidx.compose.animation.core.animateFloatAsState(if (ready) 1f else 0f,
        animationSpec = tween(if (LocalLessonReduced.current) 0 else 185), label = "Answer ready")
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val face = lerp(accent, Color.White, .12f * (1f - available.value))
    val press by androidx.compose.animation.core.animateFloatAsState(if (down) 1f else 0f,
        tween(if (LocalLessonReduced.current) 0 else if (down) 65 else 180), label = "Lesson press")
    Box(modifier.graphicsLayer { scaleX = 1f - .035f * press; scaleY = scaleX }.clip(shape)
        .clickable(touch, null, enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }
        .questionGlass { press }) {
        Text(label, Modifier.fillMaxWidth().drawBehind {
                if (ready) {
                    drawRect(face.copy(alpha = .94f))
                    drawRect(Brush.verticalGradient(listOf(Color.White.copy(.30f), Color.Transparent,
                        Color.Transparent, Color.White.copy(.14f))))
                    drawRoundRect(Color.White.copy(.52f), cornerRadius = CornerRadius(28.dp.toPx()),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
                    pressedEdge(press)
                    if (reward != null) clipRect(bottom = 4.dp.toPx()) {
                        glint(reward.value.progress(SECOND_NOTE_MS, 505), .65f)
                    }
                }
            }.padding(12.dp).clearAndSetSemantics {},
            textAlign = TextAlign.Center, color = if (ready) Color(0xFF13252A) else Color(0xFFE0ECF8),
            fontFamily = MascotDisplayFont, fontSize = 19.sp, lineHeight = 28.sp, letterSpacing = 0.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
internal fun RecognitionTile(label: String, chosen: Boolean, right: Boolean, wrong: Boolean,
                             celebrate: Boolean, clock: State<Float>, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val ink = when {
        right -> Lime
        wrong -> Color(0xFFFFA6AE)
        chosen -> Color(0xFF79D6FF)
        else -> Color(0xFFF2F7FA)
    }
    val fill = when {
        wrong -> Color(0xFF572934)
        right -> Color(0xFF203237)
        chosen -> Color(0xFF193E52)
        else -> Color(0xFF15242B)
    }
    val rim = if (right || chosen || wrong) ink else Color(0xFF92ACBD)
    val ms by clock
    val tap = lessonClock(chosen, !chosen || !enabled || LocalLessonReduced.current, 260)
    val shape = RoundedCornerShape(28.dp)
    Box(modifier.zIndex(if (celebrate) 1f else 0f).graphicsLayer {
        val bounce = -.045f * tap.value.arc(0, 86) + .024f * tap.value.arc(86, 260)
        scaleX = 1f + bounce
        scaleY = scaleX
    }.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(bottom = 3.dp)
        .drawWithContent {
            drawContent()
            if (celebrate && ms < 550f) {
                val phase = ms.progress(0, 550)
                for (i in 0..7) {
                    val x = size.width * ((i * 37 + 5) % 100) / 100f +
                        (if (i % 2 == 0) 11.dp else (-11).dp).toPx() * phase
                    val y = (if (i % 2 == 0) 0f else size.height) - 15.dp.toPx() * rewardLift(ms) +
                        (60f * phase * phase - 42f * phase - (i % 3) * 8f).dp.toPx()
                    val r = (3 + i % 5).dp.toPx() * (1f - phase * phase)
                    rotate(phase * 190 + i * 26f, Offset(x,y)) {
                        drawRoundRect(if (i % 3 == 0) Color.White else Lime, Offset(x-r,y-r),
                            Size(2*r,2*r), CornerRadius(r*.35f), alpha = .88f * (1f - phase))
                    }
                }
            }
        }) {
        Text(label, Modifier.fillMaxWidth().graphicsLayer {
            if (celebrate) {
                val lift = rewardLift(ms)
                translationY = -27.dp.toPx() * lift
                scaleX = 1f + .024f * lift
                scaleY = 1f + .075f * lift - .055f * ms.arc(304, 372)
            }
        }.clip(shape).questionGlass { tap.value.arc(0, 260) }
            .background(fill.copy(alpha = if (chosen || wrong || right) .62f else .13f))
            .border(if (chosen || wrong || right) 2.dp else 1.dp, rim, shape)
            .drawWithContent {
            pressedEdge(tap.value.arc(0, 260))
            if (wrong || right) clipRect(bottom = 4.dp.toPx()) { glint(ms.progress(0, 343), .85f) }
            if (celebrate) {
                drawRect(Brush.verticalGradient(listOf(Color(0x184BDDB8), Color.Transparent, Color(0x113EB598))))
                drawRect(Color.White, size = Size(size.width, 3.dp.toPx()), alpha = .26f)

            }
            drawContent()
        }.padding(horizontal = 16.dp,
            vertical = if (androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.6f) 8.dp else 18.dp), color = ink, fontFamily = ReadingFont, fontSize = 19.sp, lineHeight = 26.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun AnswerLens(accent: Color?, clock: State<Float>, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(28.dp)
    val light = accent ?: Color(0xFF7EDBE4)
    Column(Modifier.fillMaxWidth().graphicsLayer {
        val lift = clock.value.arc(0, 370)
        scaleX = 1f + .012f * lift
        scaleY = 1f + .018f * lift
    }.shadow(12.dp, shape).clip(shape)
        .appLight(1) { clock.value.progress(0, 575) }
        .border(1.dp, light.copy(alpha = .48f), shape)
        .padding(horizontal = 23.dp, vertical = 21.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

// Stagger the two banks of sparks along the wave, leaving the headline unobstructed.
internal fun androidx.compose.ui.graphics.drawscope.DrawScope.ratingSparks(ms: Float, accent: Color) {
    if (ms >= REWARD_END_MS) return
    repeat(16) { i ->
        val t = ms.progress(45 + i % 4 * 28, 540 + i % 5 * 32)
        if (t <= 0f || t >= 1f) return@repeat
        val side = if (i % 2 == 0) -1f else 1f
        val x = center.x + side * size.width * (.09f + .04f * (i / 2) + .12f * t)
        val y = 14.dp.toPx() - (120 + i % 3 * 34).dp.toPx() * t * (1f - t)
        val r = (2 + i % 4).dp.toPx() * kotlin.math.sin(t * Math.PI).toFloat()
        val point = Offset(x, y)
        val color = if (i % 3 == 0) Color.White else accent
        rotate(side * 145f * t, point) {
            drawLine(color, point - Offset(0f, r), point + Offset(0f, r), r * .52f, StrokeCap.Round)
            if (i % 2 == 0) drawLine(color, point - Offset(r, 0f), point + Offset(r, 0f), r * .52f, StrokeCap.Round)
        }
    }
}
