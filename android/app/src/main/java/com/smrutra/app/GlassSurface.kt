package com.smrutra.app

import android.graphics.Paint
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.dp

private const val ChromeScene = """
    half4 main(float2 p) {
        float wave = sin(p.x / 122.0 + p.y / 46.0);
        float ribbon = smoothstep(0.78, 1.0, wave);
        float glow = exp(-pow((p.x - 240.0) / 210.0, 2.0));
        return half4(0.055 + glow * 0.06 + ribbon * 0.06,
            0.095 + glow * 0.11 + ribbon * 0.105,
            0.16 + glow * 0.115 + ribbon * 0.15, 1.0);
    }
"""

// Bounded sampling of the app-owned chrome scene. Lens height and displacement are
// separate controls, following the Apache-licensed AndroidLiquidGlass Lens effect.
private const val ChromeLens = """
    uniform shader scene;
    uniform float2 size;
    uniform float2 origin;
    uniform float radius;
    uniform float height;
    uniform float amount;
    half4 main(float2 p) {
        float2 normalized = (p - size * 0.5) / (size * 0.5);
        float2 q = abs(p - size * 0.5) - (size * 0.5 - radius);
        float signedDistance = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - radius;
        float rim = 1.0 - smoothstep(0.0, height, -signedDistance);
        float2 samplePoint = origin + p - normalized * rim * amount;
        half4 blurred = (scene.eval(samplePoint) * 2.0
          + scene.eval(samplePoint + float2(2.0, 0.0))
          + scene.eval(samplePoint - float2(2.0, 0.0))
          + scene.eval(samplePoint + float2(0.0, 2.0))
          + scene.eval(samplePoint - float2(0.0, 2.0))) / 6.0;
        half glint = half(rim * (0.08 + 0.13 * (1.0 - p.y / size.y)));
        return half4(blurred.rgb * 0.88 + half3(0.05, 0.085, 0.10) + glint, 1.0);
    }
"""

internal fun Modifier.chromeBackdrop(): Modifier = sceneGlass(lens = false)
internal fun Modifier.glassSurface(): Modifier = sceneGlass(lens = true)

internal fun Modifier.panelGlass(arrival: () -> Float): Modifier =
    sceneGlass(lens = true, panel = true, arrival = arrival)

private fun Modifier.sceneGlass(lens: Boolean, panel: Boolean = false, arrival: () -> Float = { 1f }): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33 || androidx.compose.ui.res.booleanResource(R.bool.audit_solid_chrome)) {
        background(if (lens) Color(0xFF324B64) else Color(0xFF172B40),
            if (panel) RoundedCornerShape(22.dp) else if (lens) RoundedCornerShape(50) else RoundedCornerShape(0.dp))
    } else {
        var origin by remember { mutableStateOf(Offset.Zero) }
        onGloballyPositioned { coordinates -> origin = coordinates.positionInWindow() }
            .glassShader(lens, panel) { origin + Offset(0f, (1f - arrival()) * 36f) }
    }
}

@RequiresApi(33)
private fun Modifier.glassShader(lens: Boolean, panel: Boolean, origin: () -> Offset): Modifier = drawWithCache {
    val radius = if (panel) 22.dp.toPx() else size.height / 2
    val scene = RuntimeShader(ChromeScene)
    val shader = if (lens) RuntimeShader(ChromeLens).apply {
        setInputShader("scene", scene)
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("radius", radius)
        setFloatUniform("height", 9.dp.toPx())
        setFloatUniform("amount", 13.dp.toPx())
    } else scene
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
    onDrawBehind {
        val start = origin()
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            if (lens) {
                shader.setFloatUniform("origin", start.x, start.y)
                native.drawRoundRect(0f, 0f, size.width, size.height,
                    radius, radius, paint)
            } else {
                native.save()
                native.translate(-start.x, -start.y)
                native.drawRect(start.x, start.y, start.x + size.width, start.y + size.height, paint)
                native.restore()
            }
        }
    }
}
