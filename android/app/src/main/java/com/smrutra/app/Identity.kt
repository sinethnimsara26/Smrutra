package com.smrutra.app

import androidx.compose.foundation.background
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

internal val IdentityAmber = Color(0xFFFCD34D)
internal val IdentitySuccess = Color(0xFF86EFAC)
internal val IdentitySky = Color(0xFF93C5FD)
internal val GlassEdge = Color(0xFF607192)

internal val IdentityColors = darkColorScheme(
    primary = Color(0xFFB9AEFF), onPrimary = Color(0xFF182039),
    primaryContainer = Color(0xFF37305E), onPrimaryContainer = Color(0xFFE7E1FF),
    secondary = IdentityAmber, onSecondary = Color(0xFF352600),
    tertiary = Color(0xFF5EEAD4), onTertiary = Color(0xFF002F2A),
    background = Color(0xFF101622), onBackground = Color(0xFFF4F7FF),
    surface = Color(0xFF1C2638), onSurface = Color(0xFFF4F7FF),
    surfaceVariant = Color(0xFF27354B), onSurfaceVariant = Color(0xFFC5D2E5),
    surfaceContainerHigh = Color(0xFF27354B),
    outline = Color(0xFF9CAFC8), error = Color(0xFFFDA4AF),
    onError = Color(0xFF3B1421),
)

private val panelHighlight = Brush.verticalGradient(
    listOf(Color(0xFF283651), Color(0xFF1C2638)),
)

internal fun Modifier.glassHighlight() = background(panelHighlight)

