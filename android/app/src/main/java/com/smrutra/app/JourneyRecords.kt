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
)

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
) {
    val occurrence get() = RecallOccurrence(itemId, generation)
}

internal data class PlannedJourney(val plan: JourneyPlan, val slots: List<JourneySlot>) {
    val resolved get() = slots.count { it.completionEventId != null }
    val completedThatDay get() = slots.count { it.completionDay == plan.day }

    fun toBackupJson(): JSONObject = JSONObject()
        .put("id", plan.id).put("course_id", plan.courseId).put("day", plan.day).put("activity", plan.activity)
        .put("slots", JSONArray(slots.map {
            JSONObject().put("item_id", it.itemId).put("item_revision", it.itemRevision)
                .put("generation", it.generation ?: JSONObject.NULL)
                .put("completion_event_id", it.completionEventId ?: JSONObject.NULL)
                .put("completion_day", it.completionDay ?: JSONObject.NULL)
        }))
}

internal fun journeyFromBackup(json: JSONObject): PlannedJourney {
    val id = json.getString("id")
    val slots = json.getJSONArray("slots").objects().mapIndexed { ordinal, slot ->
        JourneySlot(id, ordinal, slot.getString("item_id"), slot.getLong("item_revision"),
            if (slot.isNull("generation")) null else slot.getString("generation"),
            if (slot.isNull("completion_event_id")) null else slot.getString("completion_event_id"),
            if (slot.isNull("completion_day")) null else slot.getLong("completion_day"))
    }
    return PlannedJourney(JourneyPlan(id, json.getString("course_id"), json.getLong("day"),
        json.getString("activity"), slots.size), slots)
}
