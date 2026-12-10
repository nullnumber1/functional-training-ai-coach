package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus

/** Steps of the first-run flow, in the order they are shown. */
enum class OnboardingStep {
  About,
  Frequency,
  Equipment,
  Coach,
}

/** Why a provider connection check failed; the UI renders a message per kind. */
enum class ConnectionFailure {
  Offline,
  Timeout,
  Unauthorized,
  RateLimited,
  Rejected,
  Server,
  InvalidAnswer,
}

/** State of the "Test connection" action. */
sealed interface ConnectionCheckUi {
  data object Idle : ConnectionCheckUi

  data object Checking : ConnectionCheckUi

  data object Ok : ConnectionCheckUi

  data class Failed(val kind: ConnectionFailure) : ConnectionCheckUi
}

/** Immutable state of the onboarding flow; the host owns it and sends [OnboardingEvent]s. */
data class OnboardingUiState(
  val step: OnboardingStep = OnboardingStep.About,
  val seed: String = "",
  val frequency: Int? = null,
  val equipment: Map<Equipment, EquipmentStatus> = emptyMap(),
  val baseUrl: String = "",
  /** Set while the value is invalid; the Coach field shows the matching reason. */
  val baseUrlError: OnboardingBaseUrlError? = null,
  val model: String = "",
  val apiKey: String = "",
  val keyVisible: Boolean = false,
  val connection: ConnectionCheckUi = ConnectionCheckUi.Idle,
  val saving: Boolean = false,
) {
  /** The last step has no next one: the host calls `onFinish` instead of advancing. */
  val canContinue: Boolean
    get() =
      when (step) {
        OnboardingStep.About -> seed.isNotBlank()
        OnboardingStep.Frequency -> frequency != null
        OnboardingStep.Equipment -> true
        OnboardingStep.Coach -> true
      }

  /** Coach settings are optional during onboarding and can be filled in Settings later. */
  val aiReady: Boolean
    get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
}
