package com.smrutra.app

import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryDueThresholdTest {
    @Test fun thresholdChangesOnlyWhenTheDueSetChanges() {
        val due = listOf(10L, 10L, 40L)
        assertEquals(Long.MIN_VALUE, libraryDueThreshold(emptyList(), 50))
        assertEquals(Long.MIN_VALUE, libraryDueThreshold(due, 9))
        assertEquals(10L, libraryDueThreshold(due, 10))
        assertEquals(10L, libraryDueThreshold(due, 39))
        assertEquals(40L, libraryDueThreshold(due, 40))
        assertEquals(10L, libraryDueThreshold(due, 15))
    }
}
