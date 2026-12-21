package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.data.profile.MAX_FREQUENCY
import com.nullnumber1.aifit.core.data.profile.MIN_FREQUENCY
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.defaultsFor
import com.nullnumber1.aifit.core.ui.place.startingInventory

/** Steps of the first-run flow, in the order they are shown. */
enum class OnboardingStep {
  About,
  Frequency,
  Places,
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
  /** Drafts of the stored places; an unfinished draft never reaches storage. */
  val places: List<PlaceDraft> = emptyList(),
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
        OnboardingStep.Frequency -> frequency != null && frequency in MIN_FREQUENCY..MAX_FREQUENCY
        OnboardingStep.Places -> places.isNotEmpty() && places.all { it.name.isNotBlank() }
        OnboardingStep.Coach -> true
      }

  /** Coach settings are optional during onboarding and can be filled in Settings later. */
  val aiReady: Boolean
    get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
}

/** New places start from the shared F2/F17 defaults; the type choice reapplies them. */
internal fun newPlaceDraft(id: String, type: PlaceType = PlaceType.Gym) =
  PlaceDraft(
    id = id,
    name = "",
    type = type,
    weatherMatters = defaultsFor(type),
    inventory = startingInventory(type),
  )
