package com.smrutra.app

import org.junit.Assert.*
import androidx.compose.ui.unit.dp
import org.junit.Test

class PolishTest {
    @Test fun pathCurvesOutBesideMascotAndReturnsAtBothEnds() {
        for (height in listOf(460, 600, 650, 850)) {
            val gap = ringGap(height.dp).value
            assertTrue(gap in 22f..64f)
            if (height in 504..672) assertEquals(height.toFloat(), 4 * (104 + gap), .1f)
        }
        assertTrue(pathArc(.125f) < pathArc(.375f))
        assertTrue(pathArc(.625f) > pathArc(.875f))
        for (y in 35..70) assertTrue(pathArc(y/100f) > .8f)
    }

    @Test fun largestSafeSideWinsAtEveryAnchor() {
        for (scale in 1..4) {
            val guard = MascotGuard(310*scale, 488*scale, 789*scale)
            val gap = 16*scale
            val tip = 10*scale
            val diameter = 98*scale
            for (y in 0..guard.floor) {
                val slot = guard.bestSlot(y, diameter, gap, tip)
                if (y + diameter + gap + tip < guard.waist || y + diameter/2 >= guard.floor) {
                    assertNull(slot)
                    continue
                }
                requireNotNull(slot)
                val start = slot.top + if (slot.below) tip else 0
                assertTrue(start >= guard.waist && slot.bottom <= guard.floor)
                assertTrue(slot.bottom <= y-gap || start >= y+diameter+gap)
                assertEquals(maxOf(guard.floor-gap-y-diameter-gap-tip, y-gap-guard.waist), slot.bottom-start)
            }
        }
    }

    @Test fun swipeNeedsDirectionAndDeliberateDistance() {
        assertFalse(drawerAccepts(-120f,2000f,64f))
        assertFalse(drawerAccepts(15f,2000f,64f))
        assertFalse(drawerAccepts(50f,80f,64f))
        assertTrue(drawerAccepts(50f,900f,64f))
        assertTrue(drawerAccepts(65f,0f,64f))
    }

    @Test fun compactCopyRetainsFourDistinctActions() {
        val activities = JourneyActivity.values().map(::activityDescription)
        assertEquals(4, activities.distinct().size)
        assertTrue(activities.all { it.length <= 46 })
    }
}
