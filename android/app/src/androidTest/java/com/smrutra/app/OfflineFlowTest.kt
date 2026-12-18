package com.smrutra.app

import android.Manifest
import android.content.pm.PackageManager
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.SavedStateHandle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OfflineFlowTest {
    @Test fun populatedDemoIsIdempotentAndIsolated() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertTrue(context.packageName.endsWith(".audit"))
        val personal = Store(SmrutraDb.get(context))
        val demo = Store(SmrutraDb.get(context, demo = true))
        val before = personal.library()
        val now = java.time.Instant.now().epochSecond
        demo.populateJourneyDemo(context, now)
        val seeded = demo.library()
        demo.populateJourneyDemo(context, now)
        assertEquals(54, seeded.items.size)
        assertEquals(seeded.activity.map(Event::eventId), demo.library().activity.map(Event::eventId))
        assertTrue(runCatching { personal.resetDemoProgress(context) }.isFailure)
        demo.resetDemoProgress(context)
        demo.populateJourneyDemo(context, now)
        val fresh = demo.library()
        assertEquals(seeded.items, fresh.items)
        assertEquals(seeded.settings, fresh.settings)
        assertTrue(fresh.activity.isEmpty())
        assertTrue(fresh.memories.isEmpty())
        assertTrue(SmrutraDb.get(context, demo = true).dao().journeyPlans().isEmpty())
        assertEquals(before.items, personal.library().items)
        assertEquals(before.activity.map(Event::eventId), personal.library().activity.map(Event::eventId))
        val monday = java.time.LocalDate.of(2026, 12, 14).toEpochDay()
        assertEquals((1..7).map { "cast/wardrobe/$it/lesson-support.webp" },
            (0L..6L).map { rachelWardrobePath(monday + it, "lesson", "support") })
    }
    @Test fun wardrobeAssetsDecodeOnDevice() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        if ("wardrobe" !in assets.list("cast").orEmpty()) {
            check(InstrumentationRegistry.getArguments().getString("requireWardrobe") != "true")
            return
        }
        val paths = (1..7).flatMap { day ->
            listOf("path-ready", "path-cheer", "path-wave", "path-plead",
                "lesson-think", "lesson-support", "lesson-ready", "lesson-cheer",
                "lesson-thumb", "lesson-plead", "lesson-surprise", "lesson-clap",
                "lesson-reflect", "lesson-wink", "lesson-pout", "lesson-laugh")
                .map { "cast/wardrobe/$day/$it.webp" }
        } + listOf("crop", "beach", "v-neck").flatMap { look ->
            listOf("think", "plead", "support", "cheer").map { "cast/lesson-looks/$look-$it.webp" }
        }
        val portraits = ratingLooks.flatMap { look -> ratingPoses.map { "cast/ratings/$look-$it.webp" } }
        assertEquals(30, portraits.toSet().size)
        for (day in 1..7) {
            val sheet = assets.open("cast/idle/$day.webp").use {
                checkNotNull(android.graphics.BitmapFactory.decodeStream(it))
            }
            try {
                assertEquals(1080, sheet.width)
                assertEquals(1520, sheet.height)
                assertTrue(sheet.hasAlpha())
                repeat(30) { frame ->
                    val x = frame % 6 * 180
                    val y = frame / 6 * 304
                    val pixels = IntArray(180 * 304)
                    sheet.getPixels(pixels, 0, 180, x, y, 180, 304)
                    val filled = pixels.count { android.graphics.Color.alpha(it) > 128 }
                    assertTrue("Day $day frame $frame coverage $filled", filled in 8000..41000)
                }
            } finally { sheet.recycle() }
            for ((a, b) in (if (day == 1) idleEdges + scoutEdges else idleEdges)) {
                val path = "cast/idle/$day/$a-$b.webp"
                val motion = assets.open(path).use {
                    checkNotNull(android.graphics.BitmapFactory.decodeStream(it)) { path }
                }
                try {
                    assertEquals(2700, motion.width)
                    assertEquals(304, motion.height)
                    assertTrue(motion.hasAlpha())
                    val hashes = mutableSetOf<Int>()
                    val pixels = IntArray(180 * 304)
                    repeat(15) { step ->
                        motion.getPixels(pixels, 0, 180, step * 180, 0, 180, 304)
                        assertTrue(path, pixels.count { android.graphics.Color.alpha(it) > 128 } in 6500..44000)
                        hashes.add(pixels.contentHashCode())
                    }
                    assertEquals(path, 15, hashes.size)
                } finally { motion.recycle() }
            }
        }
        val lessonStrips = ((0..4) + (6..13)).map { "v$it" } +
            looks.flatMap { look -> ratingPoses.filter { it != "ready" }.map { "$look-$it" } }
        assertEquals(73, lessonStrips.size)
        lessonStrips.forEach { key ->
            val strip = assets.open("cast/bridges/$key.webp").use {
                checkNotNull(android.graphics.BitmapFactory.decodeStream(it))
            }
            try {
                val count = if (key.substringAfterLast('-') !in setOf("again","good","easy")) 15
                    else if (key.startsWith("day")) 21 else 31
                assertEquals(count*256, strip.width)
                assertEquals(256, strip.height)
                assertTrue(strip.hasAlpha())
                val pixels = IntArray(256 * 256)
                val hashes = (0 until count).map { frame ->
                    strip.getPixels(pixels, 0, 256, frame * 256, 0, 256, 256)
                    assertTrue(key, pixels.count { android.graphics.Color.alpha(it) > 128 } in 8000..62000)
                    pixels.contentHashCode()
                }
                assertEquals(key, count, hashes.distinct().size)
            } finally { strip.recycle() }
        }
        val victory = assets.open("cast/motion/victory.webp").use {
            checkNotNull(android.graphics.BitmapFactory.decodeStream(it))
        }
        try {
            assertEquals(864, victory.width)
            assertEquals(576, victory.height)
            assertTrue(victory.hasAlpha())
            repeat(6) { frame ->
                val x = frame % 3 * 288
                val y = frame / 3 * 288
                assertEquals(0, android.graphics.Color.alpha(victory.getPixel(x, y)))
                assertTrue(android.graphics.Color.alpha(victory.getPixel(x + 144, y + 144)) > 0)
            }
        } finally {
            victory.recycle()
        }
        val settle = assets.open("cast/motion/settle.webp").use {
            checkNotNull(android.graphics.BitmapFactory.decodeStream(it))
        }
        try {
            assertEquals(864, settle.width)
            assertEquals(864, settle.height)
            for (i in 0..8) {
                val x = i % 3 * 288
                val y = i / 3 * 288
                assertEquals(0, android.graphics.Color.alpha(settle.getPixel(x, y)))
                assertEquals(255, android.graphics.Color.alpha(settle.getPixel(x + 144, y + 144)))
            }
        } finally {
            settle.recycle()
        }
        assertEquals(124, paths.toSet().size)
        val timings = (paths + portraits).map { path ->
            val start = System.nanoTime()
            val image = assets.open(path).use { checkNotNull(android.graphics.BitmapFactory.decodeStream(it)) { path } }
            val elapsed = System.nanoTime() - start
            try {
                assertTrue(path, image.hasAlpha() && image.width >= 128 && image.height >= 128)
                assertEquals(path, 0, android.graphics.Color.alpha(image.getPixel(0, 0)))
            } finally {
                image.recycle()
            }
            elapsed
        }.sorted()
        android.util.Log.i("WardrobeAudit", "n=${timings.size} decodeNs median=${timings[timings.size / 2]} p95=${timings[(timings.size * 95 - 1) / 100]}")
    }

    @Test fun seedJourneyVisualFixture() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        if (InstrumentationRegistry.getArguments().getString("seedJourneyVisualFixture") != "true") return@runBlocking
        check(context.packageName == "com.smrutra.app.audit")
        val store = Store(SmrutraDb.get(context))
        listOf("demo.smrpack", "learning-demo.smrpack", "recognition-demo.smrpack").forEach { name ->
            val data = context.assets.open(name).use { it.readBytes() }
            store.applyImport(store.previewImport(data))
        }
        val now = java.time.Instant.now().epochSecond
        val english = journeyCourses.first()
        val hindi = journeyCourses.single { it.id == "hi" }
        store.settings(Settings(dailyGoal = 3).withWorkload(hindi, 2))
        val earliest = now - 9 * 86_400
        val original = checkNotNull(store.planDailyRecall(english, earliest))
        val items = store.library().items.associateBy(Item::id)
        original.slots.forEach { slot ->
            val item = items.getValue(slot.itemId)
            store.review(item.id, item.revision, UUID.randomUUID().toString(), item.form, false, false, "good",
                earliest, localDay(earliest), journeySlot = slot)
        }
        val week = InstrumentationRegistry.getArguments().getString("fullWeek") == "true"
        val offsets = if (week) (7 downTo 0).toList() else listOf(7, 4, 1, 0)
        for (offset in offsets) {
            val timestamp = now - offset * 86_400
            store.recallPath(english, timestamp)
            store.recallPath(hindi, timestamp)
        }
        if (InstrumentationRegistry.getArguments().getString("completeHindiToday") == "true") {
            val today = checkNotNull(store.planDailyRecall(hindi, now))
            today.slots.filterNot(JourneySlot::resolved).forEach { slot ->
                val item = items.getValue(slot.itemId)
                store.review(item.id, item.revision, UUID.randomUUID().toString(), item.form, false, false,
                    "good", now, localDay(now), journeySlot = slot)
            }
            assertEquals(today.plan.plannedTotal, store.planDailyRecall(hindi, now)?.resolved)
        }
    }

    @Test fun auxiliaryLessonRestoresIntoFreshController() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val application = context.applicationContext as android.app.Application
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val phase = InstrumentationRegistry.getArguments().getString("coldRecoveryPhase")
        if (phase != null) assertTrue(instrumentation.targetContext.packageName.endsWith(".audit"))
        val store = Store(SmrutraDb.get(context))
        if (phase != "restore") {
            val pack = context.assets.open("learning-demo.smrpack").use { it.readBytes() }
            store.applyImport(store.previewImport(pack))
        }
        withContext(Dispatchers.Main) {
            val saved = SavedStateHandle()
            val first = AppController(application, saved)
            first.openLibrary()
            if (phase == "restore") {
                assertContextDraft(first)
                return@withContext
            }
            first.chooseCourse(journeyCourses.first())
            first.refreshRecallPath(journeyCourses.first(), first.now)
            val plan = first.recallPath.first { it.plan.activity == "Context" && it.resolved == 0 }
            first.startJourney(plan)
            first.nextAuxiliaryTurn(skip = true)
            first.editAuxiliary("partial draft")
            assertNotNull(saved.get<String>("journeyLesson"))
            if (phase == "write") {
                // A synchronous preference edit waits for the earlier asynchronous draft write.
                assertTrue(context.getSharedPreferences("journey", android.content.Context.MODE_PRIVATE)
                    .edit().putBoolean("auditDraftWritten", true).commit())
                return@withContext
            }
            val restored = AppController(application, SavedStateHandle())
            restored.openLibrary()
            assertContextDraft(restored)
            assertEquals(plan.plan.id, restored.auxiliary?.journeySlot?.planId)
            assertEquals(first.auxiliary?.turn, restored.auxiliary?.turn)
        }
    }

    private fun assertContextDraft(controller: AppController) {
        assertEquals(Page.Auxiliary, controller.page)
        val session = checkNotNull(controller.auxiliary)
        assertNotNull(session.journeySlot)
        assertEquals("partial draft", session.draft)
        assertEquals(session.turns?.length() ?: 0, session.turn)
    }

    @Test fun recognitionKeepsOriginalChoiceOrderThroughRestoreAndReplay() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java).build()
        try {
            val store = Store(db)
            val pack = context.assets.open("recognition-demo.smrpack").use { it.readBytes() }
            store.applyImport(store.previewImport(pack))
            val course = journeyCourses.first()
            val now = 86_401L
            val day = localDay(now)
            val plan = store.recallPath(course, now).single { it.plan.mode == "Recognition" }
            val items = store.library().items.associateBy(Item::id)
            assertEquals(4, plan.slots.size)
            val recognitionSlot = plan.slots.first()
            val target = items.getValue(recognitionSlot.itemId)
            val invalidRecall = runCatching {
                store.review(target.id, target.revision, UUID.randomUUID().toString(), target.form,
                    false, false, "good", now, day, journeySlot = recognitionSlot)
            }
            assertTrue(invalidRecall.exceptionOrNull() is IllegalStateException)
            plan.slots.forEach { slot ->
                val choices = checkNotNull(slot.recognitionChoices)
                val meaning = items.getValue(slot.itemId).meaning
                assertEquals(3, choices.toSet().size)
                assertTrue(meaning in choices)
                val selected = if (slot.ordinal == 0) choices.first { it != meaning } else meaning
                assertEquals(slot.ordinal != 0, store.recognizeMeaning(plan.plan.id, slot.ordinal, selected, day))
            }
            store.applyRestore(store.previewRestore(store.export()))
            val restored = store.recallPath(course, now).single { it.plan.id == plan.plan.id }
            assertEquals(plan.slots.map { it.recognitionChoices }, restored.slots.map { it.recognitionChoices })
            assertEquals(listOf(false, true, true, true), restored.slots.map(JourneySlot::recognized))
            val replay = store.openReplay(plan.plan.id, now)
            assertEquals(plan.slots.map { it.recognitionChoices }, replay.slots.map { it.recognitionChoices })
            assertEquals(0, replay.resolved)
            assertTrue(store.library().activity.isEmpty())
            assertTrue(store.library().memories.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun authoredContextCompletesWithoutARecallEvent() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java).build()
        try {
            val store = Store(db)
            val pack = context.assets.open("learning-demo.smrpack").use { it.readBytes() }
            store.applyImport(store.previewImport(pack))
            val now = 86_401L
            val english = journeyCourses.first()
            val plan = store.recallPath(english, now).single { it.plan.activity == "Context" }
            val slot = plan.slots.single()
            val snapshot = store.library()
            val item = snapshot.items.single { it.id == slot.itemId }
            val exercise = checkNotNull(snapshot.contextExercise(item)).second
            val answer = if (exercise.getString("type") == "cloze") exercise.getJSONArray("answers").getString(0)
                else exercise.getJSONArray("choices").getJSONObject(exercise.getInt("correct")).getString("text")
            assertTrue(store.completeContext(slot, exercise.getString("id"), answer, localDay(now)))
            val replay = store.openReplay(plan.plan.id, now)
            assertEquals(replay.plan.id, store.openReplay(plan.plan.id, now).plan.id)
            val repeated = replay.slots.single()
            assertEquals(slot.itemRevision, repeated.itemRevision)
            assertFalse(repeated.resolved)
            assertFalse(store.completeContext(repeated, exercise.getString("id"), "zz-invalid", localDay(now)))
            val extra = store.extraJourneyPath(plan.plan, english, now).single()
            assertEquals(plan.plan.plannedTotal, extra.plan.plannedTotal)
            assertNotEquals(slot.itemId, extra.slots.single().itemId)
            assertEquals(extra.plan.id, store.extraJourneyPath(plan.plan, english, now).single().plan.id)
            store.applyRestore(store.previewRestore(store.export()))
            val restored = store.recallPath(english, now).single { it.plan.id == plan.plan.id }
            assertEquals(true, restored.slots.single().recognized)
            assertEquals(extra, store.extraJourneyPath(plan.plan, english, now).single())
            assertFalse(store.openReplay(plan.plan.id, now).slots.single().resolved)
            assertTrue(store.library().activity.isEmpty())
            assertTrue(store.library().memories.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun meaningRatingSurvivesBackupWithoutPrimaryReview() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java).build()
        try {
            val store = Store(db)
            val pack = context.assets.open("demo.smrpack").use { it.readBytes() }
            store.applyImport(store.previewImport(pack))
            val english = journeyCourses.first()
            val hindi = journeyCourses.single { it.id == "hi" }
            store.settings(Settings(dailyGoal = 5).withWorkload(english, 4))
            val now = 86_401L
            val plan = store.recallPath(english, now).single { it.plan.activity == "MeaningRating" }
            val revealed = JourneyCheckpoint(plan.plan.id, 0, UUID.randomUUID().toString(),
                "", "", 0, true, false)
            store.saveJourneyCheckpoint(revealed)
            store.applyRestore(store.previewRestore(store.export()))
            assertEquals(revealed, store.journeyCheckpoint(plan.plan.id))
            val ratings = listOf("Again", "Hard", "Good", "Easy")
            assertEquals(ratings.size, plan.slots.size)
            ratings.forEachIndexed { ordinal, rating ->
                store.rateMeaning(plan.plan.id, ordinal, rating, localDay(now))
            }
            val backup = store.previewRestore(store.export())
            store.applyRestore(backup)
            val restoredPlan = store.recallPath(english, now).single { it.plan.id == plan.plan.id }
            assertEquals(ratings, restoredPlan.slots.map(JourneySlot::selfRating))
            assertEquals(ratings.size, restoredPlan.completedThatDay)
            assertEquals(revealed, store.journeyCheckpoint(plan.plan.id))
            assertEquals(4, store.library().settings.workload(english))
            assertEquals(5, store.library().settings.workload(hindi))
            store.clearMeaningCheckpoint(plan.plan.id)
            assertNull(store.journeyCheckpoint(plan.plan.id))
            assertTrue(store.library().activity.isEmpty())
            assertTrue(store.library().memories.isEmpty())
        } finally {
            db.close()
        }
    }

    @Test fun journeyRecallResolvesCarriedAliasesExactlyOnce() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java).build()
        try {
            val store = Store(db)
            val pack = context.assets.open("demo.smrpack").use { it.readBytes() }
            store.applyImport(store.previewImport(pack))
            val english = journeyCourses.first { it.id == "en" }
            val hindi = journeyCourses.first { it.id == "hi" }
            val original = checkNotNull(store.planDailyRecall(english, 86_399, 0))
            assertEquals(original, store.planDailyRecall(english, 86_399, 0))
            store.settings(Settings(dailyGoal = 1))
            val today = checkNotNull(store.planDailyRecall(english, 86_401, 1))
            val slot = today.slots.single()
            assertEquals(original.slots.first().occurrence, slot.occurrence)
            val item = store.library().items.single { it.id == slot.itemId }
            assertTrue(english.includes(item.language))
            assertNotEquals(slot.itemId, store.planDailyRecall(hindi, 86_401, 1)?.slots?.single()?.itemId)
            val submitted = coroutineScope {
                List(2) {
                    async(Dispatchers.Default) {
                        store.review(item.id, item.revision, "journey-one", item.form, false, false, "good",
                            86_401, 1, journeySlot = slot)
                    }
                }.awaitAll()
            }
            assertEquals(submitted[0].toString(), submitted[1].toString())
            val staleAlias = original.slots.first()
            val duplicate = runCatching {
                store.review(item.id, item.revision, "journey-other-id", item.form, false, false, "good",
                    86_401, 1, journeySlot = staleAlias)
            }
            assertTrue(duplicate.exceptionOrNull() is IllegalStateException)
            val history = checkNotNull(store.planDailyRecall(english, 86_401, 0))
            val active = checkNotNull(store.planDailyRecall(english, 86_401, 1))
            assertEquals(original.plan.plannedTotal, history.plan.plannedTotal)
            assertEquals(1, history.resolved)
            assertEquals(0, history.completedThatDay)
            assertEquals(1, active.completedThatDay)
            assertEquals(1, store.library().activity.size)
            val extra = store.extraJourneyPath(active.plan, english, 86_401).single()
            assertEquals(1, extra.plan.plannedTotal)
            assertNotEquals(slot.itemId, extra.slots.single().itemId)
            assertEquals(listOf(extra), store.extraJourneyPath(active.plan, english, 86_401))
            val draft = JourneyCheckpoint(extra.plan.id, 0, UUID.randomUUID().toString(), "", "a", 1, false, false)
            store.saveJourneyCheckpoint(draft)
            val resume = store.previewRestore(store.export())
            store.applyRestore(resume)
            assertEquals(draft, store.journeyCheckpoint(extra.plan.id))
            val replay = store.openReplay(active.plan.id, 86_401)
            val repeated = replay.slots.single()
            val beforeReplay = store.library().memories
            store.review(item.id, item.revision, "journey-replay", item.form, false, false, "good",
                86_401, 1, rehearsal = true, journeySlot = repeated)
            assertEquals(beforeReplay, store.library().memories)
            assertEquals(active, store.planDailyRecall(english, 86_401, 1))
            val snapshot = store.previewRestore(store.export())
            assertEquals(5, snapshot.journey.size)
            assertEquals(1, snapshot.journey.single { it.plan.id == replay.plan.id }.resolved)
            store.applyRestore(snapshot)
            assertEquals(history, store.planDailyRecall(english, 86_401, 0))
            assertEquals(active, store.planDailyRecall(english, 86_401, 1))
            assertEquals(listOf(extra.copy(checkpoint = draft)), store.extraJourneyPath(active.plan, english, 86_401))
            val extraSlot = extra.slots.single()
            val extraItem = store.library().items.single { it.id == extraSlot.itemId }
            store.review(extraItem.id, extraItem.revision, "journey-extra", extraItem.form, false, false, "good",
                86_402, 1, journeySlot = extraSlot)
            val extraMemory = checkNotNull(store.library().memories[extraItem.id])
            assertTrue(extraMemory.due > 86_402)
            store.applyRestore(store.previewRestore(store.export()))
            val restoredMemory = checkNotNull(store.library().memories[extraItem.id])
            assertEquals(extraMemory.due, restoredMemory.due)
            val savedSchedule = org.json.JSONObject(extraMemory.payload)
            val restoredSchedule = org.json.JSONObject(restoredMemory.payload)
            assertEquals(savedSchedule.keys().asSequence().toSet(), restoredSchedule.keys().asSequence().toSet())
            savedSchedule.keys().forEach { field ->
                assertEquals(field, savedSchedule.get(field).toString(), restoredSchedule.get(field).toString())
            }
            val restoredExtra = checkNotNull(store.journeySnapshot(extra.plan.id))
            assertEquals("journey-extra", restoredExtra.slots.single().completionEventId)
            assertNull(restoredExtra.checkpoint)
            assertEquals(active, store.planDailyRecall(english, 86_402, 1))
            val later = 86_400L * 9 + 1
            val afterGap = store.recallPath(english, later).filter { it.plan.activity == "Recall" }
            assertEquals(listOf(0L, 1L, 9L), afterGap.map { it.plan.day })
            assertEquals(active, store.planDailyRecall(english, 86_401, 1))
            assertEquals(afterGap, store.recallPath(english, 86_401).filter { it.plan.activity == "Recall" })
        } finally {
            db.close()
        }
    }

    @Test fun legacyRoomSchemaMigratesDeterministically() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val schema = instrumentation.context.assets.open("com.smrutra.app.SmrutraDb/1.json")
            .bufferedReader().use { org.json.JSONObject(it.readText()).getJSONObject("database") }
        val name = "migration-${UUID.randomUUID()}.db"
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(file, null).use { old ->
            schema.getJSONArray("entities").objects().forEach { entity ->
                val table = entity.getString("tableName")
                old.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                entity.optJSONArray("indices")?.objects().orEmpty().forEach {
                    old.execSQL(it.getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            old.version = 1
            for ((id, language) in listOf("first" to "en", "second" to "en", "third" to "hi")) {
                old.execSQL("INSERT INTO Item VALUES (?, ?, 1, ?, ?, 'Meaning', '[]', '')",
                    arrayOf(id, "sense-$id", language, id))
            }
            old.execSQL("INSERT INTO Memory VALUES ('first', 99, '{}')")
        }
        val db = Room.databaseBuilder(context, SmrutraDb::class.java, name)
            .addMigrations(SmrutraDb.DECK_MIGRATION, SmrutraDb.JOURNEY_MIGRATION, SmrutraDb.CHECKPOINT_MIGRATION, SmrutraDb.RATING_MIGRATION, SmrutraDb.RECOGNITION_MIGRATION, SmrutraDb.RECOGNITION_CHOICES_MIGRATION, SmrutraDb.WORKLOAD_MIGRATION).build()
        try {
            val library = Store(db).library()
            assertEquals(listOf("English", "Hindi"), library.decks.map(Deck::name))
            assertEquals(library.deckByItem["first"], library.deckByItem["second"])
            assertNotEquals(library.deckByItem["first"], library.deckByItem["third"])
            assertEquals(99L, library.memories.getValue("first").due)
            assertEquals(listOf("first"), library.due(100, library.deckByItem["first"]).map(Item::id))
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }

    @Test fun namedDecksKeepReviewHistoryThroughMoveRenameAndRestore() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = Room.inMemoryDatabaseBuilder(context, SmrutraDb::class.java).build()
        try {
            val store = Store(db)
            suspend fun import(asset: String, deck: String) {
                val bytes = context.assets.open(asset).use { it.readBytes() }
                store.applyImport(store.previewImport(bytes), ImportDeck.Named(deck))
            }
            import("demo.smrpack", "Everyday")
            import("learning-demo.smrpack", "Academic")
            val library = store.library()
            val everyday = library.decks.single { it.name == "Everyday" }.id
            val academic = library.decks.single { it.name == "Academic" }.id
            val item = "item-bank-finance"
            assertEquals(everyday, library.deckByItem[item])
            assertTrue(library.newItems(everyday).map(Item::id).intersect(
                library.newItems(academic).map(Item::id).toSet()).isEmpty())
            val reviewed = store.review(item, 1, "deck-review", "bank", false, false, "good", 86_399, 0)
            val due = reviewed.getJSONObject("schedule").getLong("due_utc_seconds")
            assertEquals(listOf(item), store.library().due(due, everyday).map(Item::id))
            assertTrue(store.library().due(due, academic).isEmpty())
            store.moveItem(item, academic)
            store.renameDeck(academic, "Academic English")
            import("learning-demo.smrpack", "Unused")
            val before = store.library()
            assertEquals(2, before.decks.size)
            assertEquals(listOf(item), before.due(due, academic).map(Item::id))
            val backup = store.export()
            store.moveItem(item, everyday)
            store.applyRestore(store.previewRestore(backup))
            val after = store.library()
            assertEquals(before.decks, after.decks)
            assertEquals(before.deckByItem, after.deckByItem)
            assertEquals(before.memories.getValue(item).due, after.memories.getValue(item).due)
            assertEquals(listOf("deck-review"), after.activity.map(Event::eventId))
            val rehearsal = store.review(item, 1, "deck-rehearsal", "bank", false, false, "good",
                due + 1, 5, rehearsal = true)
            assertTrue(rehearsal.isNull("schedule"))
            val practiced = store.library()
            assertEquals(due, practiced.memories.getValue(item).due)
            assertEquals(0, practiced.done(5))
            assertEquals(1, practiced.done(0))
            assertEquals(after.xp(), practiced.xp())
        } finally {
            db.close()
        }
    }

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
            assertTrue(hindi.isNull("letter_clues"))
            val bankClues = store.question(item, true).getJSONArray("letter_clues")
            assertEquals("b＿＿k", bankClues.getString(0))
            assertEquals("ba＿k", bankClues.getString(1))
            val completed = completeLetterClue(bankClues.getString(0), "an")
            assertEquals("bank", completed)
            assertTrue(store.question(item, false, completed).getJSONObject("feedback").getBoolean("correct"))
            assertTrue(store.question(item, false).isNull("feedback"))

            val hinted = store.review(item, 1, "evt-assisted", "bank", true, false, "easy", start - 1, 0)
            assertTrue(hinted.isNull("schedule"))
            val afterHint = store.library()
            assertFalse(afterHint.memories.containsKey(item))
            assertFalse(afterHint.newItems().any { it.id == item })
            assertTrue(afterHint.unscheduledItems().any { it.id == item })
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
            val lapsedState = lapse.getJSONObject("schedule")
            // Host reference from direct FSRS-RS 7.0.0 next_states calls.
            assertEquals(1.1839249, lapsedState.getDouble("stability"), 1e-6)
            assertEquals(0.0009657634, lapsedState.getDouble("interval_days"), 1e-8)
            assertEquals(8.931111, lapsedState.getDouble("difficulty"), 1e-5)
            val recovered = store.review(item, 1, "evt-recovered", "bank", false, false, "good", start + 602, 1)
                .getJSONObject("schedule")
            assertEquals(1.1839796, recovered.getDouble("stability"), 1e-6)
            assertEquals(0.0010081934, recovered.getDouble("interval_days"), 1e-8)
            assertEquals(8.844101, recovered.getDouble("difficulty"), 1e-5)
            assertEquals(4, store.library().activity.size)
            assertEquals(20, store.library().xp())

            val replacement = store.previewRestore(store.export())
            assertEquals(4, replacement.events.size)
            store.applyRestore(replacement)
            assertEquals(4, store.library().activity.size)
            assertEquals(recovered.getLong("due_utc_seconds"), store.library().memories.getValue(item).due)
            try {
                store.review(item, 1, "bad-clock", "bank", false, false, "good", start + 599, 1)
                fail("a backwards device clock should fail without writing an event")
            } catch (_: IllegalArgumentException) {
                assertEquals(4, store.library().activity.size)
            }
            try {
                store.previewImport(demo.copyOf(demo.size - 9))
                fail("a truncated archive should fail preview")
            } catch (_: IllegalStateException) {
                assertEquals(27, store.library().items.size)
                assertEquals(4, store.library().activity.size)
            }
        } finally {
            db.close()
            context.deleteDatabase(name)
        }
    }
}
