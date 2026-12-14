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
) {
    fun toJson() = JSONObject().put("daily_goal", dailyGoal)
        .put("reduced_motion", reducedMotion).put("haptics", haptics)

    companion object {
        fun fromJson(json: JSONObject): Settings {
            require(json.keys().asSequence().toSet() == setOf("daily_goal", "reduced_motion", "haptics")) {
                "Unsupported backup settings."
            }
            val goal = json.get("daily_goal")
            val motion = json.get("reduced_motion")
            val haptics = json.get("haptics")
            require(goal is Int && goal in 1..30 && motion is Boolean && haptics is Boolean) {
                "Invalid backup settings."
            }
            return Settings(dailyGoal = goal, reducedMotion = motion, haptics = haptics)
        }
    }
}

@Dao
internal interface SmrutraDao {
    @Query("SELECT * FROM Catalog WHERE `key` = 0") suspend fun catalog(): Catalog?
    @Query("SELECT * FROM Item ORDER BY language, form, id") suspend fun items(): List<Item>
    @Query("SELECT * FROM Memory") suspend fun memories(): List<Memory>
    @Query("SELECT * FROM Memory WHERE itemId = :id") suspend fun memory(id: String): Memory?
    @Query("SELECT * FROM Event ORDER BY ordinal") suspend fun events(): List<Event>
    @Query("SELECT * FROM Event WHERE eventId = :id") suspend fun event(id: String): Event?
    @Query("SELECT MAX(utc) FROM Event WHERE itemId = :id") suspend fun latest(id: String): Long?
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

@Database(entities = [Catalog::class, Item::class, Memory::class, Event::class, Settings::class], version = 1, exportSchema = true)
internal abstract class SmrutraDb : RoomDatabase() {
    abstract fun dao(): SmrutraDao

    companion object {
        @Volatile private var instance: SmrutraDb? = null
        fun get(context: Context): SmrutraDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, SmrutraDb::class.java, "smrutra.db")
                .build().also { instance = it }
        }
    }
}

internal data class Library(
    val catalog: Catalog?,
    val items: List<Item>,
    val memories: Map<String, Memory>,
    val settings: Settings,
    val activity: List<Event>,
) {
    fun due(now: Long) = items.filter { memories[it.id]?.due?.let { due -> due <= now } == true }
        .sortedBy { memories.getValue(it.id).due }
    fun newItems() = items.filter { it.id !in memories }
    fun done(day: Long) = activity.filter { it.day == day }.map { it.itemId }.distinct().size
    val senseMetadata by lazy {
        catalog?.let { JSONObject(it.payload).getJSONArray("entries").objects() }.orEmpty()
            .flatMap { it.getJSONArray("senses").objects() }
            .associateBy { it.getJSONObject("item").getString("id") }
    }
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
)

internal data class RestorePreview(
    val expectedCatalog: String?,
    val expectedLastEvent: String?,
    val expectedSettings: Settings,
    val content: JSONObject,
    val events: List<JSONObject>,
    val settings: Settings,
)

internal class Store(private val db: SmrutraDb) {
    private val dao = db.dao()

    suspend fun library() = db.withTransaction {
        Library(dao.catalog(), dao.items(), dao.memories().associateBy { it.itemId },
            dao.settings() ?: Settings(), dao.events())
    }

    suspend fun settings(settings: Settings) = dao.put(settings)

    suspend fun previewImport(bytes: ByteArray): ImportPreview {
        val incoming = Native.unpack(bytes)
        val existing = dao.catalog()?.payload
        val counts = Native.merge(existing?.let(::JSONObject), incoming).getJSONObject("counts")
        return ImportPreview(existing, incoming, counts.getInt("added"), counts.getInt("updated"), counts.getInt("unchanged"))
    }

    suspend fun applyImport(preview: ImportPreview) = db.withTransaction {
        val existing = dao.catalog()?.payload
        check(existing == preview.expectedCatalog) { "The library changed. Reopen the file to preview it again." }
        val merged = Native.merge(existing?.let(::JSONObject), preview.incoming)
        val counts = merged.getJSONObject("counts")
        if (counts.getInt("added") + counts.getInt("updated") > 0) {
            writeContent(merged.getJSONObject("content"))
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
        rating: String, now: Long, studyDay: Long, rehearsal: Boolean = false,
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
        val event = Native.review(JSONObject().put("content", catalog).put("item_id", id)
            .put("event_id", eventId).put("utc_seconds", now).put("study_day", studyDay)
            .put("answer", answer).put("hint", hint).put("revealed", revealed)
            .put("rating", rating).put("practice", if (rehearsal) "rehearsal" else "recall")
            .put("previous", previous ?: JSONObject.NULL))
        writeEvent(event)
        event
    }

    suspend fun export(): ByteArray {
        val payload = db.withTransaction {
            val catalog = checkNotNull(dao.catalog()) { "Import a pack before exporting a backup." }
            val events = JSONArray()
            dao.events().forEach { events.put(JSONObject(it.payload)) }
            JSONObject().put("schema_version", 1).put("content", JSONObject(catalog.payload))
                .put("events", events).put("settings", (dao.settings() ?: Settings()).toJson())
        }
        return Native.export(payload)
    }

    suspend fun previewRestore(bytes: ByteArray): RestorePreview {
        val data = Native.restore(bytes)
        val settings = Settings.fromJson(data.getJSONObject("settings"))
        val content = data.getJSONObject("content")
        val events = data.getJSONArray("events").objects()
        return db.withTransaction {
            RestorePreview(dao.catalog()?.payload, dao.events().lastOrNull()?.eventId,
                dao.settings() ?: Settings(), content, events, settings)
        }
    }

    suspend fun applyRestore(preview: RestorePreview) = db.withTransaction {
        check(dao.catalog()?.payload == preview.expectedCatalog
            && dao.events().lastOrNull()?.eventId == preview.expectedLastEvent
            && (dao.settings() ?: Settings()) == preview.expectedSettings) {
            "The library changed. Preview the backup again."
        }
        dao.clearEvents()
        dao.clearMemory()
        writeContent(preview.content)
        preview.events.forEach { writeEvent(it) }
        dao.put(preview.settings)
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
