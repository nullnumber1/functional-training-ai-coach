package com.nullnumber1.aifit.core.model.history

import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.time.Instant
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Who produced an [Edit]: the owner or the AI in response to a feedback line (F6). */
@Serializable
enum class EditSource {
  @SerialName("manual") Manual,
  @SerialName("ai_feedback") AiFeedback,
}

/** One saved "before -> after" change to a workout plan (F6). */
@Serializable
data class Edit(
  val at: Instant,
  val source: EditSource,
  @SerialName("feedback_text") val feedbackText: String?,
  val before: WorkoutPlan,
  val after: WorkoutPlan,
)
