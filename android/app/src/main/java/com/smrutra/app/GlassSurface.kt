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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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
// Only low-frequency light is sampled. All edges, glyphs and portraits stay at device resolution.
// A single 72 KiB texture replaces three exponentials and a sine per shaded pixel.
private val illumination by lazy {
    val pixels = IntArray(96 * 192)
    for (col in 0 until 96) {
        val x = (col + .5) / 96
        val ridge = .68 + .092 * kotlin.math.sin(x * 3.6 + .42)
        val intensity = .18 + .72 * kotlin.math.abs(2 * x - 1)
        for (row in 0 until 192) {
            val y = (row + .5) / 192
            val dy = (y - .29) * 1.83
            val halo = kotlin.math.exp(-5.4 * ((x - .5) * (x - .5) + dy * dy))
            val arc = intensity * kotlin.math.exp(-135 * (y - ridge) * (y - ridge))
            val offset = y - .95 + x * .09
            val mist = kotlin.math.exp(-90 * offset * offset)
            pixels[row * 96 + col] = android.graphics.Color.rgb(
                (.037 + .13 * halo + (.05 + .25 * x) * arc + .04 * mist).toFloat(),
                (.074 + .22 * halo + (.46 - .32 * x) * arc + .19 * mist).toFloat(),
                (.119 + .27 * halo + (.48 + .18 * x) * arc + .30 * mist).toFloat())
        }
    }
    android.graphics.Bitmap.createBitmap(pixels, 96, 192, android.graphics.Bitmap.Config.ARGB_8888)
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
        return half4(rgb,1.0);
    }
"""

internal fun Modifier.finishLight(kind: Int, viewport: Offset, phase: () -> Float,
                                  pressure: () -> Float = { 0f }): Modifier = composed {
    if (Build.VERSION.SDK_INT < 33 || androidx.compose.ui.res.booleanResource(R.bool.audit_solid_chrome)) {
        background(when (kind) { 3 -> Color.Transparent; 0 -> Color(0xFF102333); 1 -> Color(0xFF23394E); else -> Color(0xFF65D8FA) })
    } else if (kind == 0) {
        finishShader(kind, viewport, { Offset.Zero }, phase, pressure)
    } else {
        var origin by remember { mutableStateOf(Offset.Zero) }
        onGloballyPositioned {
            val pos = it.positionInWindow()
            // Lighting is low frequency. Leave geometry and hit testing at full precision.
            if (kind != 3 || (pos - origin).getDistanceSquared() >= 24f * 24f) origin = pos
        }
            .finishShader(kind, viewport, { origin }, phase, pressure)
    }
}

@RequiresApi(33)
@androidx.compose.runtime.Composable
private fun Modifier.finishShader(kind: Int, viewport: Offset, origin: () -> Offset,
                                  phase: () -> Float, pressure: () -> Float): Modifier {
    // One mutable shader per mounted lens. Do not rebuild its program during recomposition.
    val shader = remember(kind, viewport) {
        RuntimeShader(FinishLight).apply {
            val clamp = android.graphics.Shader.TileMode.CLAMP
            setInputShader("illumination", android.graphics.BitmapShader(illumination, clamp, clamp).apply {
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
        onDrawBehind {
            val start = origin()
            shader.setFloatUniform("origin", start.x, start.y)
            if (kind != 3) {
                shader.setFloatUniform("phase", phase())
                shader.setFloatUniform("pressure", pressure())
            }
            drawIntoCanvas { it.nativeCanvas.drawRect(0f,0f,size.width,size.height,paint) }
        }
    }
}
