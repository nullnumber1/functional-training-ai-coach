package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.displayName
import com.nullnumber1.aifit.core.model.history.BodyArea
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
    customNames: Map<String, String> = emptyMap(),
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
        checkin = record.checkin?.let { CheckinDigest.from(it, customNames) },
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
  val checkin: CheckinDigest?,
  val plan: WorkoutPlan,
  val edits: List<EditDigest>,
  @SerialName("set_logs") val setLogs: List<SetLog>,
  @SerialName("metcon_results") val metconResults: List<MetconResult>,
  @SerialName("completed_blocks") val completedBlocks: List<Int>,
  val feedback: Feedback?,
)

/**
 * The facts of a check-in that matter to the model, without the raw place id. Carried items are
 * rendered by name with the same rules as the Place section; unknown custom ids are dropped.
 */
@Serializable
internal data class CheckinDigest(
  val minutes: Int,
  val energy: Int?,
  @SerialName("sore_areas") val soreAreas: List<BodyArea>,
  val note: String?,
  val carried: List<String>? = null,
) {
  companion object {
    fun from(checkin: Checkin, customNames: Map<String, String>): CheckinDigest =
      CheckinDigest(
        minutes = checkin.minutes,
        energy = checkin.energy,
        soreAreas = checkin.soreAreas,
        note = checkin.note,
        carried =
          checkin.carried
            .mapNotNull { ref ->
              when (ref) {
                is EquipmentRef.BuiltIn -> ref.equipment.displayName()
                is EquipmentRef.Custom -> customNames[ref.id]
              }
            }
            .sorted()
            .takeIf { it.isNotEmpty() },
      )
  }
}
