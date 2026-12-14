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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
        val previewFonts = intent.getBooleanExtra("fonts", false)
        setContentView(ComposeView(activityContext).apply {
            setContent {
                when {
                    previewFonts -> WordmarkPreview()
                    previewExpressions -> ExpressionPreview()
                    else -> SmrutraApp()
                }
            }
        })
    }
}

@Composable
private fun WordmarkPreview() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val alternate = androidx.compose.runtime.remember(context) {
        runCatching { android.graphics.Typeface.createFromAsset(context.assets, "teko.ttf") }.getOrNull()
    }
    MaterialTheme(colorScheme = IdentityColors, typography = IdentityTypography) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(22.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Rajdhani Bold")
                Text("स्मृत्र", fontFamily = WordmarkFont, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                    style = MaterialTheme.typography.headlineLarge)
                Text("Teko Bold")
                if (alternate != null) {
                    val bold = android.graphics.Typeface.create(alternate, 700, false)
                    Text("स्मृत्र", fontFamily = androidx.compose.ui.text.font.FontFamily(bold),
                        style = MaterialTheme.typography.headlineLarge)
                } else Text("Local comparison font unavailable")
            }
        }
    }
}

@Composable
private fun ExpressionPreview() {
    val assets = androidx.compose.ui.platform.LocalContext.current.assets
    val guidesToReview = guides.filter { it.id in setOf("context", "recall") }
    val available = androidx.compose.runtime.remember(assets) {
        guidesToReview.associate { it.id to assets.list("cast/${it.id}").orEmpty().map { file ->
            file.removeSuffix(".webp")
        }.toSet() }
    }
    MaterialTheme(colorScheme = IdentityColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            LazyColumn(
                Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item { Text("Expression preview", style = MaterialTheme.typography.headlineMedium) }
                guidesToReview.forEach { guide ->
                    val staged = available.getValue(guide.id)
                    item { Text(guide.id, style = MaterialTheme.typography.titleLarge) }
                    items((Expressions.pilot.keys + staged).sorted()) { id ->
                        val preset = Expressions.pilot[id] ?: Expressions.resolve("neutral").copy(id = id)
                        val status = when {
                            id in staged -> "Staged"
                            "neutral" in staged -> "Neutral fallback"
                            else -> "Placeholder"
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("$id · $status")
                            GuideNote(guide, preset, reducedMotion = true)
                        }
                    }
                }
            }
        }
    }
}
