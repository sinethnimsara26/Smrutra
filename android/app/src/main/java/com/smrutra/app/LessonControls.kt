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
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sin

internal val Lime = Color(0xFF9CDA34)

@Composable
internal fun responsePhase(play: Boolean) : State<Float> {
    val active = play && android.animation.ValueAnimator.areAnimatorsEnabled()
    val phase = remember(active) { Animatable(if (active) 0f else 1f) }
    LaunchedEffect(phase) {
        if (active) phase.animateTo(1f, tween(460, easing = LinearEasing))
    }
    return phase.asState()
}

@Composable
internal fun LessonAction(label: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean,
                          accent: Color = Lime, ready: Boolean = enabled) {
    val shape = RoundedCornerShape(15.dp)
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val face = if (ready) accent else Color(0xFF354750)
    Box(modifier.background(lerp(face, Color.Black, .24f), shape)
        .clickable(touch, null, enabled, role = Role.Button, onClick = onClick)
        .semantics { contentDescription = label }
        .padding(bottom = 4.dp)) {
        Text(label.uppercase(), Modifier.fillMaxWidth().offset(y = if (down) 4.dp else 0.dp)
            .background(face, shape).padding(12.dp).clearAndSetSemantics {},
            textAlign = TextAlign.Center, color = if (ready) Color(0xFF13252A) else Color(0xFFCEDADF),
            fontSize = 16.sp, lineHeight = 24.sp, letterSpacing = 1.sp, fontWeight = FontWeight.Black)
    }
}

@Composable
internal fun RecognitionTile(label: String, chosen: Boolean, right: Boolean, wrong: Boolean,
                             celebrate: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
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
    val rim = if (right || chosen) ink else Color(0xFF475D67)
    val phase by responsePhase(celebrate)
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.zIndex(if (celebrate) 1f else 0f).clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        .background(Color(0xFF40515C), shape).padding(bottom = 3.dp)
        .drawWithContent {
            drawContent()
            if (phase < 1f) {
                for (i in 0..7) {
                    val x = size.width * ((i * 37 + 5) % 100) / 100f
                    val y = (if (i % 2 == 0) 0f else size.height) +
                        (60f * phase * phase - 42f * phase - (i % 3) * 8f).dp.toPx()
                    val r = (3 + i % 5).dp.toPx() * (1f - phase * phase)
                    rotate(phase * 190 + i * 26f, Offset(x,y)) {
                        drawRoundRect(Lime, Offset(x-r,y-r), Size(2*r,2*r), CornerRadius(r*.35f), alpha = .8f)
                    }
                }
            }
        }) {
        Text(label, Modifier.fillMaxWidth().graphicsLayer {
            translationY = -28.dp.toPx() * sin(Math.PI * Math.pow(phase.toDouble(), .65)).toFloat()
        }.clip(shape).background(fill).border(2.dp, rim, shape).drawWithContent {
            drawContent()
            if (phase < .8f) {
                val x = (size.width + size.height * 2) * phase / .8f - size.height
                val stripe = Path().apply {
                    moveTo(x, 0f)
                    lineTo(x + size.height * .8f, 0f)
                    lineTo(x + size.height * .3f, size.height)
                    lineTo(x - size.height * .5f, size.height)
                    close()
                }
                drawPath(stripe, Color.White, alpha = .26f)
            }
        }.padding(12.dp), color = ink, fontSize = 18.sp, lineHeight = 26.sp,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    }
}
