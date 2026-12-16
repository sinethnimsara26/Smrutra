package com.smrutra.app

import androidx.compose.foundation.background
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontVariation

internal val IdentityAmber = Color(0xFFFCD34D)
internal val IdentitySuccess = Color(0xFF86EFAC)
internal val IdentitySky = Color(0xFF93C5FD)
internal val GlassEdge = Color(0xFF607192)

internal val WordmarkFont = FontFamily(Font(R.font.rajdhani_bold, FontWeight.Bold))
@OptIn(androidx.compose.ui.text.ExperimentalTextApi::class)
internal val MascotDisplayFont = FontFamily(Font(
    R.font.bricolage_grotesque, FontWeight.ExtraBold,
    variationSettings = FontVariation.Settings(FontVariation.weight(800)),
))
internal val ReadingFont = FontFamily(Font(R.font.atkinson_next))
private val BodyFont = ReadingFont

// Display only. The underlying spelling remains the search, scoring and checkpoint key.
internal fun String.displayWord() = replaceFirstChar { it.titlecase() }
internal val IdentityTypography = Typography().let {
    Typography(
        displayLarge = it.displayLarge.copy(fontFamily = BodyFont),
        displayMedium = it.displayMedium.copy(fontFamily = BodyFont),
        displaySmall = it.displaySmall.copy(fontFamily = BodyFont),
        headlineLarge = it.headlineLarge.copy(fontFamily = MascotDisplayFont),
        headlineMedium = it.headlineMedium.copy(fontFamily = MascotDisplayFont),
        headlineSmall = it.headlineSmall.copy(fontFamily = MascotDisplayFont),
        titleLarge = it.titleLarge.copy(fontFamily = MascotDisplayFont),
        titleMedium = it.titleMedium.copy(fontFamily = BodyFont, fontSize = 19.sp, lineHeight = 25.sp),
        titleSmall = it.titleSmall.copy(fontFamily = BodyFont, fontSize = 17.sp, lineHeight = 23.sp),
        bodyLarge = it.bodyLarge.copy(fontFamily = BodyFont, fontSize = 18.sp, lineHeight = 24.sp),
        bodyMedium = it.bodyMedium.copy(fontFamily = BodyFont, fontSize = 17.sp, lineHeight = 23.sp),
        bodySmall = it.bodySmall.copy(fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 22.sp),
        labelLarge = it.labelLarge.copy(fontFamily = BodyFont, fontSize = 16.sp, lineHeight = 22.sp),
        labelMedium = it.labelMedium.copy(fontFamily = BodyFont, fontSize = 15.sp, lineHeight = 21.sp),
        labelSmall = it.labelSmall.copy(fontFamily = BodyFont, fontSize = 14.sp, lineHeight = 20.sp),
    )
}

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

