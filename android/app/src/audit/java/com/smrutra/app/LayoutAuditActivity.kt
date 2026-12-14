package com.smrutra.app

import android.content.ContextWrapper
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp

/** Shows the app or the expression pilot using a configuration local to the QA activity. */
class LayoutAuditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val scale = intent.getFloatExtra("fontScale", 1f).coerceIn(1f, 2f)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val configured = createConfigurationContext(Configuration().apply { fontScale = scale })
        val activityContext = object : ContextWrapper(this) {
            override fun getResources() = configured.resources
        }
        val previewExpressions = intent.getBooleanExtra("expressions", false)
        setContentView(ComposeView(activityContext).apply {
            setContent { if (previewExpressions) ExpressionPreview() else SmrutraApp() }
        })
    }
}

@Composable
private fun ExpressionPreview() {
    MaterialTheme(colorScheme = IdentityColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing)
                .verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)) {
                Text("Expression preview", style = MaterialTheme.typography.headlineMedium)
                guides.filter { it.id in setOf("context", "recall") }.forEach { guide ->
                    Text(guide.id, style = MaterialTheme.typography.titleLarge)
                    Expressions.pilot.values.forEach { preset ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${preset.id} · ${preset.context}")
                            GuideNote(guide, preset, reducedMotion = true)
                        }
                    }
                }
            }
        }
    }
}
