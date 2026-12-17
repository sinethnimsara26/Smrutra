package com.smrutra.app

import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.layer.drawLayer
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

// One display callback per path. Each visible node keeps its own seed and
// elapsed time so adding or removing a neighbour never shifts its animation.
internal class BubbleTicker : android.view.Choreographer.FrameCallback {
    private val frames = android.view.Choreographer.getInstance()
    private val entries = mutableListOf<BubbleBeat>()
    private var scale = 0f

    private fun reschedule() {
        frames.removeFrameCallback(this)
        if (scale > 0f && entries.isNotEmpty()) frames.postFrameCallback(this)
    }

    fun setSpeed(speed: Float) {
        if (scale == speed) return
        scale = speed
        entries.forEach {
            it.last = 0L
            if (speed <= 0f) it.phase.floatValue = -1f
        }
        reschedule()
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (scale <= 0f || entries.isEmpty()) return
        var wait = Long.MAX_VALUE
        for (index in entries.indices) {
            wait = minOf(wait, entries[index].advance(frameTimeNanos, scale))
        }
        frames.postFrameCallbackDelayed(this, wait)
    }

    @Composable
    fun bubbleClock(active: Boolean, seed: Int): State<Float> {
        if (!active) return remember { mutableFloatStateOf(-1f) }
        val beat = remember(seed) { BubbleBeat(seed) }
        DisposableEffect(this, beat) {
            entries.add(beat)
            reschedule()
            onDispose {
                entries.remove(beat)
                if (entries.isEmpty()) frames.removeFrameCallback(this@BubbleTicker)
            }
        }
        return beat.phase
    }
}

internal class BubbleBeat(private val seed: Int) {
    private val cycle = 1810 + Math.floorMod(seed, 5) * 133
    private var elapsed = 0.0
    var last = 0L
    val phase = mutableFloatStateOf(bubblePhase(0f, seed))

    fun advance(time: Long, scale: Float): Long {
        if (last != 0L) elapsed = (elapsed + (time - last) / (scale * 1_000_000.0)) % cycle
        last = time
        val p = bubblePhase(elapsed.toFloat(), seed)
        phase.floatValue = if (p >= .61f) -1f else p
        return if (p < .61f) 0L else (((1f - p) * cycle * scale).toLong() - 20L).coerceAtLeast(0)
    }
}

@Composable
internal fun rememberBubbleTicker(): BubbleTicker {
    val ticker = remember { BubbleTicker() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(ticker, lifecycle) {
        val duration = coroutineContext[androidx.compose.ui.MotionDurationScale]
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            try {
                snapshotFlow { duration?.scaleFactor ?: 1f }.collect { ticker.setSpeed(it) }
            } finally {
                ticker.setSpeed(0f)
            }
        }
    }
    return ticker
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
    val layer = obtainGraphicsLayer().apply {
        compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
    }
    val band = size.height * 1.42f
    val gleam = glintBrush(band)
    val lens = Brush.radialGradient(
        0f to Color.White.copy(.25f), .48f to Color.Transparent,
        .77f to Color.Black.copy(.09f), .91f to Color.White.copy(.32f),
        1f to Color.White.copy(.09f),
        center = Offset(size.width / 2, size.height / 2), radius = size.minDimension / 2)
    val reflection = Brush.linearGradient(listOf(Color.White.copy(.52f), Color.Transparent,
        Color.Transparent, Color.White.copy(.28f)), start = Offset.Zero, end = Offset(size.width, size.height))
    layer.record {
        drawOval(lens)
        drawOval(reflection)
        val inset = 4.dp.toPx()
        drawArc(Color.White.copy(.6f), 211f, 70f, false, Offset(inset, inset),
            Size(size.width - 2 * inset, size.height - 2 * inset),
            style = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round))
    }
    onDrawWithContent {
        drawLayer(layer)
        val p = phase.value
        val progress = (p - .08f) / .42f
        if (progress > 0f && progress < 1f) {
            val x = -band + progress * (size.width + 2 * band)
            translate(x, 0f) { drawRect(gleam, Offset(-x, 0f), size, alpha = .8f) }
        }
        drawContent()
    }
}

internal fun Modifier.activityLight(phase: State<Float>, color: Color, seed: Int) = graphicsLayer().drawWithContent {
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
    // Keep the second reflection tangent to the glass instead of crossing the icon.
    if (arc > 0f) {
        val inset = 10.dp.toPx()
        drawArc(light, 180f + p * 260f, 52f * arc, false, Offset(inset, inset),
            Size(size.width - 2 * inset, size.height - 2 * inset), alpha = .52f * arc,
            style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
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
