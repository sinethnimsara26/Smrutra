package com.smrutra.app

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class StudyDayTest {
    @Test fun localMidnightAndTimeZoneChanges() {
        val before = Instant.parse("2026-12-13T18:29:59Z").epochSecond
        val colombo = ZoneId.of("Asia/Colombo")
        assertEquals(localDay(before, colombo) + 1, localDay(before + 1, colombo))
        assertEquals(localDay(before, ZoneId.of("UTC")), localDay(before + 1, ZoneId.of("UTC")))
        assertEquals(localDay(before + 1, ZoneId.of("UTC")) + 1, localDay(before + 1, colombo))
    }

    @Test fun streakSurvivesUntilNextAvailableStudyDayAndDeduplicatesXp() {
        assertEquals(3, calculateStreak(setOf(10, 11, 12), 13))
        assertEquals(0, calculateStreak(setOf(10, 11, 12), 14))
        val event = Event(eventId = "review", itemId = "item", utc = 0, day = 10, earned = true, payload = "{}")
        assertEquals(2, xpKeys(listOf(event, event, event.copy(day = 11), event.copy(itemId = "item2", earned = false))).size)
    }
}
