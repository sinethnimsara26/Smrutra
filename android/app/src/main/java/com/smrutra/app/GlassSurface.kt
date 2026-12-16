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

// Rounded distance field bends an app-owned light field around the perimeter.
// Text is composed after the lens and stays sharp.
private const val AnswerGlass = """
    uniform float2 size;
    uniform float radius;
    uniform float phase;
    uniform float3 accent;
    half4 main(float2 p) {
        float2 c = p - size * 0.5;
        float2 q = abs(c) - size * 0.5 + radius;
        float d = max(0.0, radius - length(max(q, 0.0)) - min(max(q.x,q.y),0.0));
        float2 normal = normalize((max(q,0.0)+0.001)*sign(c) + float2(0.0001));
        float lens = 1.0 - smoothstep(0.0, radius*0.55, d);
        float2 uv = (p - normal * radius * lens * lens * 0.62) / size;
        float x = uv.x + 0.13 * (phase - 1.0);
        float curve = uv.y - 0.58 - 0.43*cos(x*4.8);
        float caustic = exp(-curve*curve*21.0);
        float3 base = mix(float3(0.102,0.188,0.232),float3(0.057,0.114,0.15),uv.y);
        base += float3(0.055,0.073,0.10)*caustic;
        base += accent*(0.12*smoothstep(0.42,1.15,uv.x + 0.34*uv.y) + 0.08*caustic*lens);
        float arc = uv.y + 0.56*uv.x - 0.32*uv.x*uv.x;
        float sheen = 1.0 - smoothstep(0.20,0.32,arc);
        float blue = length((uv-float2(1.03,0.05))*float2(1.4,1.0));
        float teal = length((uv-float2(0.02,1.1))*float2(1.0,1.1));
        base += float3(0.21,0.17,0.49)*exp(-blue*blue*5.0);
        base += float3(0.01,0.30,0.32)*exp(-teal*teal*5.0);
        base += float3(0.11,0.14,0.15)*sheen;
        float facing = dot(normal,float2(-0.54,-0.84));
        float spec = pow(abs(facing), 5.0);
        float bevel = 1.0 - smoothstep(0.0,radius*0.07,d);
        float bounce = 1.0 - smoothstep(0.0,radius*0.17,abs(d-radius*0.18));
        base += (0.10+0.65*spec)*bevel + (0.04+0.12*spec)*lens*lens;
        float rim = 1.0 - smoothstep(0.0, radius*0.038, d);
        base += (0.38+0.50*spec)*rim + accent*bounce*0.15*(1.0-facing);
        float opacity = 0.82 + 0.18*lens;
        return half4(min(base,float3(1.0))*opacity,opacity);
    }
"""

internal fun Modifier.answerGlass(light: Color, phase: () -> Float): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33 || androidx.compose.ui.res.booleanResource(R.bool.audit_solid_chrome)) {
        background(Color(0xFF223946))
    } else answerShader(light, phase)
}

@RequiresApi(33)
private fun Modifier.answerShader(light: Color, phase: () -> Float) = drawWithCache {
    val shader = RuntimeShader(AnswerGlass).apply {
        setFloatUniform("size", size.width, size.height)
        setFloatUniform("radius", minOf(28.dp.toPx(), size.height / 2f))
        setFloatUniform("accent", light.red, light.green, light.blue)
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
    onDrawBehind {
        shader.setFloatUniform("phase", phase())
        drawIntoCanvas { it.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint) }
    }
}

// Every lens samples the same window-space light field, including during a press.
private const val FinishLight = """
    uniform float2 origin;
    uniform float2 bounds;
    uniform float2 viewport;
    uniform float radius;
    uniform float phase;
    uniform float kind;
    uniform float pressure;
    float3 field(float2 q) {
        float2 uv = q/viewport;
        float y = uv.y + 0.036 * (1.0-phase);
        float x = uv.x;
        float2 halo = (uv-float2(0.50,0.29))*float2(1.0,1.83);
        float3 ink = float3(0.037,0.074,0.119);
        ink += float3(0.13,0.22,0.27)*exp(-dot(halo,halo)*5.4);
        float arc = y - 0.68 - 0.092*sin(x*3.6+0.42);
        float fall = exp(-arc*arc*135.0);
        ink += mix(float3(0.05,0.46,0.48),float3(0.30,0.14,0.66),x) *
            fall * (0.18+0.72*abs(2.0*x-1.0));
        float mist = y - 0.95 + x*.09;
        ink += float3(0.04,0.19,0.30)*exp(-mist*mist*90.0);
        return ink;
    }
    half4 main(float2 p) {
        if (kind < 0.5) return half4(field(origin+p),1.0);
        float2 c = p - bounds*0.5;
        float2 q = abs(c) - bounds*0.5 + radius;
        float d = max(0.0, radius - length(max(q,0.0)) - min(max(q.x,q.y),0.0));
        float2 n = normalize((max(q,0.0)+0.001)*sign(c)+float2(0.0001));
        float rim = 1.0-smoothstep(0.0, radius*0.48, d);
        float2 src = origin+p-n*radius*(0.89+pressure*0.23)*rim*rim;
        float3 rgb = field(src)*0.62 + float3(0.048,0.074,0.10);
        float2 uv = p/bounds;
        float shine = dot(n, normalize(float2(-0.75+0.92*phase,-0.8)));
        float spec = pow(abs(shine), 6.0);
        float edge = 1.0-smoothstep(0.0, radius*.048,d);
        float x = uv.x - mix(-0.38,1.38,phase) + uv.y*.16;
        float glimmer = exp(-x*x*68.0);
        if(kind > 1.5) {
            rgb = mix(float3(.24,.73,1.0),float3(.36,.93,.89),uv.x);
            rgb += (field(src)-.18)*.29 + pressure*.09;
            rgb += .08*(1.0-smoothstep(.0,.48,uv.y));
        }
        rgb += .055*(1.0-uv.y) + (.05+.16*spec)*rim*rim;
        rgb += edge*(.16+.58*spec+.3*glimmer) + glimmer*(.04+.14*rim);
        rgb += float3(.10,.15,.22)*rim*(1.0-rim)*max(0.0,-shine);
        return half4(rgb,1.0);
    }
"""

internal fun Modifier.finishLight(kind: Int, viewport: Offset, phase: () -> Float,
                                  pressure: () -> Float = { 0f }): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33 || androidx.compose.ui.res.booleanResource(R.bool.audit_solid_chrome)) {
        background(when (kind) { 0 -> Color(0xFF102333); 1 -> Color(0xFF23394E); else -> Color(0xFF65D8FA) })
    } else {
        var origin by remember { mutableStateOf(Offset.Zero) }
        onGloballyPositioned { origin = it.positionInWindow() }
            .finishShader(kind, viewport, { origin }, phase, pressure)
    }
}

@RequiresApi(33)
private fun Modifier.finishShader(kind: Int, viewport: Offset, origin: () -> Offset,
                                  phase: () -> Float, pressure: () -> Float) = drawWithCache {
    val shader = RuntimeShader(FinishLight).apply {
        setFloatUniform("bounds", size.width, size.height)
        setFloatUniform("viewport", viewport.x, viewport.y)
        setFloatUniform("radius", minOf(28.dp.toPx(), size.height*.5f))
        setFloatUniform("kind", kind.toFloat())
    }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
    onDrawBehind {
        val start = origin()
        shader.setFloatUniform("origin", start.x, start.y)
        shader.setFloatUniform("phase", phase())
        shader.setFloatUniform("pressure", pressure())
        drawIntoCanvas { it.nativeCanvas.drawRect(0f,0f,size.width,size.height,paint) }
    }
}
