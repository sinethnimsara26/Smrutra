package com.smrutra.app

import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class JourneyPopupPositionTest {
    @Test fun doubleTapMovesOnlyToFirstSafePixel() {
        val guard = MascotGuard(620, 975, 1578)
        for (top in listOf(200, 670, 726)) {
            val delta = requireNotNull(guard.clearance(top, 196, 32, 20))
            assertEquals(null, guard.slot(top + delta - 1, 196, 32, 20))
            assertEquals(975, requireNotNull(guard.slot(top + delta, 196, 32, 20)).top + 20)
            assertEquals(null, guard.clearance(top + delta, 196, 32, 20))
        }
        assertEquals(null, guard.clearance(1550, 196, 32, 20))
        assertEquals(null, guard.copy(floor = 990).clearance(200, 196, 32, 20))
    }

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

    @Test fun recallAtReportedHeightOpensButHigherTapStaysBlocked() {
        val guard = fittedMascotGuard(center = 932, fittedHeight = 617, floor = 1578)
        val slot = checkNotNull(guard.slot(circleTop = 670, diameter = 196, gap = 32, pointer = 20))
        assertEquals(898, slot.top)
        assertEquals(true, slot.height >= 460)
        assertEquals(null, guard.slot(circleTop = 591, diameter = 196, gap = 32, pointer = 20))
        assertEquals(false, checkNotNull(guard.slot(1388, 196, 32, 20)).below)
    }

    @Test fun visibleCardCanTouchWaistButNeverCrossIt() {
        val guard = fittedMascotGuard(932, 617, 1578)
        assertEquals(840, guard.waist)
        assertEquals(null, guard.slot(591, 196, 32, 20))
        assertEquals(840, checkNotNull(guard.slot(592, 196, 32, 20)).top + 20)
    }

    @Test fun blockedUntilCardClearsWaistThenTracksEveryPixel() {
        val guard = MascotGuard(620, 975, 1578)
        for (top in listOf(100, 580, 620, 655, 700, 726)) {
            assertEquals(null, guard.slot(top, 196, 32, 20))
        }
        for (top in 727..915) {
            val slot = checkNotNull(guard.slot(top, 196, 32, 20))
            assertEquals(true, slot.below)
            assertEquals(top + 196 + 32, slot.top)
        }
    }

    @Test fun singleAndDoublePathsCanMoveDownWithoutLosingTheFirstCircle() {
        for (height in listOf(360, 520, 647, 850, 1000)) {
            val travel = pathTravel(height.dp)
            for (count in 1..2) {
                val top = travel.top.value.toInt()
                val range = top + count * 168 + travel.bottom.value.toInt() - height
                assertEquals(true, range > 0)
                assertEquals(true, top + 104 <= height)
                val waist = height / 2 + minOf(310, height) * 6 / 100
                val guard = MascotGuard(0, waist, height)
                for (i in 0 until count) {
                    val lowest = top + i * 168 + 3
                    assertEquals(true, (0..range).any { guard.slot(lowest - it, 98, 16, 10) != null })
                }
            }
        }
    }

    @Test fun everyAllowedPositionIsAttachedToItsRingAndClearsRachel() {
        for (scale in 1..4) {
            val guard = MascotGuard(310 * scale, 488 * scale, 789 * scale)
            for (top in 0..789 * scale step 7) {
                val slot = guard.slot(top, 98 * scale, 16 * scale, 10 * scale) ?: continue
                val height = minOf(240 * scale, slot.height)
                val pos = JourneyPopupPosition(16 * scale, slot).calculatePosition(
                    IntRect(0, top, 98 * scale, top + 98 * scale),
                    IntSize(360 * scale, 805 * scale), LayoutDirection.Ltr, IntSize(316 * scale, height))
                assertEquals(true, pos.y + 10 * scale >= guard.waist && pos.y + height <= guard.floor)
                assertEquals(if (slot.below) top + 114 * scale else top - height - 16 * scale, pos.y)
            }
        }
    }
    @Test fun expansionStartsAtPointerAndSettlesBeforeReflectionFinishes() {
        assertEquals(0f, panelGrowth(0f), .001f)
        assertEquals(1f, panelGrowth(1f), .001f)
        assertEquals(true, panelGrowth(50f / PANEL_IN_MS) in .48f.. .6f)
        assertEquals(true, panelGrowth(120f / PANEL_IN_MS) > .89f)
        assertEquals(true, PANEL_OUT_MS < PANEL_IN_MS && PANEL_IN_MS < LIGHT_PASS_MS)
        val samples = (0..PANEL_IN_MS).map { panelGrowth(it.toFloat() / PANEL_IN_MS) }
        assertEquals(true, samples.zipWithNext().all { (a,b) -> a <= b && b <= 1f })
    }

    @Test fun sharedFramesPreserveEveryVisibleBubblePhaseAndWakeBeforeWrap() {
        for (speed in listOf(.5f, 1f, 2f)) {
            val seeds = listOf(Int.MIN_VALUE, -47, 0, 71, Int.MAX_VALUE)
            val beats = seeds.map { BubbleBeat(it) }
            for (ms in 0..12000 step 10) {
                val waits = beats.map { it.advance(1_000_000L + ms * 1_000_000L, speed) }
                for ((i, seed) in seeds.withIndex()) {
                    val expected = bubblePhase(ms / speed, seed)
                    assertEquals(if (expected >= .61f) -1f else expected, beats[i].phase.floatValue, .00001f)
                    if (expected < .61f) assertEquals(0L, waits.min())
                    if (waits[i] > 0L) {
                        val wakePhase = bubblePhase((ms + waits[i]) / speed, seed)
                        assertEquals(true, wakePhase >= .61f)
                    }
                }
            }
        }
    }

    @Test fun unfinishedActivitiesHaveStaggeredBoundedCycles() {
        val seeds = listOf(Int.MIN_VALUE, -47, 0, 71, Int.MAX_VALUE)
        assertEquals(true, seeds.map { bubblePhase(0f, it) }.distinct().size > 3)
        for (seed in seeds) {
            assertEquals(true, (0..3000 step 15).all { bubblePhase(it.toFloat(), seed) in 0f..1f })
        }
    }
}
