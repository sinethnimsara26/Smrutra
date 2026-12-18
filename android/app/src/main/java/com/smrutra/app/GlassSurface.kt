package com.smrutra.app

import android.graphics.Paint
import androidx.lifecycle.repeatOnLifecycle
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp

internal fun Modifier.appLight(kind: Int = 0, phase: () -> Float = { 1f }): Modifier = composed {
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    val viewport = with(androidx.compose.ui.platform.LocalDensity.current) {
        Offset(config.screenWidthDp.dp.toPx(), config.screenHeightDp.dp.toPx())
    }
    finishLight(kind, viewport, phase)
}

internal fun Modifier.glassSurface(): Modifier = clip(RoundedCornerShape(28.dp)).appLight(1)

internal fun Modifier.panelGlass(arrival: () -> Float): Modifier = appLight(1, arrival)
private class RimPair(val view: android.view.View) {
    var update: ((Offset) -> Unit)? = null
}

private class GlassScene(val image: android.graphics.Bitmap, val retained: Boolean) {
    val pairs = mutableSetOf<RimPair>()
    var drift by mutableStateOf(Offset.Zero)
        private set

    fun move(offset: Offset) {
        drift = offset
        var lastView: android.view.View? = null
        for (pair in pairs) {
            val update = pair.update ?: continue
            update(offset)
            if (pair.view !== lastView) {
                pair.view.invalidate()
                lastView = pair.view
            }
        }
    }
}
internal val LocalCoveredFrom = androidx.compose.runtime.compositionLocalOf { Float.POSITIVE_INFINITY }
private val LocalGlass = androidx.compose.runtime.staticCompositionLocalOf<GlassScene?> { null }

@androidx.compose.runtime.Composable
internal fun LivingGlass(reduced: Boolean, retained: Boolean, content: @androidx.compose.runtime.Composable () -> Unit) {
    val resources = androidx.compose.ui.platform.LocalContext.current.resources
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val supported = Build.VERSION.SDK_INT >= 33 && !androidx.compose.ui.res.booleanResource(R.bool.audit_solid_chrome)
    val power = androidx.compose.ui.platform.LocalContext.current.getSystemService(android.os.PowerManager::class.java)
    val animated = supported && !reduced && android.animation.ValueAnimator.areAnimatorsEnabled()
    val field = remember(resources, supported) {
        if (!supported) null else {
            val bytes = resources.openRawResource(R.raw.glass_field).use { it.readBytes() }
            val image = android.graphics.Bitmap.createBitmap(96, 192, android.graphics.Bitmap.Config.ARGB_8888)
            image.copyPixelsFromBuffer(java.nio.ByteBuffer.wrap(bytes))
            image
        }
    }
    val scene = remember(field, retained) { field?.let { GlassScene(it, retained) } }
    androidx.compose.runtime.LaunchedEffect(scene, animated, lifecycle) {
        if (scene == null) return@LaunchedEffect
        scene.move(Offset.Zero)
        if (animated) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            // The path already redraws for animated bubbles. Keep that work
            // on the Compose clock so it shares the same invalidation pass.
            if (!scene.retained) {
                var angle = 0.0
                while (true) {
                    if (power.isPowerSaveMode) {
                        kotlinx.coroutines.delay(2000)
                        continue
                    }
                    androidx.compose.runtime.withFrameNanos {
                        scene.move(Offset(kotlin.math.sin(angle).toFloat(), kotlin.math.sin(angle * 1.5).toFloat()))
                    }
                    kotlinx.coroutines.delay(50)
                    angle += Math.PI / 150.0
                }
            }
            val frames = android.view.Choreographer.getInstance()
            val tick = object : android.view.Choreographer.FrameCallback {
                var angle = 0.0
                override fun doFrame(frameTimeNanos: Long) {
                    if (power.isPowerSaveMode) {
                        frames.postFrameCallbackDelayed(this, 2000L)
                        return
                    }
                    scene.move(Offset(kotlin.math.sin(angle).toFloat(), kotlin.math.sin(angle * 1.5).toFloat()))
                    angle += Math.PI / 150.0
                    frames.postFrameCallbackDelayed(this, 50L)
                }
            }
            frames.postFrameCallback(tick)
            try {
                kotlinx.coroutines.awaitCancellation()
            } finally {
                frames.removeFrameCallback(tick)
            }
        }
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalGlass provides scene, content = content)
}
private const val FinishLight = """
    uniform float2 origin;
    uniform float2 bounds;
    uniform float2 viewport;
    uniform float radius;
    uniform float phase;
    uniform float kind;
    uniform float pressure;
    uniform shader illumination;
    float3 field(float2 q) {
        float2 uv = q/viewport;
        uv.y += 0.036 * (1.0-phase);
        return float3(illumination.eval(uv * float2(96.0,192.0)).rgb);
    }
    half4 main(float2 p) {
        float2 c = p - bounds*0.5;
        float2 q = abs(c) - bounds*0.5 + radius;
        float d = max(0.0, radius - length(max(q,0.0)) - min(max(q.x,q.y),0.0));
        float2 n = normalize((max(q,0.0)+0.001)*sign(c)+float2(0.0001));
        float rim = 1.0-smoothstep(0.0, radius*0.48, d);
        float2 src = origin+p-n*radius*(0.89+pressure*0.23)*rim*rim;
        float3 rgb = field(src)*0.56 + float3(0.034,0.056,0.075);
        float2 uv = p/bounds;
        float shine = dot(n, normalize(float2(-0.75+0.92*phase,-0.8)));
        float square = shine*shine;
        float spec = square*square*square;
        float edge = 1.0-smoothstep(0.0, radius*.048,d);
        float x = uv.x - mix(-0.38,1.38,phase) + uv.y*.16;
        float glimmer = phase < .999 ? exp(-x*x*68.0) : 0.0;
        // Transparent circular lens over the existing activity colour and depth.
        if (kind > 2.5) {
            float opacity = .035 + .37*rim + .22*edge;
            float3 glass = rgb + .13 + (.16 + .48*spec)*rim + .23*edge;
            return half4(min(glass, float3(1.0))*opacity, opacity);
        }
        if(kind > 1.5) {
            rgb = mix(float3(.24,.73,1.0),float3(.36,.93,.89),uv.x);
            rgb += (field(src)-.18)*.29 + pressure*.09;
            rgb += .08*(1.0-smoothstep(.0,.48,uv.y));
        }
        rgb += .055*(1.0-uv.y) + (.05+.16*spec)*rim*rim;
        rgb += edge*(.16+.58*spec+.3*glimmer) + glimmer*(.04+.14*rim);
        rgb += float3(.10,.15,.22)*rim*(1.0-rim)*max(0.0,-shine);
        float rimLight = 1.0 - smoothstep(0.0, radius*.23, d);
        if (kind < 1.5) {
            // The high-energy reflections stay inside the padded perimeter.
            float3 still = float3(illumination.eval((origin+p)/viewport*float2(96.0,192.0)).rgb);
            float3 reading = min(still*.36 + float3(.038,.066,.098), float3(.15,.21,.29));
            rgb = mix(reading, rgb, rimLight);
        }
        return half4(rgb,1.0);
    }
"""

internal fun Modifier.finishLight(kind: Int, viewport: Offset, phase: () -> Float,
                                  pressure: () -> Float = { 0f }): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33 || LocalGlass.current == null) {
        background(when (kind) { 3 -> Color.Transparent; 0 -> Color(0xFF102333); 1 -> Color(0xFF23394E); else -> Color(0xFF65D8FA) })
    } else if (kind == 0) {
        val image = requireNotNull(LocalGlass.current).image
        drawWithCache {
            val field = image.asImageBitmap()
            val bounds = IntSize(size.width.toInt(), size.height.toInt())
            onDrawBehind { drawImage(field, dstSize = bounds) }
        }
    } else {
        var origin by remember { mutableStateOf(Offset.Zero) }
        val coveredFrom = LocalCoveredFrom.current
        var covered by remember(coveredFrom) { mutableStateOf(false) }
        val rim = if (covered) this else ambientRim(kind, requireNotNull(LocalGlass.current))
        rim.onGloballyPositioned {
            if (coveredFrom.isFinite()) covered = it.localToScreen(Offset.Zero).x >= coveredFrom
            val pos = it.positionInWindow()
            // Lighting is low frequency. Leave geometry and hit testing at full precision.
            if (kind != 3 || (pos - origin).getDistanceSquared() >= 24f * 24f) origin = pos
        }
            .finishShader(kind, viewport, { origin }, phase, pressure)
    }
}

// The child display list retains the refractive shader and text. Only the two
// narrow perimeter strokes change during idle frames. No backdrop readback.
@androidx.compose.runtime.Composable
private fun Modifier.ambientRim(kind: Int, scene: GlassScene): Modifier {
    val pair = if (scene.retained && kind != 3) {
        val view = androidx.compose.ui.platform.LocalView.current
        val target = remember(scene, view) { RimPair(view) }
        androidx.compose.runtime.DisposableEffect(target) {
            scene.pairs.add(target)
            onDispose {
                scene.pairs.remove(target)
                target.update = null
            }
        }
        target
    } else null
    val base = if (pair == null) graphicsLayer() else this
    return base.drawWithCache {
        val corner = CornerRadius(if (kind == 3) size.minDimension / 2 else minOf(28.dp.toPx(), size.height / 2))
        val radius = corner.x
        val span = (size.width - radius * 2).coerceAtLeast(0f)
        val tip = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round)
        val shine = Color(0xB0CBF6FF)
        val inner = 1.dp.toPx()
        val strip = Brush.horizontalGradient(listOf(Color.Transparent, shine, Color.Transparent),
            startX = 0f, endX = 2f * span * .24f)
        if (span < 32.dp.toPx()) {
            pair?.update = null
            onDrawWithContent {
                drawContent()
                val drift = scene.drift
                drawArc(shine, 225f + 45f * drift.x, 55f, false, style = tip)
                drawArc(shine, 58f - 45f * drift.y, 32f, false, style = tip, alpha = .65f)
            }
        } else if (pair == null) {
            onDrawWithContent {
                drawContent()
                val drift = scene.drift
                val width = span * .48f
                translate(radius + span * .26f * (1f + drift.x), 0f) {
                    drawRect(strip, size = Size(width, inner * 1.7f))
                }
                translate(radius + span * .26f * (1f - drift.y), size.height - inner) {
                    drawRect(strip, size = Size(width, inner), alpha = .75f)
                }
            }
        } else {
            val width = span * .48f
            val top = obtainGraphicsLayer()
            val bottom = obtainGraphicsLayer()
            // Keep damage bounds local even on a full-width panel. The float
            // rectangle retains subpixel coverage inside the integer layer.
            val pixels = kotlin.math.ceil(width).toInt()
            top.record(size = IntSize(pixels, kotlin.math.ceil(inner * 1.7f).toInt())) {
                drawRect(strip, size = Size(width, inner * 1.7f))
            }
            bottom.record(size = IntSize(pixels, kotlin.math.ceil(inner).toInt())) {
                drawRect(strip, size = Size(width, inner), alpha = .75f)
            }
            bottom.translationY = size.height - inner
            val move: (Offset) -> Unit = { drift ->
                top.translationX = radius + span * .26f * (1f + drift.x)
                bottom.translationX = radius + span * .26f * (1f - drift.y)
            }
            pair.update = move
            androidx.compose.runtime.snapshots.Snapshot.withoutReadObservation { move(scene.drift) }
            onDrawWithContent {
                drawContent()
                drawLayer(top)
                drawLayer(bottom)
            }
        }
    }.graphicsLayer()
}
@RequiresApi(33)
@androidx.compose.runtime.Composable
private fun Modifier.finishShader(kind: Int, viewport: Offset, origin: () -> Offset,
                                  phase: () -> Float, pressure: () -> Float): Modifier {
    // One mutable shader per mounted lens. Do not rebuild its program during recomposition.
    val scene = requireNotNull(LocalGlass.current)
    val shader = remember(kind, viewport, scene) {
        RuntimeShader(FinishLight).apply {
            val clamp = android.graphics.Shader.TileMode.CLAMP
            setInputShader("illumination", android.graphics.BitmapShader(scene.image, clamp, clamp).apply {
                setFilterMode(android.graphics.BitmapShader.FILTER_MODE_LINEAR)
            })
            setFloatUniform("viewport", viewport.x, viewport.y)
            setFloatUniform("kind", kind.toFloat())
            if (kind == 3) {
                setFloatUniform("phase", 1f)
                setFloatUniform("pressure", 0f)
            }
        }
    }
    val paint = remember(shader) { Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader } }
    return drawWithCache {
        shader.setFloatUniform("bounds", size.width, size.height)
        shader.setFloatUniform("radius", if (kind == 3) size.minDimension / 2 else minOf(28.dp.toPx(), size.height*.5f))
        // A shader mutation invalidates Skia's native shader. Retain the exact
        // recorded glass, independent of animated children and perimeter strokes.
        val layer = obtainGraphicsLayer().apply {
            compositingStrategy = androidx.compose.ui.graphics.layer.CompositingStrategy.Offscreen
        }
        var previousOrigin = Offset.Unspecified
        var previousPhase = Float.NaN
        var previousPressure = Float.NaN
        onDrawBehind {
            val start = origin()
            val progress = if (kind == 3) 1f else phase()
            val depth = if (kind == 3) 0f else pressure()
            if (start != previousOrigin || progress != previousPhase || depth != previousPressure) {
                shader.setFloatUniform("origin", start.x, start.y)
                shader.setFloatUniform("phase", progress)
                shader.setFloatUniform("pressure", depth)
                layer.record {
                    drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
                }
                previousOrigin = start
                previousPhase = progress
                previousPressure = depth
            }
            drawLayer(layer)
        }
    }
}
