package com.smrutra.app

import kotlin.random.Random
import org.junit.Assert.*
import org.junit.Test

class IdleCycleTest {
    @Test fun everyLookUsesEveryCellAndTakesASeatAfterStanding() {
        val orders = mutableSetOf<List<Int>>()
        repeat(120) { seed ->
            val beats = idleCycle(Random(seed))
            val cells = beats.map { it.cell }
            assertEquals((0..29).toSet(), cells.toSet())
            val chair = cells.indexOf(18)
            assertEquals((18..25).toList(), cells.subList(chair, chair + 8))
            assertTrue(cells.indexOf(27) > cells.indexOf(26))
            assertTrue(cells.indexOf(28) > cells.lastIndexOf(27))
            assertTrue(beats.take(chair).sumOf { it.holdMs } > 18000)
            assertTrue(beats.all { it.holdMs > 0 })
            assertEquals((23 downTo 18).toList(), cells.takeLast(6))
            (cells + 0).zipWithNext().forEach { (a, b) ->
                assertTrue("Missing $a to $b", idleEdge(a, b) in idleEdges)
            }
            assertTrue(idleEdges.size * 7 > 30 * 6)
            orders += cells
            assertNotEquals(cells[1], idleCycle(Random(seed), cells[1])[1].cell)
        }
        assertTrue(orders.size > 100)
    }
}
