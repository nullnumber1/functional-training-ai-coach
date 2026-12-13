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

    /** Edits the answer of the current follow-up question before it is sent. */
    data class DebriefAnswerChanged(val answer: String) : Event

    /** Edits the weight of one done set directly in the review table. */
    data class ReviewKgChanged(val key: String, val kg: Double?) : Event

    /** Events below start a coroutine and are handled by the ViewModel. */
    data object Continue : Event

    data object SendAnswer : Event

    data object Enough : Event

    data object Retry : Event

    data object SaveWithoutDetails : Event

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
      is Event.DebriefAnswerChanged -> withAnswer(state, event.answer)
      is Event.ReviewKgChanged -> withKg(state, event.key, event.kg)
      Event.Continue,
      Event.SendAnswer,
      Event.Enough,
      Event.Retry,
      Event.SaveWithoutDetails,
      Event.Save -> state
    }

  private fun withAnswer(state: SummaryUiState, answer: String): SummaryUiState =
    when (val phase = state.debrief) {
      is DebriefUiState.Question ->
        state.copy(debrief = phase.copy(answer = answer.limitFreeText()))
      else -> state
    }

  private fun withKg(state: SummaryUiState, key: String, kg: Double?): SummaryUiState =
    when (val phase = state.debrief) {
      is DebriefUiState.Review ->
        state.copy(
          debrief =
            phase.copy(
              rows =
                phase.rows.map { row ->
                  if (row.key == key && row.editableKg) {
                    row.copy(actual = row.actual?.copy(kg = kg))
                  } else {
                    row
                  }
                },
            ),
        )
      else -> state
    }
}
