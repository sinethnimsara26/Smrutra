package com.smrutra.app

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    content: @Composable ColumnScope.() -> Unit,
) {
    val target = (completed.toFloat() / total.coerceAtLeast(1)).coerceIn(0f, 1f)
    val animated by animateFloatAsState(target, tween(if (reducedMotion) 0 else 280), label = "Lesson progress")
    Column(Modifier.fillMaxSize().padding(horizontal = 20.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextButton(onClick = onClose, enabled = closeEnabled,
                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                    .semantics { contentDescription = closeLabel }) {
                Text("×", style = MaterialTheme.typography.headlineSmall)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                LinearProgressIndicator(progress = { animated }, modifier = Modifier.fillMaxWidth())
                Text("$completed of $total completed", style = MaterialTheme.typography.labelMedium)
            }
        }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(top = 10.dp, bottom = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content)
    }
}
