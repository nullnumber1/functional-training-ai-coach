package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MAX_EFFORT
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MIN_EFFORT

/** Pure reducer for the workout summary screen (F10). */
object SummaryReducer {

  /** User actions of the summary screen. */
  sealed interface Event {
    /** Overall effort in [MIN_EFFORT]..[MAX_EFFORT]; 0 clears the selection. */
    data class EffortChanged(val effort: Int) : Event

    /** Rating of the block at [index]; null clears it. */
    data class BlockRatingChanged(val index: Int, val rating: BlockRating?) : Event

    data class HowItWentChanged(val howItWent: String) : Event

    data object Save : Event
  }

  /** Invalid effort values and block indices leave the state untouched. */
  fun reduce(state: SummaryUiState, event: Event): SummaryUiState =
    when (event) {
      is Event.EffortChanged ->
        when (event.effort) {
          0 -> state.copy(effort = null)
          in MIN_EFFORT..MAX_EFFORT -> state.copy(effort = event.effort)
          else -> state
        }
      is Event.BlockRatingChanged ->
        if (event.index in state.blocks.indices) {
          state.copy(
            blocks =
              state.blocks.mapIndexed { index, block ->
                if (index == event.index) block.copy(rating = event.rating) else block
              },
          )
        } else {
          state
        }
      is Event.HowItWentChanged -> state.copy(howItWent = event.howItWent.limitFreeText())
      Event.Save -> state
    }
}
