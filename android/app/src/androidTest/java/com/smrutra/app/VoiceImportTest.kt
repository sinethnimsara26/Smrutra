package com.smrutra.app

import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class VoiceImportTest {
    @Test fun realAvaSidecar() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        check(context.packageName.endsWith(".audit"))
        val file = File(context.filesDir, "Ava.sma")
        org.junit.Assume.assumeTrue(file.exists() || InstrumentationRegistry.getArguments().getString("requireAva") == "true")
        val bytes = file.readBytes()
        val personal = Store(SmrutraDb.get(context))
        val before = personal.library()
        val db = SmrutraDb.get(context, demo = true)
        val demo = Store(db)
        val now = java.time.Instant.now().epochSecond
        demo.populateJourneyDemo(context, now)
        val seeded = demo.library()
        val plans = db.dao().allJourneySlots()
        val pack = VoicePack(File(context.noBackupFilesDir,"demo-ava"))
        val clips = pack.install(bytes, seeded.items)
        assertEquals(108, clips.size)
        assertEquals(clips, pack.install(bytes, seeded.items))
        assertEquals(plans, db.dao().allJourneySlots())
        assertEquals(seeded.activity.map(Event::eventId), demo.library().activity.map(Event::eventId))
        assertEquals(seeded.memories, demo.library().memories)
        assertEquals(36, seeded.items.count { i -> clips.count { it.fits(i) } == 3 })
        assertTrue(seeded.items.filter { it.language == "hi" }.none { i -> clips.any { it.fits(i) } })
        val stale = seeded.items.map { it.copy(meaning = "edited") }
        assertTrue(runCatching { pack.install(bytes, stale) }.isFailure)
        val broken = bytes.clone()
        broken[broken.size-100] = (broken[broken.size-100].toInt() xor 1).toByte()
        assertTrue(runCatching { pack.install(broken, seeded.items) }.isFailure)
        assertTrue(runCatching { pack.install(bytes.copyOf(200), seeded.items) }.isFailure)
        assertEquals(clips, pack.load())
        val backup = demo.export()
        assertTrue(backup.size < bytes.size)
        demo.applyRestore(demo.previewRestore(backup))
        assertEquals(seeded.activity.map(Event::eventId), demo.library().activity.map(Event::eventId))
        assertEquals(clips, pack.load())
        demo.resetDemoProgress(context)
        demo.populateJourneyDemo(context, now)
        assertEquals(clips, pack.load())
        assertEquals(before.items, personal.library().items)
        clips.first().file.delete()
        assertTrue(pack.load().size < 108)
        assertEquals(clips, pack.install(bytes, seeded.items))
        Unit
    }
}
