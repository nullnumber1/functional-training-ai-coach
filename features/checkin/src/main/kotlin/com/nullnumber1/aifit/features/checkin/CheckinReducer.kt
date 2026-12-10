package com.nullnumber1.aifit.features.checkin

import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.LONG_MINUTES
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.MAX_ENERGY
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.MIN_ENERGY
import com.nullnumber1.aifit.features.checkin.CheckinUiState.Companion.SHORT_MINUTES

/** Pure reducer for the check-in screen. */
object CheckinReducer {

  /** User actions of the check-in screen. */
  sealed interface Event {
    data class MinutesSelected(val minutes: Int) : Event

    /** Passing null clears an optional energy selection. */
    data class EnergySelected(val energy: Int?) : Event

    data class AreaToggled(val area: BodyArea) : Event

    data class NoteChanged(val note: String) : Event

    data object Generate : Event
  }

  /** Invalid durations and energy levels leave the state untouched. */
  fun reduce(state: CheckinUiState, event: Event): CheckinUiState =
    when (event) {
      is Event.MinutesSelected ->
        when (event.minutes) {
          SHORT_MINUTES,
          LONG_MINUTES -> state.copy(minutes = event.minutes)
          else -> state
        }
      is Event.EnergySelected ->
        when (val energy = event.energy) {
          null -> if (state.energy == null) state else state.copy(energy = null)
          in MIN_ENERGY..MAX_ENERGY -> state.copy(energy = energy)
          else -> state
        }
      is Event.AreaToggled ->
        state.copy(
          soreAreas =
            if (event.area in state.soreAreas) state.soreAreas - event.area
            else state.soreAreas + event.area,
        )
      is Event.NoteChanged -> state.copy(note = event.note.limitFreeText())
      Event.Generate -> state
    }
}
