package com.smrutra.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OfflineFlowTest {
    @Test fun nativeArm64ReviewRoomRestartAndBackup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        @Suppress("DEPRECATION")
        val permissions = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
        assertFalse(permissions.requestedPermissions.orEmpty().contains(Manifest.permission.INTERNET))
        val name = "instrumented-${UUID.randomUUID()}.db"
        val demo = context.assets.open("demo.smrpack").use { it.readBytes() }
        val start = 86_399L
        val item = "item-bank-finance"
        var db = Room.databaseBuilder(context, SmrutraDb::class.java, name).build()
        try {
            var store = Store(db)
            val preview = store.previewImport(demo)
            assertEquals(27, preview.added)
            store.applyImport(preview)
            assertEquals(0, store.previewImport(demo).added)
            assertEquals(27, store.previewImport(demo).unchanged)
            val hindi = store.question("item-capacity-ability", true)
            assertEquals("क्ष＿＿", hindi.getJSONObject("question").getString("hint"))
            assertTrue(store.question(item, false).isNull("feedback"))

            val hinted = store.review(item, 1, "evt-assisted", "bank", true, false, "easy", start - 1, 0)
            assertTrue(hinted.isNull("schedule"))
            assertFalse(store.library().memories.containsKey(item))
            val first = store.review(item, 1, "evt-first", "bank", false, false, "good", start, 0)
                .getJSONObject("schedule")
            assertEquals("FSRS-7", first.getString("model"))
            assertEquals(4.7777247, first.getDouble("interval_days"), 1e-6)
            assertEquals(3.13768, first.getDouble("stability_fast"), 1e-6)
            assertFalse(store.library().memories.containsKey("item-bank-river"))
            assertEquals(10, store.library().xp())
            store.review(item, 1, "evt-first", "bank", false, false, "good", start, 0)
            assertEquals(2, store.library().activity.size)

            db.close()
            db = Room.databaseBuilder(context, SmrutraDb::class.java, name).build()
            store = Store(db)
            assertEquals(first.getLong("due_utc_seconds"), store.library().memories.getValue(item).due)
            val lapse = store.review(item, 1, "evt-lapse", "shore", false, false, "easy", start + 2, 1)
            assertEquals("again", lapse.getString("rating"))
            assertEquals(start + 602, lapse.getJSONObject("schedule").getLong("due_utc_seconds"))
            assertNotEquals(first.getDouble("stability"), lapse.getJSONObject("schedule").getDouble("stability"), 1e-5)
            assertEquals(3, store.library().activity.size)
            assertEquals(10, store.library().xp())

            val replacement = store.previewRestore(store.export())
            assertEquals(3, replacement.events.size)
            store.applyRestore(replacement)
            assertEquals(3, store.library().activity.size)
            assertEquals(start + 602, store.library().memories.getValue(item).due)
            try {
                store.previewImport(demo.copyOf(demo.size - 9))
                fail("a truncated archive should fail preview")
            } catch (_: IllegalStateException) {
                assertEquals(27, store.library().items.size)
                assertEquals(3, store.library().activity.size)
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
