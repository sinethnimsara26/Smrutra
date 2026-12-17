package com.smrutra.app

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Fixed base and translating face, adapted from the interaction pattern documented in UI-SOURCES.md.
@Composable
internal fun GameSurface(
    face: Color,
    base: Color,
    pressed: Boolean,
    reducedMotion: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(17.dp),
    lip: Dp = 6.dp,
    edge: Color = Color.White.copy(alpha = .19f),
    celebrate: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val travel by animateDpAsState(if (pressed) lip else 0.dp,
        if (reducedMotion) snap() else spring(dampingRatio = .78f, stiffness = 700f),
        label = "Button depth")
    val shine = remember(face) { Brush.verticalGradient(listOf(
        androidx.compose.ui.graphics.lerp(face, Color.White, .12f), face, journeyFaceShade(face),
    )) }
    val sweep = remember { Animatable(-.4f) }
    LaunchedEffect(celebrate, reducedMotion) {
        sweep.snapTo(-.4f)
        if (celebrate && !reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            sweep.animateTo(1.4f, tween(355, easing = androidx.compose.animation.core.LinearEasing))
        }
    }
    Box(modifier) {
        Box(Modifier.matchParentSize().padding(top = lip).background(base, shape))
        Box(Modifier.fillMaxWidth().padding(bottom = lip)
            .graphicsLayer { translationY = travel.toPx() }
            .background(shine, shape).border(1.dp, edge, shape)
            .clip(shape).drawWithContent {
                val compression = if (lip.value > 0) (travel.value / lip.value).coerceIn(0f, 1f) else 0f
                pressedEdge(compression)
                val position = sweep.value
                if (celebrate && position > -.39f && position < 1.39f) {
                    val x = position * size.width
                    val band = size.width * .22f
                    drawRect(Brush.linearGradient(
                        listOf(Color.Transparent, Color.White.copy(alpha = .12f),
                            Color.White.copy(alpha = .46f), Color.White.copy(alpha = .46f), Color.Transparent),
                        Offset(x - band, size.height), Offset(x + band, 0f)),
                        size = Size(size.width, 3.dp.toPx()))
                }
                drawContent()
            },
            contentAlignment = Alignment.Center, content = content)
    }
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.pressedEdge(depth: Float) {
    if (depth <= 0f) return
    val x = size.width * (.27f + depth * .4f)
    val y = size.height - 2.dp.toPx()
    val width = size.width * .29f
    drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Color.White, Color.Transparent),
        x - width, x + width), Offset(x-width, y), Offset(x+width, y), 4.dp.toPx(), alpha = .84f * depth)
}

@Composable
internal fun GameButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    reducedMotion: Boolean = false,
    face: Color = Color(0xFFB6EFDA),
    ink: Color = JourneyGlyphBackground,
    selected: Boolean = false,
    locked: Boolean = false,
    celebrate: Boolean = false,
) {
    if (LocalQuestionLight.current != null && !locked && !selected && !celebrate) {
        LessonAction(label, onClick, modifier, enabled, face)
        return
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val tint = if (enabled) face else Color(0xFF40545A)
    val base = androidx.compose.ui.graphics.lerp(tint, Color.Black, .45f)
    val control = if (locked) modifier else modifier.clickable(interactionSource = interaction,
        indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
    GameSurface(tint, base, pressed && enabled, reducedMotion, control,
        edge = if (selected) Color(0xFFE5FFEF) else Color.White.copy(alpha = .19f), celebrate = celebrate) {
        Box(Modifier.heightIn(min = 51.dp).padding(horizontal = 16.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center) {
            Text(label, color = if (enabled) ink else Color(0xFFD3E1E3),
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
    }
}
