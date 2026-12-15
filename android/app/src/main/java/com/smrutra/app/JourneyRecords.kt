package com.smrutra.app

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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
}
