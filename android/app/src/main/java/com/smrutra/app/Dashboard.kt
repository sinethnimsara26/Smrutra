package com.smrutra.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private data class Destination(val page: Page, val title: String, val icon: Int)

private val destinations = listOf(
    Destination(Page.Progress, "Progress", R.drawable.ic_progress),
    Destination(Page.Today, "Home", R.drawable.ic_today),
    Destination(Page.Library, "Library", R.drawable.ic_book),
)

internal val Page.isDashboard get() = destinations.any { it.page == this }

internal val DashboardBackgroundStops = listOf(Color(0xFF11162A), Color(0xFF211D43), Color(0xFF301D43))

internal fun Modifier.dashboardBackground() = background(Brush.verticalGradient(DashboardBackgroundStops))

private val deckColors = listOf(
    Color(0xFF554584) to Color(0xFF342650),
    Color(0xFF275963) to Color(0xFF193C4A),
    Color(0xFF69405E) to Color(0xFF462439),
    Color(0xFF3F5580) to Color(0xFF293752),
)

@Composable
internal fun DeckSurface(index: Int, content: @Composable ColumnScope.() -> Unit) {
    val (top, bottom) = deckColors[index % deckColors.size]
    val shape = RoundedCornerShape(26.dp)
    Column(Modifier.fillMaxWidth().clip(shape).appLight(1).background(Brush.verticalGradient(listOf(top.copy(.25f), bottom.copy(.38f))))
        .border(1.dp, top.copy(red = (top.red + .18f).coerceAtMost(1f),
            green = (top.green + .18f).coerceAtMost(1f), blue = (top.blue + .18f).coerceAtMost(1f)), shape)
        .padding(horizontal = 17.dp, vertical = 13.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        content = content)
}

@Composable
internal fun HomeMascot(library: Library?, now: Long) {
    val day = localDay(now)
    val done = library?.done(day) ?: 0
    val empty = library?.items.isNullOrEmpty()
    val complete = library != null && done >= library.settings.dailyGoal
    val caughtUp = library != null && !empty && library.training(now, day).primary.isEmpty()
    val (pose, message) = when {
        empty -> "greeting" to "Ready when you are!"
        complete -> "face.laughter" to "You reached today’s goal!"
        caughtUp -> "correct" to "You’re all caught up."
        done > 0 -> "celebrate" to "You’re on a roll!"
        else -> "relationship.teasing" to "One round with me?"
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = androidx.compose.ui.platform.LocalDensity.current.fontScale >= 1.5f
        val size = (maxWidth.value * if (compact) .47f else .61f).toInt()
            .coerceIn(if (compact) 122 else 164, if (compact) 164 else 230)
        val overlap = if (compact) 13.dp else 25.dp
        val reduced = library?.settings?.reducedMotion == true || !android.animation.ValueAnimator.areAnimatorsEnabled()
        Row(Modifier.fillMaxWidth().padding(start = 22.dp), verticalAlignment = Alignment.CenterVertically) {
            val display = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium
            Text(
                message,
                Modifier.weight(1f).padding(top = 12.dp, bottom = 12.dp, end = 3.dp)
                    .graphicsLayer { rotationZ = if (compact) -2f else -5f },
                color = Color(0xFFFDF3FF),
                style = display.copy(
                    lineHeight = if (compact) 24.sp else 29.sp,
                    letterSpacing = (-.8).sp,
                    shadow = Shadow(Color(0xE0BB83FF), Offset(0f, 1f), 17f),
                ),
                fontFamily = MascotDisplayFont,
                fontWeight = FontWeight.ExtraBold,
            )
            Box(Modifier.width(size.dp).height(size.dp - overlap).offset(y = overlap / 2),
                contentAlignment = Alignment.Center) {
                Box(Modifier.requiredSize((size * .86f).dp).clip(CircleShape).background(Brush.radialGradient(
                    listOf(Color(0x806F51CD), Color.Transparent),
                )))
                CastPortrait(guides.first(), Expressions.authored(pose), reduced, size,
                    Modifier.requiredSize(size.dp))
            }
        }
    }
}

@Composable
internal fun DashboardContent(page: Page, reducedMotion: Boolean, content: @Composable (Page) -> Unit) {
    val state = rememberSaveableStateHolder()
    val previous = remember { arrayOf(page) }
    val entrance = remember { Animatable(1f) }
    val motion = !reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled()
    LaunchedEffect(page, motion) {
        val from = previous[0]
        previous[0] = page
        if (motion && from != page && from.isDashboard && page.isDashboard) {
            val sign = if (destinations.indexOfFirst { it.page == page } >
                destinations.indexOfFirst { it.page == from }) 1f else -1f
            entrance.snapTo(sign * .01f)
            entrance.animateTo(sign, tween(180))
        } else entrance.snapTo(1f)
    }
    Box(Modifier.fillMaxSize().graphicsLayer {
        if (motion && page.isDashboard) {
            val progress = kotlin.math.abs(entrance.value)
            val direction = if (entrance.value < 0f) -1f else 1f
            translationX = direction * (1f - progress) * 18.dp.toPx()
            alpha = .78f + .22f * progress
            compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
        }
    }) {
        state.SaveableStateProvider(page.name) { content(page) }
    }
}

@Composable
internal fun DashboardBar(app: AppController) {
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(
            0f to Color.Transparent,
            .38f to Color(0xAA2E2148),
            .72f to Color(0xF51B1933),
            1f to Color(0xFF161629),
        )))
        val lens = RoundedCornerShape(24.dp)
        Box(Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
            .padding(bottom = 19.dp).fillMaxWidth(.81f).height(47.dp).clip(lens)
            .background(Brush.verticalGradient(listOf(Color(0xD1504A70), Color(0xB22D2A49), Color(0xBF25223A))))
            .border(1.dp, Brush.verticalGradient(listOf(Color(0x8FDBD5F6), Color(0x26372E54))), lens))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp)
            .selectableGroup(), verticalAlignment = Alignment.Bottom) {
            destinations.forEach { destination ->
                val home = destination.page == Page.Today
                val selected = app.page == destination.page
                val targetTint = if (selected) Color(0xFFCCBBFF) else Color(0xFFEBE7F8)
                val reduced = app.library?.settings?.reducedMotion == true ||
                    !android.animation.ValueAnimator.areAnimatorsEnabled()
                val tint = if (reduced) targetTint else animateColorAsState(
                    targetTint, animationSpec = spring(stiffness = 500f), label = "Tab selection",
                ).value
                val ink = Color(0xFF17213A)
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                        .semantics(mergeDescendants = true) { contentDescription = destination.title }
                        .selectable(selected = selected, enabled = !app.busy, role = Role.Tab,
                            onClick = { app.navigate(destination.page) })
                        .heightIn(min = 56.dp).padding(bottom = 5.dp, top = if (home) 0.dp else 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        if (home) Modifier.size(60.dp).clip(CircleShape).background(Brush.radialGradient(
                            if (selected) listOf(Color(0xFFFFF7FF), Color(0xFFD6C0FF), Color(0xFF9E86DC))
                            else listOf(Color(0xFFF2ECFF), Color(0xFFC5B8E1), Color(0xFF9588B4)),
                        )).border(1.dp, Color(0xFFF0DFFF), CircleShape)
                        else Modifier.size(width = 46.dp, height = 29.dp).clip(CircleShape)
                            .background(if (selected) Color(0xFF5B507C) else Color.Transparent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(painterResource(destination.icon), null, Modifier.size(if (home) 31.dp else 23.dp),
                            tint = if (home) ink else tint)
                    }
                    Text(destination.title, Modifier.clearAndSetSemantics {}, color = tint, style = MaterialTheme.typography.labelLarge,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
        }
    }
}
