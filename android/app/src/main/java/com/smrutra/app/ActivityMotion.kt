package com.smrutra.app

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp


internal const val PANEL_IN_MS = 220
internal const val PANEL_OUT_MS = 142
internal const val LIGHT_PASS_MS = 710

// A fast expansion followed by a short deceleration. The anchor never moves.
internal fun panelGrowth(t: Float): Float {
    val remaining = 1f - t.coerceIn(0f, 1f)
    return 1f - remaining * remaining * remaining
}

internal fun bubblePhase(clock: Float, seed: Int): Float {
    val cycle = 1810 + Math.floorMod(seed, 5) * 133
    return ((clock + Math.floorMod(seed, 1500)) % cycle) / cycle
}

@Composable
internal fun bubbleClock(active: Boolean, seed: Int): State<Float> {
    if (!active) return remember { mutableFloatStateOf(-1f) }
    val cycle = 1810 + Math.floorMod(seed, 5) * 133
    val clock = rememberInfiniteTransition(label = "Activity light")
        .animateFloat(0f, cycle.toFloat(), infiniteRepeatable(tween(cycle, easing = LinearEasing)),
            label = "Activity light position")
    return remember(clock, seed) { derivedStateOf { bubblePhase(clock.value, seed) } }
}

private fun Float.envelope(start: Float, end: Float): Float {
    val p = ((this - start) / (end - start)).coerceIn(0f, 1f)
    return 4f * p * (1f - p)
}

internal fun Modifier.liveGlyph(phase: State<Float>) = graphicsLayer {
    val p = phase.value
    val lift = p.envelope(.11f, .39f)
    translationY = (-3.4f * lift + p.envelope(.39f, .51f)).dp.toPx()
    rotationZ = 10f * lift - 6f * p.envelope(.39f, .61f)
    scaleX = 1f + lift * .09f
    scaleY = scaleX
}

// Reflected light stays on the dome. The progress arc remains a separate layer.
internal fun Modifier.bubbleDome(phase: State<Float>) = drawWithCache {
    val lens = Brush.radialGradient(
        0f to Color.White.copy(.25f), .48f to Color.Transparent,
        .77f to Color.Black.copy(.09f), .91f to Color.White.copy(.32f),
        1f to Color.White.copy(.09f),
        center = Offset(size.width / 2, size.height / 2), radius = size.minDimension / 2)
    val reflection = Brush.linearGradient(listOf(Color.White.copy(.52f), Color.Transparent,
        Color.Transparent, Color.White.copy(.28f)), start = Offset.Zero, end = Offset(size.width, size.height))
    onDrawWithContent {
        val p = phase.value
        drawOval(lens)
        drawOval(reflection)
        val inset = 4.dp.toPx()
        drawArc(Color.White.copy(.6f), 211f, 70f, false, Offset(inset, inset),
            Size(size.width - 2 * inset, size.height - 2 * inset),
            style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
        if (p >= 0f) glint(((p - .08f) / .42f).coerceIn(0f, 1f), .8f)
        drawContent()
    }
}

internal fun Modifier.activityLight(phase: State<Float>, color: Color, seed: Int) = drawWithContent {
    val p = phase.value
    if (p < 0f) {
        drawContent()
        return@drawWithContent
    }
    val radius = size.minDimension / 2
    val pulse = p.envelope(.03f, .58f)
    drawCircle(color, radius * (1f + .095f * pulse), alpha = .09f * pulse)
    drawContent()
    val light = lerp(color, Color.White, .67f)
    val arc = p.envelope(.02f, .57f)
    if (arc > 0f) {
        val direction = if (seed % 2 == 0) 1f else -1f
        val start = direction * (p * 590f - 220f)
        val pad = 4.dp.toPx()
        drawArc(light, start, direction * 66f * arc, false, Offset(pad, pad),
            Size(size.width - 2 * pad, size.height - 2 * pad), alpha = .87f * arc,
            style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        rotate(start + direction * 66f * arc) {
            sparkle(Offset(size.width - pad, center.y), 5.dp.toPx() * arc, Color.White)
        }
    }
    // A broken, tapered ribbon runs around the glass rim in two short flashes.
    val flash = p.envelope(.10f, .34f) + p.envelope(.38f, .56f)
    if (flash > 0f) rotate((seed % 8) * 45f + 85f * p) {
        val r = radius * .76f
        val path = Path().apply {
            moveTo(center.x - r * .54f, center.y - r * .8f)
            lineTo(center.x - r * .04f, center.y - r * .92f)
            lineTo(center.x - r * .13f, center.y - r * .72f)
            lineTo(center.x + r * .66f, center.y - r * 1.13f)
            lineTo(center.x + r * .9f, center.y - r * .60f)
        }
        drawPath(path, color, alpha = .5f * flash, style = Stroke(6.dp.toPx(), join = StrokeJoin.Round))
        drawPath(path, light, alpha = flash, style = Stroke(2.4.dp.toPx(), join = StrokeJoin.Round))
    }
}

private fun DrawScope.sparkle(at: Offset, r: Float, color: Color) {
    val star = Path().apply {
        moveTo(at.x, at.y - r * 1.4f)
        quadraticTo(at.x, at.y, at.x + r, at.y)
        quadraticTo(at.x, at.y, at.x, at.y + r * 1.4f)
        quadraticTo(at.x, at.y, at.x - r, at.y)
        quadraticTo(at.x, at.y, at.x, at.y - r * 1.4f)
    }
    drawPath(star, color)
}
