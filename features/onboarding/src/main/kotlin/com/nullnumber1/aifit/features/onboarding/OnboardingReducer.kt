package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus as Availability

/** User actions of the onboarding flow. */
sealed interface OnboardingEvent {
  data class Seed(val value: String) : OnboardingEvent

  data class Frequency(val value: Int) : OnboardingEvent

  data class EquipmentStatus(val equipment: Equipment, val status: Availability) : OnboardingEvent

  data class BaseUrl(val value: String) : OnboardingEvent

  data class Model(val value: String) : OnboardingEvent

  data class ApiKey(val value: String) : OnboardingEvent

  data object ToggleKeyVisible : OnboardingEvent

  data object Next : OnboardingEvent

  data object Back : OnboardingEvent
}

/** Pure transition function: no I/O, no time, no mutation of the incoming state. */
object OnboardingReducer {
  fun reduce(state: OnboardingUiState, event: OnboardingEvent): OnboardingUiState =
    when (event) {
      is OnboardingEvent.Seed -> state.copy(seed = event.value)
      is OnboardingEvent.Frequency -> state.copy(frequency = event.value)
      is OnboardingEvent.EquipmentStatus ->
        state.copy(equipment = state.equipment + (event.equipment to event.status))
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
