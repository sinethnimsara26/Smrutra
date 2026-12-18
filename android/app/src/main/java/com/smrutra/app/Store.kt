package com.smrutra.app

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.withTransaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.util.Locale
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

@Entity
internal data class Catalog(@PrimaryKey val key: Int = 0, val payload: String)

@Entity
internal data class Item(
    @PrimaryKey val id: String,
    val senseId: String,
    val revision: Long,
    val language: String,
    val form: String,
    val meaning: String,
    val examples: String,
    val partOfSpeech: String,
)

@Entity
internal data class Deck(@PrimaryKey val id: String, val name: String)

@Entity(indices = [Index("deckId")])
internal data class DeckMembership(@PrimaryKey val itemId: String, val deckId: String)

internal sealed interface ImportDeck {
    data object LanguageDefaults : ImportDeck
    data class Existing(val id: String) : ImportDeck
    data class Named(val name: String) : ImportDeck
}

private fun defaultDeck(language: String): Deck {
    val locale = Locale.forLanguageTag(language)
    return Deck(
        UUID.nameUUIDFromBytes("smrutra:deck:language:$language".toByteArray(Charsets.UTF_8)).toString(),
        locale.getDisplayName(Locale.ENGLISH).ifBlank { language },
    )
}

private fun validDeckName(input: String): String = input.trim().also {
    require(it.isNotEmpty() && it.codePointCount(0, it.length) <= 60 && it.none(Char::isISOControl)) {
        "Enter a deck name between 1 and 60 characters."
    }
}

@Entity
internal data class Memory(@PrimaryKey val itemId: String, val due: Long, val payload: String)

@Entity(indices = [Index(value = ["eventId"], unique = true), Index(value = ["itemId"])])
internal data class Event(
    @PrimaryKey(autoGenerate = true) val ordinal: Long = 0,
    val eventId: String,
    val itemId: String,
    val utc: Long,
    val day: Long,
    val earned: Boolean,
    val payload: String,
)

@Entity
internal data class Settings(
    @PrimaryKey val key: Int = 0,
    val dailyGoal: Int = 5,
    val reducedMotion: Boolean = false,
    val haptics: Boolean = true,
    val courseGoalsJson: String? = null,
) {
    fun workload(course: JourneyCourse): Int =
        courseGoalsJson?.let { JSONObject(it).optInt(course.id, dailyGoal) } ?: dailyGoal

    fun withWorkload(course: JourneyCourse, value: Int): Settings {
        require(value in 1..30)
        return copy(courseGoalsJson = JSONObject(courseGoalsJson ?: "{}").put(course.id, value).toString())
    }

    fun toJson() = JSONObject().put("daily_goal", dailyGoal)
        .put("reduced_motion", reducedMotion).put("haptics", haptics)
        .apply { courseGoalsJson?.let { put("course_workloads", JSONObject(it)) } }

    companion object {
        fun fromJson(json: JSONObject): Settings {
            require(json.keys().asSequence().filterNot { it == "course_workloads" }.toSet() ==
                setOf("daily_goal", "reduced_motion", "haptics")) {
                "Unsupported backup settings."
            }
            val goal = json.get("daily_goal")
            val motion = json.get("reduced_motion")
            val haptics = json.get("haptics")
            require(goal is Int && goal in 1..30 && motion is Boolean && haptics is Boolean) {
                "Invalid backup settings."
            }
            val workloads = if (json.has("course_workloads")) json.getJSONObject("course_workloads") else null
            require(workloads == null || workloads.keys().asSequence().all { key ->
                journeyCourses.any { it.id == key } && (workloads.get(key) as? Int) in 1..30
            }) { "Invalid course workloads." }
            return Settings(dailyGoal = goal, reducedMotion = motion, haptics = haptics,
                courseGoalsJson = workloads?.toString())
        }
    }
}

@Dao
internal interface SmrutraDao {
    @Query("SELECT * FROM JourneyPlan WHERE courseId = :course AND day = :day AND activity = :activity")
    suspend fun journeyPlan(course: String, day: Long, activity: String): JourneyPlan?
    @Query("SELECT * FROM JourneyPlan WHERE id = :id") suspend fun journeyPlanById(id: String): JourneyPlan?
    @Query("SELECT * FROM JourneySlot WHERE planId = :planId ORDER BY ordinal")
    suspend fun journeySlots(planId: String): List<JourneySlot>
    @Query("SELECT * FROM JourneySlot WHERE planId = :planId AND ordinal = :ordinal")
    suspend fun journeySlot(planId: String, ordinal: Int): JourneySlot?
    @Query("SELECT * FROM Item WHERE id = :id AND revision = :revision")
    suspend fun currentItem(id: String, revision: Long): Item?
    @Query("SELECT * FROM JourneyPlan WHERE courseId = :course AND activity IN (:modes) ORDER BY day")
    suspend fun coursePlans(course: String, modes: List<String>): List<JourneyPlan>
    @Query("SELECT s.* FROM JourneySlot s JOIN JourneyPlan p ON p.id = s.planId " +
        "WHERE p.courseId = :course AND p.activity IN (:modes) ORDER BY s.planId, s.ordinal")
    suspend fun courseSlots(course: String, modes: List<String>): List<JourneySlot>
    @Query("SELECT c.* FROM JourneyCheckpoint c JOIN JourneyPlan p ON p.id = c.planId " +
        "WHERE p.courseId = :course AND p.activity IN (:modes)")
    suspend fun courseCheckpoints(course: String, modes: List<String>): List<JourneyCheckpoint>
    @Insert suspend fun addJourneyPlan(plan: JourneyPlan)
    @Insert suspend fun addJourneySlots(slots: List<JourneySlot>)
    @Query("SELECT * FROM JourneyPlan ORDER BY day, courseId, activity, id")
    suspend fun journeyPlans(): List<JourneyPlan>
    @Query("SELECT * FROM JourneySlot ORDER BY planId, ordinal")
    suspend fun allJourneySlots(): List<JourneySlot>
    @Query("DELETE FROM JourneyPlan") suspend fun clearJourneyPlans()
    @Query("SELECT * FROM JourneyCheckpoint") suspend fun journeyCheckpoints(): List<JourneyCheckpoint>
    @Query("SELECT * FROM JourneyCheckpoint WHERE planId = :id") suspend fun journeyCheckpoint(id: String): JourneyCheckpoint?
    @Upsert suspend fun put(checkpoint: JourneyCheckpoint)
    @Query("DELETE FROM JourneyCheckpoint WHERE planId = :id AND eventId = :event")
    suspend fun clearJourneyCheckpoint(id: String, event: String)
    @Query("DELETE FROM JourneyCheckpoint WHERE EXISTS (SELECT 1 FROM JourneySlot WHERE JourneySlot.planId = JourneyCheckpoint.planId AND JourneySlot.ordinal = JourneyCheckpoint.ordinal AND JourneySlot.completionEventId IS NOT NULL)")
    suspend fun clearResolvedJourneyCheckpoints()
    @Query("UPDATE JourneySlot SET completionEventId = :event, completionDay = :day WHERE itemId = :item AND itemRevision = :revision AND generation IS :generation AND completionEventId IS NULL AND planId IN (SELECT id FROM JourneyPlan WHERE day <= :day AND (activity = 'Recall' OR activity LIKE 'ExtraRecall/%'))")
    suspend fun resolveRecallSlots(item: String, revision: Long, generation: String?, event: String, day: Long)
    @Query("UPDATE JourneySlot SET completionEventId = :event, completionDay = :day WHERE planId = :plan AND ordinal = :ordinal AND completionEventId IS NULL")
    suspend fun resolveReplaySlot(plan: String, ordinal: Int, event: String, day: Long): Int
    @Query("UPDATE JourneySlot SET selfRating = :rating, completionDay = :day WHERE planId = :plan AND ordinal = :ordinal AND selfRating IS NULL")
    suspend fun rateMeaningSlot(plan: String, ordinal: Int, rating: String, day: Long): Int
    @Query("UPDATE JourneySlot SET recognized = :correct, completionDay = :day WHERE planId = :plan AND ordinal = :ordinal AND recognized IS NULL")
    suspend fun recognizeSlot(plan: String, ordinal: Int, correct: Boolean, day: Long): Int
    @Query("SELECT * FROM Catalog WHERE `key` = 0") suspend fun catalog(): Catalog?
    @Query("SELECT * FROM Item ORDER BY language, form, id") suspend fun items(): List<Item>
    @Query("SELECT * FROM Deck ORDER BY name COLLATE NOCASE, id") suspend fun decks(): List<Deck>
    @Query("SELECT * FROM DeckMembership ORDER BY itemId") suspend fun memberships(): List<DeckMembership>
    @Insert(onConflict = androidx.room.OnConflictStrategy.IGNORE) suspend fun ensureDeck(deck: Deck)
    @Upsert suspend fun put(membership: DeckMembership)
    @Query("UPDATE Deck SET name = :name WHERE id = :id") suspend fun renameDeck(id: String, name: String): Int
    @Query("DELETE FROM DeckMembership") suspend fun clearMemberships()
    @Query("DELETE FROM Deck") suspend fun clearDecks()
    @Query("SELECT * FROM Memory") suspend fun memories(): List<Memory>
    @Query("SELECT * FROM Memory WHERE itemId = :id") suspend fun memory(id: String): Memory?
    @Query("SELECT * FROM Event ORDER BY ordinal") suspend fun events(): List<Event>
    @Query("SELECT * FROM Event WHERE eventId = :id") suspend fun event(id: String): Event?
    @Query("SELECT MAX(utc) FROM Event WHERE itemId = :id") suspend fun latest(id: String): Long?
    @Query("SELECT * FROM Event WHERE itemId = :id ORDER BY ordinal DESC") suspend fun recentItemEvents(id: String): List<Event>
    @Query("SELECT * FROM Settings WHERE `key` = 0") suspend fun settings(): Settings?
    @Upsert suspend fun put(catalog: Catalog)
    @Upsert suspend fun put(settings: Settings)
    @Upsert suspend fun put(memory: Memory)
    @Insert suspend fun add(event: Event)
    @Insert suspend fun add(items: List<Item>)
    @Query("DELETE FROM Item") suspend fun clearItems()
    @Query("DELETE FROM Memory") suspend fun clearMemory()
    @Query("DELETE FROM Event") suspend fun clearEvents()
}

@Database(entities = [Catalog::class, Item::class, Memory::class, Event::class, Settings::class,
    Deck::class, DeckMembership::class, JourneyPlan::class, JourneySlot::class, JourneyCheckpoint::class],
    version = 8, exportSchema = true)
internal abstract class SmrutraDb : RoomDatabase() {
    abstract fun dao(): SmrutraDao

    companion object {
        val WORKLOAD_MIGRATION = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE Settings ADD COLUMN courseGoalsJson TEXT")
            }
        }
        val RECOGNITION_CHOICES_MIGRATION = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE JourneySlot ADD COLUMN recognitionChoicesJson TEXT")
            }
        }
        val RECOGNITION_MIGRATION = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE JourneySlot ADD COLUMN recognized INTEGER")
            }
        }
        val RATING_MIGRATION = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE JourneySlot ADD COLUMN selfRating TEXT")
            }
        }
        val CHECKPOINT_MIGRATION = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS JourneyCheckpoint (planId TEXT NOT NULL PRIMARY KEY, ordinal INTEGER NOT NULL, eventId TEXT NOT NULL, answer TEXT NOT NULL, missing TEXT NOT NULL, hintLevel INTEGER NOT NULL, fullAnswer INTEGER NOT NULL, checked INTEGER NOT NULL, FOREIGN KEY(planId) REFERENCES JourneyPlan(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
            }
        }
        val JOURNEY_MIGRATION = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS JourneyPlan (id TEXT NOT NULL PRIMARY KEY, courseId TEXT NOT NULL, day INTEGER NOT NULL, activity TEXT NOT NULL, plannedTotal INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_JourneyPlan_courseId_day_activity ON JourneyPlan(courseId, day, activity)")
                db.execSQL("CREATE TABLE IF NOT EXISTS JourneySlot (planId TEXT NOT NULL, ordinal INTEGER NOT NULL, itemId TEXT NOT NULL, itemRevision INTEGER NOT NULL, generation TEXT, completionEventId TEXT, completionDay INTEGER, PRIMARY KEY(planId, ordinal), FOREIGN KEY(planId) REFERENCES JourneyPlan(id) ON UPDATE NO ACTION ON DELETE CASCADE)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_JourneySlot_itemId_generation ON JourneySlot(itemId, generation)")
            }
        }
        val DECK_MIGRATION = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS Deck (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL)")
                db.execSQL("CREATE TABLE IF NOT EXISTS DeckMembership (itemId TEXT NOT NULL PRIMARY KEY, deckId TEXT NOT NULL)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_DeckMembership_deckId ON DeckMembership(deckId)")
                val defaults = mutableMapOf<String, Deck>()
                db.query("SELECT id, language FROM Item").use { items ->
                    while (items.moveToNext()) {
                        val deck = defaults.getOrPut(items.getString(1)) {
                            defaultDeck(items.getString(1)).also {
                                db.execSQL("INSERT INTO Deck (id, name) VALUES (?, ?)", arrayOf(it.id, it.name))
                            }
                        }
                        db.execSQL("INSERT INTO DeckMembership (itemId, deckId) VALUES (?, ?)",
                            arrayOf(items.getString(0), deck.id))
                    }
                }
            }
        }

        private val instances = mutableMapOf<String, SmrutraDb>()

        fun get(context: Context, demo: Boolean = false): SmrutraDb = synchronized(instances) {
            val file = if (demo) "smrutra-demo.db" else "smrutra.db"
            instances.getOrPut(file) {
                Room.databaseBuilder(context.applicationContext, SmrutraDb::class.java, file)
                    .addMigrations(DECK_MIGRATION, JOURNEY_MIGRATION, CHECKPOINT_MIGRATION,
                        RATING_MIGRATION, RECOGNITION_MIGRATION, RECOGNITION_CHOICES_MIGRATION, WORKLOAD_MIGRATION)
                    .build()
            }
        }
    }
}

internal data class Library(
    val catalog: Catalog?,
    val items: List<Item>,
    val memories: Map<String, Memory>,
    val settings: Settings,
    val activity: List<Event>,
    val decks: List<Deck> = emptyList(),
    val deckByItem: Map<String, String> = emptyMap(),
    private val rehearsalEvents: Set<String> = emptySet(),
) {
    fun inDeck(deckId: String?): List<Item> =
        if (deckId == null) items else items.filter { deckByItem[it.id] == deckId }

    fun due(now: Long, deckId: String? = null) = inDeck(deckId).filter { memories[it.id]?.due?.let { due -> due <= now } == true }
        .sortedBy { memories.getValue(it.id).due }
    private val recallActivity by lazy { activity.filterNot { it.eventId in rehearsalEvents } }
    val primaryReviewActivity: List<Event> get() = recallActivity
    val reviewedItems by lazy { recallActivity.mapTo(mutableSetOf(), Event::itemId) }
    fun newItems(deckId: String? = null) = inDeck(deckId).filter { it.id !in memories && it.id !in reviewedItems }
    fun unscheduledItems(deckId: String? = null) = inDeck(deckId).filter { it.id !in memories && it.id in reviewedItems }
    private val dailyRecallCounts by lazy {
        recallActivity.groupBy(Event::day)
            .mapValues { (_, attempts) -> attempts.map(Event::itemId).toSet().size }
    }
    fun done(day: Long) = dailyRecallCounts[day] ?: 0
    val senseMetadata by lazy {
        catalog?.let { JSONObject(it.payload).getJSONArray("entries").objects() }.orEmpty()
            .flatMap { it.getJSONArray("senses").objects() }
            .associateBy { it.getJSONObject("item").getString("id") }
    }
    val searchIndex = lazy { LibrarySearch(this) }
    val progression by lazy { Progression(activity) }
    fun xp() = progression.xp
    fun streak(day: Long) = calculateStreak(activity.map { it.day }.toSet(), day)
}

internal data class ImportPreview(
    val expectedCatalog: String?,
    val incoming: JSONObject,
    val added: Int,
    val updated: Int,
    val unchanged: Int,
    val suggestedDeck: String = "",
)

internal data class RestorePreview(
    val expectedCatalog: String?,
    val expectedLastEvent: String?,
    val expectedSettings: Settings,
    val content: JSONObject,
    val events: List<JSONObject>,
    val settings: Settings,
    val expectedDecks: List<Deck>,
    val expectedMemberships: List<DeckMembership>,
    val decks: List<Deck>,
    val memberships: List<DeckMembership>,
    val expectedJourney: List<PlannedJourney>,
    val journey: List<PlannedJourney>,
)

internal class Store(private val db: SmrutraDb) {
    private val dao = db.dao()


    suspend fun resetDemoProgress(context: Context) {
        check(db === SmrutraDb.get(context, demo = true))
        db.withTransaction {
            dao.clearJourneyPlans()
            dao.clearEvents()
            dao.clearMemory()
            check(dao.allJourneySlots().isEmpty() && dao.journeyCheckpoints().isEmpty())
        }
    }

    suspend fun populateJourneyDemo(context: android.content.Context, now: Long) {
        check(db === SmrutraDb.get(context, demo = true))
        db.withTransaction {
            if (library().items.isNotEmpty()) return@withTransaction
            for (asset in listOf("learning-demo.smrpack", "recognition-demo.smrpack", "journey-hindi.smrpack")) {
                val bytes = context.assets.open(asset).use { it.readBytes() }
                applyImport(previewImport(bytes))
            }
            val english = journeyCourses.first()
            val hindi = journeyCourses.single { it.id == "hi" }
            settings(Settings(dailyGoal = 4).withWorkload(hindi, 3))
            val items = library().items.associateBy(Item::id)
            for (course in listOf(english, hindi)) {
                for ((offset, complete) in listOf(8L to true, 3L to false, 0L to false)) {
                    val timestamp = now - offset * 86_400
                    recallPath(course, timestamp)
                    val plan = checkNotNull(planDailyRecall(course, timestamp))
                    val slots = if (complete) plan.slots else plan.slots.take(1)
                    for (slot in slots.filterNot(JourneySlot::resolved)) {
                        val item = items.getValue(slot.itemId)
                        review(item.id, item.revision, UUID.randomUUID().toString(), item.form,
                            false, false, "good", timestamp, localDay(timestamp), journeySlot = slot)
                    }
                }
            }
        }
    }

    private suspend fun journeySnapshot(): List<PlannedJourney> {
        val slots = dao.allJourneySlots().groupBy(JourneySlot::planId)
        val checkpoints = dao.journeyCheckpoints().associateBy(JourneyCheckpoint::planId)
        return dao.journeyPlans().map { PlannedJourney(it, slots[it.id].orEmpty(), checkpoints[it.id]) }
    }

    suspend fun saveJourneyCheckpoint(checkpoint: JourneyCheckpoint) = db.withTransaction {
        val slot = dao.journeySlots(checkpoint.planId).getOrNull(checkpoint.ordinal)
        if (slot != null && slot.completionEventId == null && dao.event(checkpoint.eventId) == null) {
            dao.put(checkpoint)
        }
    }

    suspend fun clearMeaningCheckpoint(planId: String) = db.withTransaction {
        val checkpoint = dao.journeyCheckpoint(planId) ?: return@withTransaction
        dao.clearJourneyCheckpoint(planId, checkpoint.eventId)
    }

    suspend fun recallPath(course: JourneyCourse, now: Long): List<PlannedJourney> = db.withTransaction {
        val day = localDay(now)
        val path = courseHistory(course, JourneyActivity.entries.map { it.name }).toMutableList()
        val missing = JourneyActivity.entries.filter { mode ->
            (mode == JourneyActivity.Recall || mode in course.activities) &&
                path.none { it.plan.day == day && it.plan.activity == mode.name }
        }
        if (missing.isNotEmpty()) {
            // Planning writes only plans and slots. The library and other modes'
            // histories remain valid throughout this transaction.
            val snapshot = library()
            for (mode in missing) {
                val history = path.filter { it.plan.activity == mode.name }
                val created = when (mode) {
                    JourneyActivity.Recall -> createRecall(course, now, day, snapshot, history)
                    JourneyActivity.Context -> planContext(course, day, snapshot, history)
                    else -> planMeaningActivity(course, day, mode, snapshot, history)
                }
                if (created != null) path.add(created)
            }
        }
        path.sortedWith(compareBy<PlannedJourney> { it.plan.day }
                .thenBy { JourneyActivity.valueOf(it.plan.activity).ordinal })
    }

    private suspend fun courseHistory(course: JourneyCourse, modes: List<String>): List<PlannedJourney> {
        val plans = dao.coursePlans(course.id, modes)
        if (plans.isEmpty()) return emptyList()
        val slots = dao.courseSlots(course.id, modes).groupBy { it.planId }
        val checkpoints = dao.courseCheckpoints(course.id, modes).associateBy { it.planId }
        return plans.map { PlannedJourney(it, slots[it.id].orEmpty(), checkpoints[it.id]) }
    }

    private suspend fun planContext(course: JourneyCourse, day: Long, snapshot: Library,
                                    history: List<PlannedJourney>): PlannedJourney? {
        val activity = JourneyActivity.Context.name
        val completed = history.asSequence().flatMap { it.slots }.filter { it.resolved }
            .map { it.itemId to it.itemRevision }.toSet()
        val item = snapshot.items.firstOrNull {
            course.includes(it.language) && (it.id to it.revision) !in completed && snapshot.contextExercise(it) != null
        } ?: return null
        val plan = JourneyPlan(UUID.randomUUID().toString(), course.id, day, activity, 1)
        val slots = listOf(JourneySlot(plan.id, 0, item.id, item.revision, null))
        dao.addJourneyPlan(plan)
        dao.addJourneySlots(slots)
        return PlannedJourney(plan, slots)
    }

    suspend fun completeContext(slot: JourneySlot, exerciseId: String, answer: String, day: Long): Boolean =
        db.withTransaction {
            val plan = checkNotNull(dao.journeyPlanById(slot.planId))
            check(plan.mode == JourneyActivity.Context.name && plan.day <= day)
            check(dao.journeySlots(plan.id).single() == slot)
            val snapshot = library()
            val target = snapshot.items.single { it.id == slot.itemId && it.revision == slot.itemRevision }
            check(snapshot.contextExercise(target)?.second?.getString("id") == exerciseId)
            val correct = checkAuxiliary(slot.itemId, exerciseId, answer)
            check(dao.recognizeSlot(plan.id, slot.ordinal, correct, day) == 1)
            correct
        }

    private suspend fun planMeaningActivity(course: JourneyCourse, day: Long, activity: JourneyActivity,
                                            snapshot: Library, history: List<PlannedJourney>): PlannedJourney? {
        val mode = activity.name
        val recent = history.asSequence()
            .flatMap { plan -> plan.slots.mapNotNull { slot -> slot.completionDay?.let { slot.itemId to it } } }
            .groupingBy { it.first }.fold(Long.MIN_VALUE) { latest, pair -> maxOf(latest, pair.second) }
        val pool = snapshot.items.filter { course.includes(it.language) }
        val bank = if (activity == JourneyActivity.Recognition) RecognitionBank(pool) else null
        val items = pool.filter { recent[it.id] != day }
            .sortedWith(compareBy<Item> { recent[it.id] ?: Long.MIN_VALUE }.thenBy(Item::id))
            .asSequence().mapNotNull { item ->
                val choices = bank?.choices(item)
                if (bank == null || choices != null) item to choices else null
            }
            .take(snapshot.settings.workload(course))
            .toList()
        if (items.isEmpty()) return null
        val plan = JourneyPlan(UUID.randomUUID().toString(), course.id, day, mode, items.size)
        val slots = items.mapIndexed { index, (item, choices) ->
            JourneySlot(plan.id, index, item.id, item.revision, null,
                recognitionChoicesJson = choices?.let { JSONArray(it).toString() })
        }
        dao.addJourneyPlan(plan)
        dao.addJourneySlots(slots)
        return PlannedJourney(plan, slots)
    }

    suspend fun rateMeaning(planId: String, ordinal: Int, rating: String, day: Long) = db.withTransaction {
        require(rating in setOf("Again", "Hard", "Good", "Easy"))
        val plan = checkNotNull(dao.journeyPlanById(planId))
        val slot = checkNotNull(dao.journeySlot(planId, ordinal))
        check(plan.mode == JourneyActivity.MeaningRating.name && plan.day <= day)
        checkNotNull(dao.currentItem(slot.itemId, slot.itemRevision))
        check(dao.rateMeaningSlot(planId, ordinal, rating, day) == 1) { "This answer was already rated." }
    }

    suspend fun recognizeMeaning(planId: String, ordinal: Int, selected: String, day: Long): Boolean = db.withTransaction {
        val plan = checkNotNull(dao.journeyPlanById(planId))
        val slot = checkNotNull(dao.journeySlot(planId, ordinal))
        check(plan.mode == JourneyActivity.Recognition.name && plan.day <= day)
        val target = checkNotNull(dao.currentItem(slot.itemId, slot.itemRevision))
        val course = journeyCourses.first()
        check(course.includes(target.language))
        // Only legacy plans without frozen choices need to rebuild the bank.
        val choices = slot.recognitionChoices ?: RecognitionBank(
            dao.items().filter { course.includes(it.language) }
        ).choices(target).orEmpty()
        check(selected in choices && target.meaning in choices) { "The answer choices have changed." }
        val correct = selected == target.meaning
        check(dao.recognizeSlot(planId, ordinal, correct, day) == 1) { "This answer was already checked." }
        correct
    }

    suspend fun recallSlot(planId: String, itemId: String): JourneySlot? =
        dao.journeySlots(planId).singleOrNull { it.itemId == itemId }

    suspend fun journeySnapshot(id: String): PlannedJourney? = db.withTransaction {
        val plan = dao.journeyPlanById(id) ?: return@withTransaction null
        PlannedJourney(plan, dao.journeySlots(id), dao.journeyCheckpoint(id))
    }

    suspend fun journeyPlan(id: String): JourneyPlan? = dao.journeyPlanById(id)
    suspend fun journeyCheckpoint(id: String): JourneyCheckpoint? = dao.journeyCheckpoint(id)

    suspend fun openReplay(originId: String, now: Long): PlannedJourney = db.withTransaction {
        val path = journeySnapshot()
        val original = path.single { it.plan.id == originId && JourneyActivity.entries.any { mode -> mode.name == it.plan.activity } }
        check(original.resolved == original.plan.plannedTotal)
        val revisions = dao.items().associate { it.id to it.revision }
        check(original.slots.all { revisions[it.itemId] == it.itemRevision }) {
            "An original question is missing or has changed. Exact review is unavailable."
        }
        check(original.plan.mode != JourneyActivity.Recognition.name ||
            original.slots.all { it.recognitionChoicesJson != null }) {
            "This activity predates saved answer choices. Exact review is unavailable."
        }
        val prefix = "Replay${original.plan.mode}/$originId/"
        val attempts = path.filter { it.plan.activity.startsWith(prefix) }
        attempts.singleOrNull { it.resolved < it.plan.plannedTotal }?.let { return@withTransaction it }
        val day = localDay(now)
        check(original.slots.all { (it.completionDay ?: Long.MAX_VALUE) <= day }) {
            "The device date is earlier than the original activity."
        }
        val plan = original.plan.copy(id = UUID.randomUUID().toString(), day = day,
            activity = "$prefix${attempts.size}")
        val slots = original.slots.map {
            it.copy(planId = plan.id, generation = null, completionEventId = null, completionDay = null,
                selfRating = null, recognized = null)
        }
        dao.addJourneyPlan(plan)
        dao.addJourneySlots(slots)
        PlannedJourney(plan, slots)
    }

    suspend fun extraJourneyPath(origin: JourneyPlan, course: JourneyCourse, now: Long): List<PlannedJourney> =
        db.withTransaction {
            val snapshot = library()
            val path = journeySnapshot()
            check(origin.courseId == course.id && JourneyActivity.entries.any { it.name == origin.activity && it in course.activities } &&
                path.any { it.plan == origin && it.resolved == origin.plannedTotal })
            val prefix = "Extra${origin.mode}/${origin.id}/"
            val packs = path.filter { it.plan.activity.startsWith(prefix) }
                .sortedBy { it.plan.activity.substringAfterLast('/').toInt() }
            val day = localDay(now)
            val source = path.first { it.plan == origin }
            if (day < origin.day || source.slots.any { (it.completionDay ?: Long.MAX_VALUE) > day }) {
                return@withTransaction packs
            }
            if (origin.mode != JourneyActivity.Recall.name) {
                return@withTransaction extraAuxiliaryPack(origin, course, day, prefix, packs, path, snapshot)
            }
            val candidates = snapshot.recallCandidates(course).filter { it.availableAt <= now }
            val eligible = candidates.mapTo(mutableSetOf(), RecallCandidate::occurrence)
            val revisions = snapshot.items.associate { it.id to it.revision }
            if (packs.any { pack -> pack.slots.any { it.completionEventId == null &&
                        it.occurrence in eligible && revisions[it.itemId] == it.itemRevision } }) {
                return@withTransaction packs
            }
            val selected = planRecall(candidates, emptyList(), now, day, origin.plannedTotal)
            if (selected.isEmpty()) return@withTransaction packs
            val plan = JourneyPlan(UUID.randomUUID().toString(), course.id, day,
                "$prefix${packs.size}", selected.size)
            val slots = selected.mapIndexed { ordinal, candidate ->
                val occurrence = candidate.occurrence
                JourneySlot(plan.id, ordinal, occurrence.itemId, revisions.getValue(occurrence.itemId), occurrence.generation)
            }
            dao.addJourneyPlan(plan)
            dao.addJourneySlots(slots)
            packs + PlannedJourney(plan, slots)
        }

    private suspend fun extraAuxiliaryPack(
        origin: JourneyPlan, course: JourneyCourse, day: Long, prefix: String,
        packs: List<PlannedJourney>, path: List<PlannedJourney>, snapshot: Library,
    ): List<PlannedJourney> {
        val pool = snapshot.items.filter { course.includes(it.language) }
        val revisions = pool.associate { it.id to it.revision }
        if (packs.any { pack -> pack.slots.any { !it.resolved && revisions[it.itemId] == it.itemRevision } }) {
            return packs
        }
        val reserved = path.filter { it.plan.courseId == course.id && it.plan.mode == origin.mode &&
            (it.plan.day == day || it.plan.id == origin.id || it in packs) &&
            !it.plan.activity.startsWith("Replay") }
            .flatMap { it.slots }.map { it.itemId to it.itemRevision }.toSet()
        val bank = if (origin.mode == JourneyActivity.Recognition.name) RecognitionBank(pool) else null
        val selected = pool.asSequence().filter { (it.id to it.revision) !in reserved }
            .mapNotNull { item ->
                val choices = bank?.choices(item)
                when {
                    bank != null && choices == null -> null
                    origin.mode == JourneyActivity.Context.name && snapshot.contextExercise(item) == null -> null
                    else -> item to choices
                }
            }.take(origin.plannedTotal).toList()
        if (selected.isEmpty()) return packs
        val plan = JourneyPlan(UUID.randomUUID().toString(), course.id, day,
            "$prefix${packs.size}", selected.size)
        val slots = selected.mapIndexed { ordinal, (item, choices) ->
            JourneySlot(plan.id, ordinal, item.id, item.revision, null,
                recognitionChoicesJson = choices?.let { JSONArray(it).toString() })
        }
        dao.addJourneyPlan(plan)
        dao.addJourneySlots(slots)
        return packs + PlannedJourney(plan, slots)
    }

    suspend fun planDailyRecall(course: JourneyCourse, now: Long, day: Long = localDay(now)): PlannedJourney? =
        db.withTransaction {
            val prior = dao.journeyPlan(course.id, day, JourneyActivity.Recall.name)
            if (prior != null) return@withTransaction PlannedJourney(prior, dao.journeySlots(prior.id), dao.journeyCheckpoint(prior.id))
            createRecall(course, now, day, library(), courseHistory(course, listOf(JourneyActivity.Recall.name)))
        }

    private suspend fun createRecall(course: JourneyCourse, now: Long, day: Long, snapshot: Library,
                                     history: List<PlannedJourney>): PlannedJourney? {
        val carry = history.filter { it.plan.day < day }.flatMap { plan ->
            plan.slots.filter { it.completionEventId == null }
                .map { CarrySlot(it.occurrence, plan.plan.day, it.ordinal) }
        }
        val planned = planRecall(snapshot.recallCandidates(course), carry, now, day, snapshot.settings.workload(course))
        if (planned.isEmpty()) return null
        val revisions = snapshot.items.associate { it.id to it.revision }
        val plan = JourneyPlan(UUID.randomUUID().toString(), course.id, day, JourneyActivity.Recall.name, planned.size)
        val slots = planned.mapIndexed { ordinal, candidate ->
            val occurrence = candidate.occurrence
            JourneySlot(plan.id, ordinal, occurrence.itemId, revisions.getValue(occurrence.itemId), occurrence.generation)
        }
        dao.addJourneyPlan(plan)
        dao.addJourneySlots(slots)
        return PlannedJourney(plan, slots)
    }

    suspend fun library() = db.withTransaction {
        val events = dao.events()
        val rehearsals = events.filter { !it.earned && JSONObject(it.payload).optString("practice") == "rehearsal" }
            .mapTo(mutableSetOf(), Event::eventId)
        Library(dao.catalog(), dao.items(), dao.memories().associateBy { it.itemId },
            dao.settings() ?: Settings(), events, dao.decks(),
            dao.memberships().associate { it.itemId to it.deckId }, rehearsals)
    }

    suspend fun settings(settings: Settings) = dao.put(settings)

    suspend fun previewImport(bytes: ByteArray): ImportPreview {
        val incoming = Native.unpack(bytes)
        val existing = dao.catalog()?.payload
        val counts = Native.merge(existing?.let(::JSONObject), incoming).getJSONObject("counts")
        return ImportPreview(existing, incoming, counts.getInt("added"), counts.getInt("updated"), counts.getInt("unchanged"))
    }

    suspend fun renameDeck(id: String, newName: String) = db.withTransaction {
        check(dao.renameDeck(id, validDeckName(newName)) == 1) { "This deck is no longer available." }
    }

    suspend fun moveItem(itemId: String, deckId: String) = db.withTransaction {
        check(dao.decks().any { it.id == deckId } && dao.memberships().any { it.itemId == itemId }) {
            "The item or deck is no longer available."
        }
        dao.put(DeckMembership(itemId, deckId))
    }

    suspend fun applyImport(preview: ImportPreview, destination: ImportDeck = ImportDeck.LanguageDefaults) = db.withTransaction {
        val existing = dao.catalog()?.payload
        check(existing == preview.expectedCatalog) { "The library changed. Reopen the file to preview it again." }
        val merged = Native.merge(existing?.let(::JSONObject), preview.incoming)
        val counts = merged.getJSONObject("counts")
        if (counts.getInt("added") + counts.getInt("updated") > 0) {
            val addedDeck = when (destination) {
                ImportDeck.LanguageDefaults -> null
                is ImportDeck.Existing -> dao.decks().firstOrNull { it.id == destination.id }
                    ?: error("This deck is no longer available. Choose another deck.")
                is ImportDeck.Named -> Deck(UUID.randomUUID().toString(), validDeckName(destination.name))
            }
            writeContent(merged.getJSONObject("content"))
            assignUnowned(addedDeck)
        }
    }

    private var cached: String? = null
    private var slices = emptyMap<String, JSONObject>()

    @Synchronized
    private fun slice(payload: String, id: String): JSONObject {
        if (cached != payload) {
            val catalog = JSONObject(payload)
            val next = mutableMapOf<String, JSONObject>()
            for (entry in catalog.getJSONArray("entries").objects()) {
                for (sense in entry.getJSONArray("senses").objects()) {
                    val single = JSONObject().put("id", entry.getString("id"))
                        .put("language", entry.getString("language")).put("form", entry.getString("form"))
                        .put("senses", JSONArray().put(sense))
                    next[sense.getJSONObject("item").getString("id")] = JSONObject()
                        .put("schema_version", catalog.getInt("schema_version"))
                        .put("entries", JSONArray().put(single))
                }
            }
            slices = next
            cached = payload
        }
        return checkNotNull(slices[id]) { "Item changed. Reopen the session." }
    }

    suspend fun question(id: String, hint: Boolean, answer: String? = null): JSONObject =
        Native.question(slice(checkNotNull(dao.catalog()).payload, id), id, hint, answer)

    suspend fun checkAuxiliary(id: String, exercise: String, answer: String): Boolean =
        Native.checkExercise(slice(checkNotNull(dao.catalog()).payload, id), id, exercise, answer)

    suspend fun review(
        id: String, expectedRevision: Long, eventId: String, answer: String, hint: Boolean, revealed: Boolean,
        rating: String, now: Long, studyDay: Long, rehearsal: Boolean = false, journeySlot: JourneySlot? = null,
    ): JSONObject = db.withTransaction {
        dao.event(eventId)?.let {
            require(it.itemId == id) { "Review ID was already used for another item." }
            return@withTransaction JSONObject(it.payload)
        }
        val catalog = slice(checkNotNull(dao.catalog()).payload, id)
        check(index(catalog).any { it.id == id && it.revision == expectedRevision }) {
            "This question changed. Restart the session to get its current version."
        }
        val last = dao.latest(id)
        require(last == null || now >= last) { "Device time is earlier than this item's last review." }
        val previous = dao.memory(id)?.let { JSONObject(it.payload) }
        val generation = if (!rehearsal) dao.recentItemEvents(id).firstOrNull {
            it.earned || JSONObject(it.payload).optString("practice") != "rehearsal"
        }?.eventId else null
        val replay = journeySlot != null && rehearsal
        if (journeySlot != null) {
            val plan = checkNotNull(dao.journeyPlanById(journeySlot.planId))
            val eligibleMode = if (replay) {
                plan.activity.startsWith("ReplayRecall/")
            } else {
                plan.activity == JourneyActivity.Recall.name || plan.activity.startsWith("ExtraRecall/")
            }
            check(eligibleMode && plan.day <= studyDay && journeySlot.itemId == id &&
                journeySlot.itemRevision == expectedRevision &&
                dao.journeySlots(journeySlot.planId).getOrNull(journeySlot.ordinal) == journeySlot &&
                journeySlot.completionEventId == null &&
                (replay || generation == journeySlot.generation &&
                    (previous?.getLong("due_utc_seconds") ?: Long.MIN_VALUE) <= now)) {
                "This review is no longer available in the journey."
            }
        }
        val event = Native.review(JSONObject().put("content", catalog).put("item_id", id)
            .put("event_id", eventId).put("utc_seconds", now).put("study_day", studyDay)
            .put("answer", answer).put("hint", hint).put("revealed", revealed)
            .put("rating", rating).put("practice", if (rehearsal) "rehearsal" else "recall")
            .put("previous", previous ?: JSONObject.NULL))
        writeEvent(event)
        if (journeySlot != null) dao.clearJourneyCheckpoint(journeySlot.planId, eventId)
        if (replay && journeySlot != null) {
            check(dao.resolveReplaySlot(journeySlot.planId, journeySlot.ordinal, eventId, studyDay) == 1)
        }
        if (!rehearsal) dao.resolveRecallSlots(id, expectedRevision, generation, eventId, studyDay)
        if (!rehearsal) dao.clearResolvedJourneyCheckpoints()
        event
    }

    suspend fun export(): ByteArray {
        val payload = db.withTransaction {
            val catalog = checkNotNull(dao.catalog()) { "Import a pack before exporting a backup." }
            val events = JSONArray()
            dao.events().forEach { events.put(JSONObject(it.payload)) }
            val definitions = JSONArray()
            dao.decks().forEach { definitions.put(JSONObject().put("id", it.id).put("name", it.name)) }
            val memberships = JSONArray()
            dao.memberships().forEach {
                memberships.put(JSONObject().put("item_id", it.itemId).put("deck_id", it.deckId))
            }
            JSONObject().put("schema_version", 3).put("content", JSONObject(catalog.payload))
                .put("decks", JSONObject().put("definitions", definitions).put("memberships", memberships))
                .put("events", events).put("settings", (dao.settings() ?: Settings()).toJson())
                .put("journey", JSONArray(journeySnapshot().map(PlannedJourney::toBackupJson)))
        }
        return Native.export(payload)
    }

    suspend fun previewRestore(bytes: ByteArray): RestorePreview {
        val data = Native.restore(bytes)
        val settings = Settings.fromJson(data.getJSONObject("settings"))
        val content = data.getJSONObject("content")
        val events = data.getJSONArray("events").objects()
        val deckData = data.optJSONObject("decks")
        val decks = deckData?.getJSONArray("definitions")?.objects().orEmpty()
            .map { Deck(it.getString("id"), it.getString("name")) }
        val memberships = deckData?.getJSONArray("memberships")?.objects().orEmpty()
            .map { DeckMembership(it.getString("item_id"), it.getString("deck_id")) }
        val journey = data.optJSONArray("journey")?.objects().orEmpty().map(::journeyFromBackup)
        return db.withTransaction {
            RestorePreview(dao.catalog()?.payload, dao.events().lastOrNull()?.eventId,
                dao.settings() ?: Settings(), content, events, settings,
                dao.decks(), dao.memberships(), decks, memberships, journeySnapshot(), journey)
        }
    }

    suspend fun applyRestore(preview: RestorePreview) = db.withTransaction {
        check(dao.catalog()?.payload == preview.expectedCatalog
            && dao.events().lastOrNull()?.eventId == preview.expectedLastEvent
            && (dao.settings() ?: Settings()) == preview.expectedSettings
            && dao.decks() == preview.expectedDecks && dao.memberships() == preview.expectedMemberships
            && journeySnapshot() == preview.expectedJourney) {
            "The library changed. Preview the backup again."
        }
        dao.clearJourneyPlans()
        dao.clearEvents()
        dao.clearMemory()
        dao.clearMemberships()
        dao.clearDecks()
        writeContent(preview.content)
        preview.decks.forEach { dao.ensureDeck(it) }
        preview.memberships.forEach { dao.put(it) }
        assignUnowned(null)
        preview.events.forEach { writeEvent(it) }
        preview.journey.forEach {
            dao.addJourneyPlan(it.plan)
            dao.addJourneySlots(it.slots)
            it.checkpoint?.let { checkpoint -> dao.put(checkpoint) }
        }
        dao.put(preview.settings)
    }

    private suspend fun assignUnowned(destination: Deck?) {
        val assigned = dao.memberships().mapTo(mutableSetOf()) { it.itemId }
        val knownDecks = dao.decks().mapTo(mutableSetOf()) { it.id }
        val defaults = mutableMapOf<String, Deck>()
        for (item in dao.items()) {
            if (item.id in assigned) continue
            val deck = destination ?: defaults.getOrPut(item.language) { defaultDeck(item.language) }
            if (knownDecks.add(deck.id)) dao.ensureDeck(deck)
            dao.put(DeckMembership(item.id, deck.id))
        }
    }

    private suspend fun writeContent(content: JSONObject) {
        val items = index(content)
        dao.clearItems()
        dao.add(items)
        dao.put(Catalog(payload = content.toString()))
    }

    private suspend fun writeEvent(event: JSONObject) {
        val id = event.getString("item_id")
        val state = event.optJSONObject("schedule")
        if (state != null) {
            dao.put(Memory(id, state.getLong("due_utc_seconds"), state.toString()))
        }
        val earned = state != null && event.getBoolean("first_answer_correct") &&
            !event.getBoolean("hint_used") && !event.getBoolean("revealed_before_answer") &&
            event.getString("rating") != "again"
        dao.add(Event(eventId = event.getString("event_id"), itemId = id, utc = event.getLong("utc_seconds"),
            day = event.getLong("study_day"), earned = earned, payload = event.toString()))
    }
}

internal fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }

private fun index(content: JSONObject): List<Item> = content.getJSONArray("entries").objects().flatMap { entry ->
    entry.getJSONArray("senses").objects().map { sense ->
        Item(sense.getJSONObject("item").getString("id"), sense.getString("id"),
            sense.getLong("revision"), entry.getString("language"), entry.getString("form"),
            sense.getString("meaning"), sense.optJSONArray("examples")?.toString() ?: "[]",
            sense.optString("part_of_speech", ""))
    }
}

internal fun localDay(utc: Long, zone: ZoneId = ZoneId.systemDefault()): Long =
    Instant.ofEpochSecond(utc).atZone(zone).toLocalDate().toEpochDay()

internal fun calculateStreak(days: Set<Long>, today: Long): Int {
    var day = if (today in days) today else today - 1
    var total = 0
    while (day in days) {
        total++
        day--
    }
    return total
}

internal fun xpKeys(events: List<Event>) = events.filter(Event::earned).map { it.itemId to it.day }.toSet()
