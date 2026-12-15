package com.smrutra.app

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject

@Entity(indices = [Index(value = ["courseId", "day", "activity"], unique = true)])
internal data class JourneyPlan(
    @PrimaryKey val id: String,
    val courseId: String,
    val day: Long,
    val activity: String,
    val plannedTotal: Int,
) {
    val mode: String get() = activity.substringBefore('/').removePrefix("Replay").removePrefix("Extra")
}

@Entity(
    primaryKeys = ["planId", "ordinal"],
    foreignKeys = [ForeignKey(entity = JourneyPlan::class, parentColumns = ["id"],
        childColumns = ["planId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["itemId", "generation"])],
)
internal data class JourneySlot(
    val planId: String,
    val ordinal: Int,
    val itemId: String,
    val itemRevision: Long,
    val generation: String?,
    val completionEventId: String? = null,
    val completionDay: Long? = null,
    val selfRating: String? = null,
    val recognized: Boolean? = null,
    val recognitionChoicesJson: String? = null,
) {
    val recognitionChoices get() = recognitionChoicesJson?.let { json ->
        val choices = JSONArray(json)
        List(choices.length(), choices::getString)
    }
    val occurrence get() = RecallOccurrence(itemId, generation)
    val resolved get() = completionEventId != null || selfRating != null || recognized != null
}

@Entity(foreignKeys = [ForeignKey(entity = JourneyPlan::class, parentColumns = ["id"],
    childColumns = ["planId"], onDelete = ForeignKey.CASCADE)])
internal data class JourneyCheckpoint(
    @PrimaryKey val planId: String,
    val ordinal: Int,
    val eventId: String,
    val answer: String,
    val missing: String,
    val hintLevel: Int,
    val fullAnswer: Boolean,
    val checked: Boolean,
)

internal data class PlannedJourney(
    val plan: JourneyPlan, val slots: List<JourneySlot>, val checkpoint: JourneyCheckpoint? = null,
) {
    val resolved get() = slots.count(JourneySlot::resolved)
    val completedThatDay get() = slots.count { it.completionDay == plan.day }

    fun toBackupJson(): JSONObject = JSONObject()
        .put("id", plan.id).put("course_id", plan.courseId).put("day", plan.day).put("activity", plan.activity)
        .put("checkpoint", checkpoint?.let {
            JSONObject().put("ordinal", it.ordinal).put("event_id", it.eventId)
                .put("answer", it.answer).put("missing", it.missing).put("hint_level", it.hintLevel)
                .put("full_answer", it.fullAnswer).put("checked", it.checked)
        } ?: JSONObject.NULL)
        .put("slots", JSONArray(slots.map {
            JSONObject().put("item_id", it.itemId).put("item_revision", it.itemRevision)
                .put("generation", it.generation ?: JSONObject.NULL)
                .put("completion_event_id", it.completionEventId ?: JSONObject.NULL)
                .put("completion_day", it.completionDay ?: JSONObject.NULL)
                .put("self_rating", it.selfRating ?: JSONObject.NULL)
                .put("recognized", it.recognized ?: JSONObject.NULL)
                .put("recognition_choices", it.recognitionChoicesJson?.let(::JSONArray) ?: JSONObject.NULL)
        }))
}

internal fun journeyFromBackup(json: JSONObject): PlannedJourney {
    val id = json.getString("id")
    val slots = json.getJSONArray("slots").objects().mapIndexed { ordinal, slot ->
        JourneySlot(id, ordinal, slot.getString("item_id"), slot.getLong("item_revision"),
            if (slot.isNull("generation")) null else slot.getString("generation"),
            if (slot.isNull("completion_event_id")) null else slot.getString("completion_event_id"),
            if (slot.isNull("completion_day")) null else slot.getLong("completion_day"),
            if (slot.isNull("self_rating")) null else slot.getString("self_rating"),
            if (slot.isNull("recognized")) null else slot.getBoolean("recognized"),
            slot.optJSONArray("recognition_choices")?.toString())
    }
    val checkpoint = json.optJSONObject("checkpoint")?.let {
        JourneyCheckpoint(id, it.getInt("ordinal"), it.getString("event_id"), it.getString("answer"),
            it.getString("missing"), it.getInt("hint_level"), it.getBoolean("full_answer"), it.getBoolean("checked"))
    }
    return PlannedJourney(JourneyPlan(id, json.getString("course_id"), json.getLong("day"),
        json.getString("activity"), slots.size), slots, checkpoint)
}
