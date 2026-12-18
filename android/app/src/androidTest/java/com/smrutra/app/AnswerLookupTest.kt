package com.smrutra.app

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class AnswerLookupTest {
    @Test fun frozenAnswersUseExactRevisionAndRejectRepeatAndStaleItems() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java).build()
        try {
            val dao = db.dao()
            val store = Store(db)
            val items = List(4096) { Item("id$it", "sense$it", 3L, "en", "word$it", "answer$it", "[]", "noun") }
            dao.add(items)
            val last = items.last()
            val plan = JourneyPlan("quiz", "en", 1L, "Recognition", 2)
            dao.addJourneyPlan(plan)
            val frozen = JourneySlot(plan.id, 0, last.id, last.revision, null,
                recognitionChoicesJson = """["answer4095","answer2","answer3"]""")
            dao.addJourneySlots(listOf(frozen, frozen.copy(ordinal = 1, itemRevision = 2)))
            assertEquals(last, dao.currentItem(last.id, last.revision))
            assertNull(dao.currentItem(last.id, 2))
            assertNull(dao.journeySlot(plan.id, 2))
            assertTrue(runCatching { store.recognizeMeaning(plan.id, 0, "unlisted", 1) }.isFailure)
            assertTrue(runCatching { store.recognizeMeaning(plan.id, 1, last.meaning, 1) }.isFailure)
            assertTrue(store.recognizeMeaning(plan.id, 0, last.meaning, 1))
            assertTrue(runCatching { store.recognizeMeaning(plan.id, 0, "answer2", 1) }.isFailure)
            assertEquals(true, dao.journeySlot(plan.id, 0)?.recognized)
            assertNull(dao.journeySlot(plan.id, 1)?.recognized)
            val rating = JourneyPlan("rate", "en", 1L, "MeaningRating", 2)
            dao.addJourneyPlan(rating)
            dao.addJourneySlots(listOf(frozen.copy(planId = rating.id, recognitionChoicesJson = null),
                frozen.copy(planId = rating.id, ordinal = 1, itemRevision = 2, recognitionChoicesJson = null)))
            store.rateMeaning(rating.id, 0, "Good", 1)
            assertTrue(runCatching { store.rateMeaning(rating.id, 1, "Easy", 1) }.isFailure)
            assertEquals("Good", dao.journeySlot(rating.id, 0)?.selfRating)
            // Compare the old and new read paths on identical rows. Never gate correctness on wall time.
            suspend fun oldRead() = dao.items().filter { journeyCourses.first().includes(it.language) }
                .single { it.id == last.id && it.revision == last.revision }
            assertEquals(last, oldRead())
            val oldNs = measureNanoTime { repeat(10) { assertEquals(last, oldRead()) } }
            val newNs = measureNanoTime { repeat(10) { assertEquals(last, dao.currentItem(last.id, last.revision)) } }
            android.util.Log.i("AnswerLookup", "10 reads 4096 items oldNs=$oldNs newNs=$newNs")
            Unit
        } finally { db.close() }
    }
}
