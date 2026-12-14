package com.smrutra.app

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LearningContentTest {
    private fun tree(value: Any?): Any? = when (value) {
        is org.json.JSONObject -> value.keys().asSequence().associateWith { tree(value.get(it)) }
        is org.json.JSONArray -> (0 until value.length()).map { tree(value.get(it)) }
        is Number -> value.toDouble()
        else -> value
    }

    private fun payload(json: String) = tree(org.json.JSONObject(json))

    @Test fun mixedCatalogAndAuxiliaryGradesPreserveReviewsAndBackup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java).build()
        try {
            val store = Store(db)
            val oldPack = context.assets.open("demo.smrpack").use { it.readBytes() }
            val newPack = context.assets.open("learning-demo.smrpack").use { it.readBytes() }
            store.applyImport(store.previewImport(oldPack))
            store.review("item-accept-agree", 1, "learning-compat-review", "accept", false,
                false, "good", 86_400, 1)
            val old = store.library()
            assertEquals(34, store.previewImport(newPack).added)
            store.applyImport(store.previewImport(newPack))
            assertEquals(34, store.previewImport(newPack).unchanged)
            assertTrue(store.checkAuxiliary("learning-item-0", "context", " Impulsive "))
            assertFalse(store.checkAuxiliary("learning-item-0", "context", "meticulous"))
            assertTrue(store.checkAuxiliary("learning-item-8", "compare", "imply"))
            assertFalse(store.checkAuxiliary("learning-item-8", "compare", "infer"))
            assertTrue(store.checkAuxiliary("learning-item-32", "context", "घर जाना"))
            val after = store.library()
            assertEquals(61, after.items.size)
            assertEquals(old.activity, after.activity)
            assertEquals(old.memories, after.memories)
            assertEquals(old.xp(), after.xp())
            store.applyRestore(store.previewRestore(store.export()))
            val restored = store.library()
            assertEquals(after.items, restored.items)
            assertEquals(after.memories.mapValues { it.value.due }, restored.memories.mapValues { it.value.due })
            assertEquals(after.memories.mapValues { payload(it.value.payload) }, restored.memories.mapValues { payload(it.value.payload) })
            assertEquals(after.activity.map { it.eventId to payload(it.payload) }, restored.activity.map { it.eventId to payload(it.payload) })
        } finally { db.close() }
    }

    @Test fun recreatingActivityPreservesAuxiliaryProgress() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val pack = context.assets.open("learning-demo.smrpack").use { it.readBytes() }
        val entry = Native.unpack(pack).getJSONArray("entries").getJSONObject(0)
        val lesson = entry.getJSONArray("senses").getJSONObject(0).getJSONObject("learning")
        val exercise = lesson.getJSONArray("exercises").getJSONObject(0)
        val item = Item("learning-item-0", "learning-sense-0", 1, "en",
            "impulsive", "Acting without considering the consequences.", "[]", "")
        androidx.test.core.app.ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun controller(activity: MainActivity) = androidx.lifecycle.ViewModelProvider(activity)[AppController::class.java]
            scenario.onActivity {
                controller(it).startAuxiliary(item, lesson, exercise)
                controller(it).nextAuxiliaryTurn(false)
            }
            scenario.recreate()
            scenario.onActivity {
                val app = controller(it)
                assertEquals(Page.Auxiliary, app.page)
                assertEquals(1, app.auxiliary?.turn)
                app.nextAuxiliaryTurn(true)
                app.editAuxiliary("impul")
            }
            scenario.recreate()
            scenario.onActivity {
                val app = controller(it)
                assertEquals(Page.Auxiliary, app.page)
                assertEquals(2, app.auxiliary?.turn)
                assertEquals("impul", app.auxiliary?.draft)
                assertEquals(null, app.auxiliary?.correct)
            }
        }
    }
}
