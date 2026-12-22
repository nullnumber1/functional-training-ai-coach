package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating

/** One block of the finished workout and its optional rating (F10). */
data class BlockSummary(
  val title: String,
  val rating: BlockRating? = null,
  val kind: BlockKind? = null,
)

/** Immutable state of the workout summary screen (F10). Only the effort is required. */
data class SummaryUiState(
  val workoutTitle: String,
  val blocks: List<BlockSummary> = emptyList(),
  val effort: Int? = null,
  val howItWent: String = "",
  /** Null until the debrief starts; the phase drives the actions below the note (F19). */
  val debrief: DebriefUiState? = null,
  /** With the stored title it decides whether the headline is the localized free run. */
  val isRunSession: Boolean = false,
) {
  /** Feedback can be saved as soon as the overall effort is selected. */
  val canSave: Boolean
    get() = effort != null

  companion object {
    const val MIN_EFFORT = 1
    const val MAX_EFFORT = 10
  }
}
