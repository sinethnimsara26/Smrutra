package com.smrutra.app

import android.content.ContextWrapper
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.platform.ComposeView

/** Runs the normal app with an isolated Activity configuration in the QA APK. */
class LayoutAuditActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        val scale = intent.getFloatExtra("fontScale", 1f).coerceIn(1f, 2f)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val configured = createConfigurationContext(Configuration().apply { fontScale = scale })
        val activityContext = object : ContextWrapper(this) {
            override fun getResources() = configured.resources
        }
        setContentView(ComposeView(activityContext).apply { setContent { SmrutraApp() } })
        requestedOrientation = if (intent.getBooleanExtra("landscape", false))
            ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
    }
}
