package com.smrutra.app

import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.test.platform.app.InstrumentationRegistry
import java.util.concurrent.Executor
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class CourseHistoryTest {
    @Test fun dailyPlanningReadsOneLibraryWithoutRequeryingOldDays() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        // Room invalidation queries may arrive while the assertions iterate the trace.
        val reads = java.util.concurrent.CopyOnWriteArrayList<String>()
        val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java)
            .setQueryCallback(object : RoomDatabase.QueryCallback {
                override fun onQuery(sqlQuery: String, bindArgs: List<Any?>) {
                    if (sqlQuery.startsWith("SELECT")) reads.add(sqlQuery)
                }
            }, Executor { it.run() }).build()
        try {
            val dao = db.dao()
            val store = Store(db)
            val course = journeyCourses.first()
            val now = 200L * 86400
            val day = localDay(now)
            val list = listOf("instrument", "pottery", "vessels", "orchard").mapIndexed { i, term ->
                Item("item$i", "sense$i", 1L, "en", "word$i", term, "[]", "noun")
            }
            dao.add(list)
            repeat(90) { index ->
                val id = "old$index"
                dao.addJourneyPlan(JourneyPlan(id, course.id, day - 90 + index, "Recall", 2))
                dao.addJourneySlots(listOf(JourneySlot(id, 1, "item1", 1L, null),
                    JourneySlot(id, 0, "item0", 1L, null)))
            }
            val checkpoint = JourneyCheckpoint("old89", 0, "event", "draft", "", 0, false, false)
            dao.put(checkpoint)
            dao.addJourneyPlan(JourneyPlan("other", "hi", day, "Recall", 1))
            dao.addJourneyPlan(JourneyPlan("replay", course.id, day, "ReplayRecall/old1", 1))
            reads.clear()
            val path = store.recallPath(course, now)
            assertEquals(1, reads.count { it.contains("FROM Item ORDER BY") })
            assertEquals(1, reads.count { it.contains("FROM JourneySlot") })
            assertEquals(90, path.count { it.plan.day < day })
            assertEquals(checkpoint, path[89].checkpoint)
            assertEquals(listOf(0, 1), path[89].slots.map { it.ordinal })
            assertEquals(listOf("Recall", "Recognition", "MeaningRating"),
                path.filter { it.plan.day == day }.map { it.plan.activity })
            assertEquals(path, store.recallPath(course, now))
            assertEquals(path[90], store.planDailyRecall(course, now))
        } finally { db.close() }
    }
}
