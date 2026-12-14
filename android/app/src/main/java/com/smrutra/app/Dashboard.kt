package com.smrutra.app

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

private data class Destination(val page: Page, val title: String, val icon: Int)

private val destinations = listOf(
    Destination(Page.Progress, "Progress", R.drawable.ic_progress),
    Destination(Page.Today, "Home", R.drawable.ic_today),
    Destination(Page.Library, "Library", R.drawable.ic_book),
)

internal val Page.isDashboard get() = destinations.any { it.page == this }

internal fun Modifier.dashboardBackground() = background(Brush.verticalGradient(
    listOf(Color(0xFF11162A), Color(0xFF211D43), Color(0xFF301D43)),
))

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
    Column(Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(top, bottom)))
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
            Text(message, Modifier.weight(1f).padding(end = 4.dp), color = Color(0xFFF7EEFF),
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Black)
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
    if (page.isDashboard && !reducedMotion) {
        AnimatedContent(page, label = "Dashboard destination", transitionSpec = {
            val direction = if (destinations.indexOfFirst { it.page == targetState } >
                destinations.indexOfFirst { it.page == initialState }) 1 else -1
            (fadeIn(tween(170)) + slideInHorizontally(tween(220)) { direction * it / 8 }) togetherWith
                (fadeOut(tween(110)) + slideOutHorizontally(tween(170)) { -direction * it / 8 })
        }) { target ->
            state.SaveableStateProvider(target.name) { content(target) }
        }
    } else {
        state.SaveableStateProvider(page.name) { content(page) }
    }
}

@Composable
internal fun DashboardBar(app: AppController) {
    val shape = RoundedCornerShape(topStart = 34.dp, topEnd = 34.dp)
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.matchParentSize().padding(top = 16.dp).clip(shape)
            .background(Brush.verticalGradient(listOf(Color(0xF5503D70), Color(0xFF252343), Color(0xFF19192D))))) {
            Box(Modifier.fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(
                listOf(Color.Transparent, Color(0xFFBEA5F0), Color(0xFF7566A8), Color.Transparent),
            )))
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
                listOf(Color(0x111FD4CF), Color.Transparent, Color(0x265B469A)),
            )))
        }
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp)
            .selectableGroup(), verticalAlignment = Alignment.Bottom) {
            destinations.forEach { destination ->
                val home = destination.page == Page.Today
                val selected = app.page == destination.page
                val tint = if (selected) Color(0xFFCCBBFF) else Color(0xFFEBE7F8)
                val ink = Color(0xFF17213A)
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(24.dp))
                        .semantics(mergeDescendants = true) { contentDescription = destination.title }
                        .selectable(selected = selected, enabled = !app.busy, role = Role.Tab,
                            onClick = { app.navigate(destination.page) })
                        .heightIn(min = 56.dp).padding(bottom = 6.dp, top = if (home) 0.dp else 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        if (home) Modifier.size(60.dp).clip(CircleShape).background(Brush.verticalGradient(
                            if (selected) listOf(Color(0xFFF2E9FF), Color(0xFFC6ADFF), Color(0xFFAC91EA))
                            else listOf(Color(0xFFE4DDF4), Color(0xFFBEB0DA), Color(0xFFA397BE)),
                        )).border(1.dp, Color(0xFFF0DFFF), CircleShape)
                        else Modifier.size(width = 46.dp, height = 28.dp).clip(CircleShape)
                            .background(if (selected) Color(0xFF4B5F79) else Color.Transparent),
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
