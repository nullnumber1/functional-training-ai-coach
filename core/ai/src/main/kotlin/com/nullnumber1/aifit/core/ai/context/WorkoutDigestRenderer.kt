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
import com.nullnumber1.aifit.core.model.history.runSessionCaption
import java.time.ZoneId
import kotlin.time.toJavaInstant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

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
        // Check-in facts are flattened with digest-specific keys: no model-shaped nested object,
        // no raw place id and no custom item id ever reaches the model.
        timeMin = record.checkin?.minutes,
        energy = record.checkin?.energy,
        sore = record.checkin?.soreAreas?.map { it.serialName() },
        comment = record.checkin?.note,
        brought = record.checkin?.let { carriedNames(it, customNames) },
        plan = record.plan,
        edits = record.edits.map { it.digest() },
        setLogs = record.setLogs,
        metconResults = record.metconResults,
        completedBlocks = record.completedBlocks.sorted(),
        feedback = record.feedback,
        runSession = record.runSessionCaption(),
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
  @SerialName("time_min") val timeMin: Int?,
  val energy: Int?,
  val sore: List<String>? = null,
  val comment: String?,
  @SerialName("brought") val brought: List<String>? = null,
  val plan: WorkoutPlan,
  val edits: List<EditDigest>,
  @SerialName("set_logs") val setLogs: List<SetLog>,
  @SerialName("metcon_results") val metconResults: List<MetconResult>,
  @SerialName("completed_blocks") val completedBlocks: List<Int>,
  val feedback: Feedback?,
  /** Compact caption of a run session with its manual fact (F18, 5.3). */
  @SerialName("run_session") val runSession: String? = null,
)

/**
 * Names of the items carried into a session, using the same rules as the Place section: built-ins
 * by display name, custom items by pool name, unknown ids dropped.
 */
private fun carriedNames(
  checkin: Checkin,
  customNames: Map<String, String>,
): List<String>? =
  checkin.carried
    .mapNotNull { ref ->
      when (ref) {
        is EquipmentRef.BuiltIn -> ref.equipment.displayName()
        is EquipmentRef.Custom -> customNames[ref.id]
      }
    }
    .sorted()
    .takeIf { it.isNotEmpty() }

/** Use the `@SerialName` value so a digest and a check-in section speak the same language. */
private fun BodyArea.serialName(): String = BodyArea.serializer().descriptor.getElementName(ordinal)
