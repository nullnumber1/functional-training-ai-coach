package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.BlockRatingsSerializer
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the owner's export kept after the review: the written facts and the effort feedback. */
@Serializable
internal data class SavedDebrief(
  @SerialName("set_logs") val setLogs: List<SetLog>,
  @SerialName("metcon_results") val metconResults: List<MetconResult>,
  val effort: Int,
  @SerialName("block_ratings")
  @Serializable(with = BlockRatingsSerializer::class)
  val blockRatings: Map<Int, BlockRating>,
)

/**
 * First real owner debrief, kept verbatim as an extraction sample (F19): the exported plan, the
 * dictated text, the model answer and the facts saved after the review. On-device recognition wrote
 * "если" where the owner said "EMOM"; the text stays exactly as recognized. The answer to the
 * follow-up question is not stored, so the 20 kg row load it gave is visible only in the recorded
 * answer and the saved facts.
 */
internal object OwnerDebriefSample {
  val plan: WorkoutPlan = Json.decodeFromString(resource("plan.json"))
  val text: String = resource("debrief.txt").trim()
  val exchange: DebriefExchange = DebriefExchange(text)

  /** The AMRAP was the only timed block and its timer draft was not kept. */
  val timerDrafts: List<MetconResult> = emptyList()

  /** The recorded answer, already including the row load that came from the follow-up answer. */
  val modelAnswerJson: String = resource("model-answer.json")

  val saved: SavedDebrief = Json.decodeFromString(resource("saved.json"))

  private fun resource(name: String): String =
    checkNotNull(OwnerDebriefSample::class.java.getResource("/debrief/owner-sample/$name")) {
        "Missing owner debrief sample: $name"
      }
      .readText()
}
