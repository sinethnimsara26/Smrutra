package com.smrutra.app

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.animation.expandVertically
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

@Composable
internal fun LessonShell(
    completed: Int,
    total: Int,
    reducedMotion: Boolean,
    closeEnabled: Boolean,
    closeLabel: String,
    onClose: () -> Unit,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val target = (completed.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    val animated by animateFloatAsState(target, tween(if (reducedMotion) 0 else 280), label = "Lesson progress")
    BoxWithConstraints(Modifier.fillMaxSize().padding(horizontal = 18.dp)) {
        val footerLimit = (maxHeight * .53f).coerceAtLeast(90.dp)
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().heightIn(min = 58.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                IconButton(onClick = onClose, enabled = closeEnabled, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(R.drawable.ic_close), closeLabel, Modifier.size(31.dp))
                }
                val progressColor = MaterialTheme.colorScheme.primary
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                androidx.compose.foundation.Canvas(Modifier.weight(1f).height(18.dp)
                    .semantics {
                        contentDescription = "$completed of $total completed"
                        progressBarRangeInfo = androidx.compose.ui.semantics.ProgressBarRangeInfo(target, 0f..1f)
                    }) {
                    val radius = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                    drawRoundRect(trackColor, cornerRadius = radius)
                    if (animated > 0f) drawRoundRect(progressColor,
                        size = androidx.compose.ui.geometry.Size(size.width * animated, size.height),
                        cornerRadius = radius)
                }
            }
            if (footer == null) {
                Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(top = 12.dp, bottom = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp), content = content)
            } else {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                    val minContent = if (LocalDensity.current.fontScale <= 1.2f) maxHeight else 0.dp
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                        .heightIn(min = minContent).padding(top = 12.dp, bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
                }
                Column(Modifier.fillMaxWidth().heightIn(max = footerLimit)
                    .verticalScroll(rememberScrollState()).padding(bottom = 12.dp, top = 6.dp)) { footer() }
            }
        }
    }
}

@Composable
internal fun LessonAnswerFeedback(
    correct: Boolean,
    reducedMotion: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    val entering = androidx.compose.runtime.remember { androidx.compose.animation.core.MutableTransitionState(false) }
    entering.targetState = true
    val animated = !reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled()
    AnimatedVisibility(entering, enter = if (animated) fadeIn(tween(200)) + expandVertically(tween(260), expandFrom = Alignment.Bottom)
        else androidx.compose.animation.EnterTransition.None) {
        DeckSurface(if (correct) 1 else 2) {
            Text(if (correct) "Correct" else "Not quite",
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                style = MaterialTheme.typography.titleLarge,
                color = if (correct) IdentitySuccess else MaterialTheme.colorScheme.error)
            content()
        }
    }
}

/** Keeps the answer and the learner's next action together at the foot of the lesson. */
@Composable
internal fun LessonResponseDock(
    correct: Boolean,
    reducedMotion: Boolean,
    headline: String,
    detail: String?,
    enabled: Boolean,
    onContinue: () -> Unit,
    action: String = "Continue",
) {
    val entering = androidx.compose.runtime.remember { androidx.compose.animation.core.MutableTransitionState(false) }
    entering.targetState = true
    val animate = !reducedMotion && android.animation.ValueAnimator.areAnimatorsEnabled()
    val tint = if (correct) Color(0xFF163C34) else Color(0xFF472331)
    val accent = if (correct) Color(0xFF9BE8AE) else Color(0xFFFFB8BE)
    AnimatedVisibility(entering, enter = if (animate)
        slideInVertically(tween(240)) { it / 2 } + fadeIn(tween(150))
        else androidx.compose.animation.EnterTransition.None) {
        Surface(color = tint, shape = RoundedCornerShape(22.dp), modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text((if (correct) "✓  " else "") + headline,
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.titleLarge, color = accent, fontWeight = FontWeight.Bold)
                if (detail != null) Text(detail, color = Color(0xFFF4F8F6))
                GameButton(action, onContinue, Modifier.fillMaxWidth(), enabled, reducedMotion, face = accent)
            }
        }
    }
}