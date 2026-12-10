package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.planDiff
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** One digest format for history workouts and the edits of the workout being reworked. */
internal val digestJson: Json = Json { explicitNulls = false }

/** A compact edit: the full before/after plans are never sent twice. */
@Serializable
internal data class EditDigest(
  val source: EditSource,
  @SerialName("feedback_text") val feedbackText: String?,
  val changes: List<String>,
)

internal fun Edit.digest(): EditDigest = EditDigest(source, feedbackText, planDiff(before, after))
