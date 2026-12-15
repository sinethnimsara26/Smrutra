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
        (JourneyActivityColors.values + JourneyCompleteColor).forEach { face ->
            assertTrue(ratio(JourneyGlyphBackground, journeyFaceShade(face)) >= 3f)
            JourneyBackgroundStops.forEach { background ->
                assertTrue(ratio(face, background) >= 4.5f)
            }
        }
        JourneyBackgroundStops.forEach { background ->
            assertTrue(ratio(JourneyCaption, background) >= 4.5f)
            assertTrue(ratio(JourneyGlyphForeground, background) >= 4.5f)
        }
        assertTrue(ratio(IdentityColors.onSurface, JourneyPopupBackground) >= 4.5f)
    }
}
