package com.smrutra.app

import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class JourneyPopupPositionTest {
    private val placement = JourneyPopupPosition(16)
    private val window = IntSize(360, 720)
    private val popup = IntSize(260, 190)

    @Test fun placesBelowUpperNodeAndKeepsLeftEdgeOnScreen() {
        assertEquals(IntOffset(16, 164), placement.calculatePosition(
            IntRect(18, 56, 110, 148), window, LayoutDirection.Ltr, popup,
        ))
        assertEquals(JourneyPopupPointer(48, pointsUp = true), placement.pointer)
    }

    @Test fun placesAboveLowerNodeAndKeepsRightEdgeOnScreen() {
        assertEquals(IntOffset(84, 362), placement.calculatePosition(
            IntRect(240, 568, 332, 660), window, LayoutDirection.Ltr, popup,
        ))
        assertEquals(JourneyPopupPointer(202, pointsUp = false), placement.pointer)
    }

    @Test fun scrollingRecognitionKeepsThePointerAndCardBelowTheWaist() {
        val guard = MascotGuard(620, 975, 1578)
        for (top in listOf(580, 620, 655, 700)) {
            val band = checkNotNull(guard.slot(top, 196, 32))
            assertEquals(true, band.below)
            assertEquals(1007, band.top)
        }
    }

    @Test fun allScrollOffsetsProtectTheUpperBodyIncludingTallCards() {
        for (scale in 1..4) {
            val guard = MascotGuard(310 * scale, 488 * scale, 789 * scale)
            for (top in 0..789 * scale step 7) {
                val band = checkNotNull(guard.slot(top, 98 * scale, 16 * scale))
                val provider = JourneyPopupPosition(16 * scale, band)
                for (requested in listOf(185, 260, 470)) {
                    val height = minOf(requested * scale, band.height)
                    val pos = provider.calculatePosition(IntRect(0, top, 98 * scale, top + 98 * scale),
                        IntSize(360 * scale, 805 * scale), LayoutDirection.Ltr, IntSize(316 * scale, height))
                    assertEquals(true, pos.y >= band.top && pos.y + height <= band.bottom)
                    assertEquals(true, pos.y >= guard.waist + 16 * scale ||
                        pos.y + height <= guard.head - 16 * scale)
                }
            }
        }
    }

    @Test fun noTapTargetWhenNeitherSideCanFitAnAction() {
        assertEquals(null, MascotGuard(120, 204, 295).slot(100, 98, 16))
    }
}
