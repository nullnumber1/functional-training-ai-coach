package com.nullnumber1.aifit.features.checkin

import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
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

    /** One read of places, portable items and the history behind their defaults (F3). */
    data class OptionsLoaded(
      val places: List<Place>,
      val carriedPool: Set<EquipmentRef>,
      val customNames: Map<String, String>,
      val lastCarried: Map<String, Set<EquipmentRef>>,
      val defaultPlaceId: String?,
    ) : Event

    data class PlaceSelected(val placeId: String) : Event

    data class CarriedToggled(val item: EquipmentRef) : Event

    data object Generate : Event
  }

  /** Invalid durations and energy levels leave the state untouched. */
  fun reduce(state: CheckinUiState, event: Event): CheckinUiState =
    when (event) {
      is Event.MinutesSelected -> minutesSelected(state, event.minutes)
      is Event.EnergySelected -> energySelected(state, event.energy)
      is Event.AreaToggled ->
        state.copy(
          soreAreas =
            if (event.area in state.soreAreas) state.soreAreas - event.area
            else state.soreAreas + event.area,
        )
      is Event.NoteChanged -> state.copy(note = event.note.limitFreeText())
      is Event.OptionsLoaded -> optionsLoaded(state, event)
      is Event.PlaceSelected -> placeSelected(state, event.placeId)
      is Event.CarriedToggled -> carriedToggled(state, event.item)
      Event.Generate -> state
    }

  private fun minutesSelected(state: CheckinUiState, minutes: Int): CheckinUiState =
    when (minutes) {
      SHORT_MINUTES,
      LONG_MINUTES -> state.copy(minutes = minutes)
      else -> state
    }

  private fun energySelected(state: CheckinUiState, energy: Int?): CheckinUiState =
    when (energy) {
      null -> if (state.energy == null) state else state.copy(energy = null)
      in MIN_ENERGY..MAX_ENERGY -> state.copy(energy = energy)
      else -> state
    }

  private fun optionsLoaded(state: CheckinUiState, event: Event.OptionsLoaded): CheckinUiState {
    val placeId = state.selectedPlaceId ?: event.defaultPlaceId
    val loaded =
      state.copy(
        places = event.places,
        carriedPool = event.carriedPool,
        customNames = event.customNames,
        lastCarried = event.lastCarried,
        selectedPlaceId = placeId,
      )
    return loaded.copy(carried = carriedFor(loaded, placeId))
  }

  private fun placeSelected(state: CheckinUiState, placeId: String): CheckinUiState =
    state.copy(selectedPlaceId = placeId, carried = carriedFor(state, placeId))

  private fun carriedToggled(state: CheckinUiState, item: EquipmentRef): CheckinUiState =
    when {
      !state.carriedVisible || item !in state.carriedPool -> state
      item in state.carried -> state.copy(carried = state.carried - item)
      else -> state.copy(carried = state.carried + item)
    }

  /** The default is what was carried to this place last time, except in the gym. */
  private fun carriedFor(state: CheckinUiState, placeId: String?): Set<EquipmentRef> =
    state.places
      .firstOrNull { it.id == placeId }
      ?.takeIf { it.type != PlaceType.Gym }
      ?.let { state.lastCarried[placeId].orEmpty().filter { it in state.carriedPool }.toSet() }
      ?: emptySet()
}
