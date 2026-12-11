package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.actualDurationMinutes
import java.time.ZoneId
import kotlin.time.toJavaInstant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Renders one layer-1 workout as a single line of compact JSON. Edits use the shared [EditDigest]
 * format with readable plan-diff lines: the full before/after plans are never sent twice.
 */
object WorkoutDigestRenderer {
  fun render(
    record: WorkoutRecord,
    zone: ZoneId,
    placeNames: Map<String, String> = emptyMap(),
  ): String {
    val date = (record.completedAt ?: record.createdAt).toJavaInstant().atZone(zone).toLocalDate()
    val placeId = record.placeId ?: record.checkin?.placeId
    val digest =
      WorkoutDigest(
        date = date.toString(),
        // A missing or unknown id is omitted; a raw id never reaches the model.
        place = placeId?.let(placeNames::get),
        status = record.status,
        // The plan estimate stays inside `plan`; this is the measured duration when it exists.
        durationMin = record.actualDurationMinutes(),
        checkin = record.checkin,
        plan = record.plan,
        edits = record.edits.map { it.digest() },
        setLogs = record.setLogs,
        metconResults = record.metconResults,
        completedBlocks = record.completedBlocks.sorted(),
        feedback = record.feedback,
      )
    return digestJson.encodeToString(WorkoutDigest.serializer(), digest)
  }
}

@Serializable
private data class WorkoutDigest(
  val date: String,
  @SerialName("place") val place: String? = null,
  val status: WorkoutStatus,
  @SerialName("duration_min") val durationMin: Int?,
  val checkin: Checkin?,
  val plan: WorkoutPlan,
  val edits: List<EditDigest>,
  @SerialName("set_logs") val setLogs: List<SetLog>,
  @SerialName("metcon_results") val metconResults: List<MetconResult>,
  @SerialName("completed_blocks") val completedBlocks: List<Int>,
  val feedback: Feedback?,
)
