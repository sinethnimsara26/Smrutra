package com.smrutra.app

import android.graphics.Rect
import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import androidx.lifecycle.ViewModelProvider
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import kotlin.system.measureNanoTime

class AuditTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test fun journeyExposesAccessibleCoursePickerAndDrawer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val automation = instrumentation.uiAutomation
        automation.serviceInfo = automation.serviceInfo.apply {
            flags = flags or android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        }
        fun find(label: String, requireSelected: Boolean = false): AccessibilityNodeInfo {
            val deadline = SystemClock.uptimeMillis() + 5000
            do {
                val roots = sequenceOf(automation.rootInActiveWindow) + automation.windows.asSequence().map { it.root }
                val node = roots.filterNotNull().filter { it.packageName == context.packageName }
                    .flatMap { it.walk() }.filter {
                        it.text?.toString()?.lineSequence()?.any { line -> line == label } == true ||
                            it.contentDescription?.toString() == label
                    }.mapNotNull { labelNode ->
                        generateSequence(labelNode) { it.parent }.firstOrNull { it.isSelected || it.isClickable }
                    }.firstOrNull { !requireSelected || it.isSelected }
                if (node != null) return node
                SystemClock.sleep(100)
            } while (SystemClock.uptimeMillis() < deadline)
            throw AssertionError("Missing accessibility action for $label (active window: ${automation.rootInActiveWindow?.packageName})")
        }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            fun select(label: String, destination: Page) {
                val deadline = SystemClock.uptimeMillis() + 5000
                do {
                    find(label).performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    instrumentation.waitForIdleSync()
                    var reached = false
                    scenario.onActivity { reached = ViewModelProvider(it)[AppController::class.java].page == destination }
                    if (reached) return
                    SystemClock.sleep(100)
                } while (SystemClock.uptimeMillis() < deadline)
                throw AssertionError("Accessibility action did not open $label")
            }
            val minimum = (48 * context.resources.displayMetrics.density).toInt()
            // Accessibility bounds include the system launch transform until the window settles.
            find("Menu")
            automation.waitForIdle(500, 5000)
            val menu = find("Menu")
            val bounds = Rect().also(menu::getBoundsInScreen)
            assertTrue("Menu touch target is at least 48 dp", bounds.height() >= minimum && bounds.width() >= minimum)
            val courseLabel = run {
                var label = ""
                scenario.onActivity { label = ViewModelProvider(it)[AppController::class.java].course.label }
                label
            }
            val pill = Rect().also(find(courseLabel)::getBoundsInScreen)
            val viewport = Rect().also { rect ->
                scenario.onActivity { activity -> activity.window.decorView.getGlobalVisibleRect(rect) }
            }
            val tolerance = (2 * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)
            assertTrue("Course pill remains centered (pill=$pill viewport=$viewport)", kotlin.math.abs(pill.centerX() - viewport.centerX()) <= tolerance)
            assertTrue("Drawer control is right of the course pill", bounds.left >= pill.right)
            fun tapControl(label: String) {
                automation.waitForIdle(500, 5000)
                val target = Rect().also(find(label)::getBoundsInScreen)
                val start = SystemClock.uptimeMillis()
                for (action in listOf(android.view.MotionEvent.ACTION_DOWN, android.view.MotionEvent.ACTION_UP)) {
                    val event = android.view.MotionEvent.obtain(start, SystemClock.uptimeMillis(), action,
                        target.exactCenterX(), target.exactCenterY(), 0)
                    try { instrumentation.sendPointerSync(event) } finally { event.recycle() }
                    SystemClock.sleep(80)
                }
            }
            val other = journeyCourses.first { it.label != courseLabel }
            for ((from, to) in listOf(courseLabel to other.label, other.label to courseLabel)) {
                tapControl(from)
                assertTrue(find(from, requireSelected = true).isSelected)
                tapControl(to)
                automation.waitForIdle(500, 5000)
                scenario.onActivity { org.junit.Assert.assertEquals(to, ViewModelProvider(it)[AppController::class.java].course.label) }
            }
            tapControl("Menu")
            automation.waitForIdle(500, 5000)
            val home = Rect().also(find("Home")::getBoundsInScreen)
            assertTrue("Drawer must leave space on the left", home.left >= viewport.width() / 6)
            assertTrue("Drawer must reach the right edge", home.right > viewport.width() * 9 / 10)
            select("Library", Page.Library)
            scenario.onActivity { ViewModelProvider(it)[AppController::class.java].navigate(Page.Today) }
            tapControl("Menu")
            select("Settings", Page.Settings)
            assertTrue(find("Study").isClickable)
        }
    }

    private fun AccessibilityNodeInfo.walk(): Sequence<AccessibilityNodeInfo> = sequence {
        yield(this@walk)
        for (index in 0 until childCount) getChild(index)?.let { yieldAll(it.walk()) }
    }

    @Test fun searchAndFilterThousandSenses() {
        val items = (1..1000).map {
            Item("i$it", "s$it", 1, "en", "word$it", "Definition $it", "[]", "noun")
        }
        val memories = mapOf("i951" to Memory("i951", 10, "{}"), "i952" to Memory("i952", 100, "{}"))
        val memberships = items.associate { it.id to if (it.id.drop(1).toInt() > 500) "second" else "first" }
        val library = Library(null, items, memories, Settings(), emptyList(), deckByItem = memberships)
        lateinit var search: LibrarySearch
        assertFalse(library.searchIndex.isInitialized())
        val indexNanos = measureNanoTime { search = library.searchIndex.value }
        assertSame(search, library.searchIndex.value)
        assertEquals(1000, search.words.size)
        assertEquals(500, search.matching("noun", "second", "All", memories, 20).size)
        assertEquals(listOf("i951"), search.matching("definition 95", "second", "Due", memories, 20).flatten().map(Item::id))
        assertEquals(listOf("i952"), search.matching("WORD95", "second", "Scheduled", memories, 20).flatten().map(Item::id))
        assertTrue(search.matching("word951", "first", "All", memories, 20).isEmpty())
        val runs = (1..50).map {
            measureNanoTime { search.matching("word$it", "second", "New", memories, 20) }
        }.sorted()
        android.util.Log.i("SmrutraAudit", "Library 1000 senses: index ${indexNanos / 1_000_000.0} ms, " +
            "query median ${runs[runs.size / 2] / 1_000_000.0} ms, p95 ${runs[47] / 1_000_000.0} ms")
    }

    @Test fun recreation() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            lateinit var original: AppController
            scenario.onActivity {
                original = ViewModelProvider(it)[AppController::class.java]
                original.start(listOf(Item("i", "s", 1, "hi", "पानी", "Water", "[]", "")))
                original.card = original.card!!.copy(answer = "पा")
            }
            scenario.recreate()
            scenario.onActivity {
                val current = ViewModelProvider(it)[AppController::class.java]
                assertSame(original, current)
                assertEquals("पा", current.card?.answer)
                assertEquals(Page.Study, current.page)
            }
        }
    }

    @Test fun compareQuestionPaths() = runBlocking {
        for (size in listOf(27, 1000, 5000)) {
            val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java).build()
            try {
                val store = Store(db)
                val entries = (1..size).joinToString(",") {
                    """{"id":"e$it","language":"en","form":"word","senses":[{"id":"s$it","meaning":"Meaning","revision":1,"item":{"id":"i$it","skill":"meaning_to_form"}}]}"""
                }
                val data = JSONObject("""{"schema_version":1,"entries":[$entries]}""")
                val preview = ImportPreview(null, data, size, 0, 0)
                val cold = measureNanoTime { store.applyImport(preview) }
                suspend fun sample(old: Boolean): Long = measureNanoTime {
                    val result = if (old) Native.question(JSONObject(db.dao().catalog()!!.payload), "i$size", true)
                    else store.question("i$size", true)
                    assertEquals("w＿＿d", result.getJSONObject("question").getString("hint"))
                }
                sample(true)
                sample(false)
                val old = List(5) { sample(true) }.sorted()[2]
                val new = List(5) { sample(false) }.sorted()[2]
                android.util.Log.i("SmrutraTiming", "items=$size applyUs=${cold/1000} beforeUs=${old/1000} afterUs=${new/1000}")
                data.getJSONArray("entries").getJSONObject(size - 1).getJSONArray("senses")
                    .getJSONObject(0).put("revision", 2).put("meaning", "Updated")
                store.applyImport(preview.copy(expectedCatalog = db.dao().catalog()!!.payload))
                assertEquals("Updated", store.question("i$size", false).getJSONObject("question").getString("meaning"))
            } finally { db.close() }
        }
    }

    @Test fun stagedPickerResultAfterProcessReplacement() = runBlocking {
        org.junit.Assume.assumeTrue(context.packageName.endsWith(".audit"))
        val store = Store(SmrutraDb.get(context))
        val demo = context.assets.open("demo.smrpack").use { it.readBytes() }
        store.applyImport(store.previewImport(demo))
        val expectedItems = store.library().items.size
        assertTrue(expectedItems >= 27)
        val app = context.applicationContext as android.app.Application
        val state = androidx.lifecycle.SavedStateHandle()
        val first = AppController(app, state)
        suspend fun waitFor(controller: AppController) {
            kotlinx.coroutines.withTimeout(10000) {
                while (controller.busy) kotlinx.coroutines.delay(25)
            }
        }
        val main = InstrumentationRegistry.getInstrumentation()
        main.runOnMainSync { first.prepareBackup() }
        waitFor(first)
        val id = state.get<String>("export")!!
        val replacement = AppController(app, androidx.lifecycle.SavedStateHandle(mapOf("export" to id)))
        val file = java.io.File(context.cacheDir, "test-$id")
        try {
            main.runOnMainSync { replacement.saveBackup(android.net.Uri.fromFile(file)) }
            waitFor(replacement)
            assertEquals(expectedItems, store.previewRestore(file.readBytes()).content.getJSONArray("entries")
                .objects().sumOf { it.getJSONArray("senses").length() })
            main.runOnMainSync { first.prepareBackup() }
            waitFor(first)
            val cancelled = state.get<String>("export")!!
            main.runOnMainSync { first.saveBackup(null) }
            waitFor(first)
            assertFalse(java.io.File(context.noBackupFilesDir, "exports/$cancelled").exists())
            main.runOnMainSync { first.prepareBackup() }
            waitFor(first)
            val failed = state.get<String>("export")!!
            // A directory cannot be opened as an output file.
            main.runOnMainSync { first.saveBackup(android.net.Uri.fromFile(context.cacheDir)) }
            waitFor(first)
            assertFalse(java.io.File(context.noBackupFilesDir, "exports/$failed").exists())
            main.runOnMainSync {
                assertTrue(first.snackbar.currentSnackbarData?.visuals?.message?.contains("could not be verified") == true)
            }
        } finally { file.delete() }
        Unit
    }
}
