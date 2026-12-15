package com.smrutra.app

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

class JourneyContrastTest {
    private fun ratio(foreground: Color, background: Color): Float {
        val light = foreground.luminance()
        val dark = background.luminance()
        return (maxOf(light, dark) + .05f) / (minOf(light, dark) + .05f)
    }

    @Test fun opaqueGlyphAndPathTextMeetContrastTargets() {
        assertTrue(ratio(JourneyGlyphForeground, JourneyGlyphBackground) >= 3f)
        DashboardBackgroundStops.forEach { background ->
            assertTrue(ratio(JourneyCaption, background) >= 4.5f)
            assertTrue(ratio(JourneyGlyphForeground, background) >= 4.5f)
        }
        assertTrue(ratio(IdentityColors.onSurface, JourneyPopupBackground) >= 4.5f)
    }
}
