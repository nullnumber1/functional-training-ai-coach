package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Lifecycle of a stored workout (requirements §6). */
@Serializable
enum class WorkoutStatus {
  @SerialName("generated") Generated,
  @SerialName("in_progress") InProgress,
  @SerialName("completed") Completed,
  @SerialName("cancelled") Cancelled,
}

/** A stored session: the generated plan together with its check-in, edits, facts and feedback. */
@Serializable
@SerialName("workout_record")
data class WorkoutRecord(
  val id: String,
  @SerialName("created_at") val createdAt: Instant,
  val status: WorkoutStatus,
  val checkin: Checkin?,
  val plan: WorkoutPlan,
  @SerialName("prompt_version") val promptVersion: Int,
  val edits: List<Edit>,
  @SerialName("set_logs") val setLogs: List<SetLog>,
  @SerialName("metcon_results") val metconResults: List<MetconResult>,
  val feedback: Feedback?,
  @SerialName("completed_at") val completedAt: Instant?,
  /** Zero-based indices of blocks the owner marked as done (F8). Absent in older files. */
  @SerialName("completed_blocks") val completedBlocks: Set<Int> = emptySet(),
  /** Wall-clock start of the session, stamped once when it goes in progress. Absent in old data. */
  @SerialName("started_at") val startedAt: Instant? = null,
  /** Place of the session, even when there was no check-in (F9, F17). Absent in old data. */
  @SerialName("place_id") val placeId: String? = null,
  /** The debrief text was saved offline; its facts are still waiting for extraction (F19). */
  @SerialName("debrief_pending") val debriefPending: Boolean = false,
) {
  init {
    require(completedBlocks.all { it >= 0 }) {
      "WorkoutRecord.completedBlocks must be non-negative, got $completedBlocks"
    }
    if (status == WorkoutStatus.Completed) {
      require(completedAt != null) { "Completed WorkoutRecord requires completedAt" }
      require(feedback != null) { "Completed WorkoutRecord requires feedback" }
    } else {
      require(feedback == null) {
        "WorkoutRecord.feedback is only allowed for completed, got $status"
      }
      require(completedAt == null) {
        "WorkoutRecord.completedAt is only allowed for completed, got $status"
      }
    }
  }
}
