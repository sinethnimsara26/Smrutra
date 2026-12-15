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
}
