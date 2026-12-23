package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.defaultsFor
import com.nullnumber1.aifit.core.ui.place.startingInventory
import java.util.UUID

/** User actions of the onboarding flow. */
sealed interface OnboardingEvent {
  data class Seed(val value: String) : OnboardingEvent

  data class Frequency(val value: Int?) : OnboardingEvent

  data object AddPlace : OnboardingEvent

  data class RemovePlace(val id: String) : OnboardingEvent

  data class PlaceName(val id: String, val value: String) : OnboardingEvent

  data class PlaceTypeChanged(val id: String, val value: PlaceType) : OnboardingEvent

  data class PlaceWeatherChanged(val id: String, val value: Boolean) : OnboardingEvent

  data class PlaceEquipmentAdded(val id: String, val ref: EquipmentRef) : OnboardingEvent

  data class PlaceEquipmentRemoved(val id: String, val ref: EquipmentRef) : OnboardingEvent

  data class PlaceEquipmentStatus(
    val id: String,
    val ref: EquipmentRef,
    val status: EquipmentStatus,
  ) : OnboardingEvent

  data class PlaceInventoryNote(val id: String, val value: String) : OnboardingEvent

  data class BaseUrl(val value: String) : OnboardingEvent

  data class Model(val value: String) : OnboardingEvent

  data class ApiKey(val value: String) : OnboardingEvent

  data object ToggleKeyVisible : OnboardingEvent

  /** Gives up a download that waits for a connection; the form does not change. */
  data object CancelSpeechDownload : OnboardingEvent

  data object Next : OnboardingEvent

  data object Back : OnboardingEvent
}

/** Pure transition function: no I/O, no time, no mutation of the incoming state. */
object OnboardingReducer {
  fun reduce(state: OnboardingUiState, event: OnboardingEvent): OnboardingUiState =
    when (event) {
      is OnboardingEvent.CancelSpeechDownload -> state
      is OnboardingEvent.Seed -> state.copy(seed = event.value)
      is OnboardingEvent.Frequency -> state.copy(frequency = event.value)
      is OnboardingEvent.AddPlace,
      is OnboardingEvent.RemovePlace,
      is OnboardingEvent.PlaceName,
      is OnboardingEvent.PlaceTypeChanged,
      is OnboardingEvent.PlaceWeatherChanged,
      is OnboardingEvent.PlaceEquipmentAdded,
      is OnboardingEvent.PlaceEquipmentRemoved,
      is OnboardingEvent.PlaceEquipmentStatus,
      is OnboardingEvent.PlaceInventoryNote -> reducePlace(state, event)
      is OnboardingEvent.BaseUrl ->
        state.copy(
          baseUrl = event.value,
          baseUrlError = validateBaseUrlUi(event.value),
          connection = ConnectionCheckUi.Idle,
        )
      is OnboardingEvent.Model ->
        state.copy(model = event.value, connection = ConnectionCheckUi.Idle)
      is OnboardingEvent.ApiKey ->
        state.copy(apiKey = event.value, connection = ConnectionCheckUi.Idle)
      OnboardingEvent.ToggleKeyVisible -> state.copy(keyVisible = !state.keyVisible)
      OnboardingEvent.Next -> next(state)
      OnboardingEvent.Back -> back(state)
    }

  /** All place edits in one branch keeps [reduce] below the complexity limit. */
  private fun reducePlace(state: OnboardingUiState, event: OnboardingEvent): OnboardingUiState =
    when (event) {
      OnboardingEvent.AddPlace ->
        state.copy(places = state.places + newPlaceDraft(UUID.randomUUID().toString()))
      is OnboardingEvent.RemovePlace ->
        state.copy(places = state.places.filterNot { it.id == event.id })
      is OnboardingEvent.PlaceName ->
        editPlace(state, event.id) {
          it.copy(name = event.value, nameError = event.value.isBlank())
        }
      is OnboardingEvent.PlaceTypeChanged ->
        editPlace(state, event.id) { place ->
          place.copy(
            type = event.value,
            weatherMatters =
              if (place.weatherTouched) place.weatherMatters else defaultsFor(event.value),
            inventory =
              if (place.inventoryEdited) place.inventory else startingInventory(event.value),
          )
        }
      is OnboardingEvent.PlaceWeatherChanged ->
        editPlace(state, event.id) { it.copy(weatherMatters = event.value, weatherTouched = true) }
      is OnboardingEvent.PlaceEquipmentAdded ->
        editPlace(state, event.id) { place ->
          // Re-tapping a row already in the inventory is a no-op: its checked status stays.
          if (event.ref in place.inventory) {
            place
          } else {
            place.copy(
              inventory = place.inventory + (event.ref to EquipmentStatus.Unverified),
              inventoryEdited = true,
            )
          }
        }
      is OnboardingEvent.PlaceEquipmentRemoved ->
        editPlace(state, event.id) {
          it.copy(inventory = it.inventory - event.ref, inventoryEdited = true)
        }
      is OnboardingEvent.PlaceEquipmentStatus ->
        editPlace(state, event.id) {
          it.copy(inventory = it.inventory + (event.ref to event.status), inventoryEdited = true)
        }
      is OnboardingEvent.PlaceInventoryNote ->
        editPlace(state, event.id) { it.copy(inventoryNote = event.value) }
      else -> state
    }

  private fun editPlace(
    state: OnboardingUiState,
    id: String,
    change: (PlaceDraft) -> PlaceDraft,
  ): OnboardingUiState =
    state.copy(places = state.places.map { if (it.id == id) change(it) else it })

  private fun next(state: OnboardingUiState): OnboardingUiState =
    if (!state.canContinue) {
      state
    } else {
      OnboardingStep.entries.getOrNull(state.step.ordinal + 1)?.let { state.copy(step = it) }
        ?: state
    }

  private fun back(state: OnboardingUiState): OnboardingUiState =
    OnboardingStep.entries.getOrNull(state.step.ordinal - 1)?.let { state.copy(step = it) } ?: state
}
