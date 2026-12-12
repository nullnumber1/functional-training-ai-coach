package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_NAME
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.isOutdoors
import java.util.UUID
import kotlinx.serialization.Serializable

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

/**
 * One place being edited in onboarding (F1, F17). Kept separate from the stored [Place] so an
 * unfinished draft never reaches storage. [id] is stable before the first save.
 */
@Serializable
data class PlaceDraftUi(
  val id: String,
  val name: String,
  val type: PlaceType,
  val weatherMatters: Boolean,
  val inventory: Map<EquipmentRef, EquipmentStatus> = emptyMap(),
) {
  /** A blank draft name never reaches storage. */
  fun asPlace(): Place =
    Place(
      id = id,
      name = name.trim(),
      type = type,
      inventory = inventory,
      weatherMatters = weatherMatters,
    )
}

internal fun newPlaceDraft(name: String): PlaceDraftUi =
  PlaceDraftUi(
    id = UUID.randomUUID().toString(),
    name = name,
    type = PlaceType.Gym,
    weatherMatters = false,
  )

/** The migrated Gym place carries the legacy inventory into the new place model (F17). */
internal fun migratedGymPlace(inventory: Map<EquipmentRef, EquipmentStatus>): PlaceDraftUi =
  PlaceDraftUi(
    id = DEFAULT_PLACE_ID,
    name = DEFAULT_PLACE_NAME,
    type = PlaceType.Gym,
    weatherMatters = PlaceType.Gym.isOutdoors,
    inventory = inventory,
  )

/** Immutable state of the onboarding flow; the host owns it and sends [OnboardingEvent]s. */
data class OnboardingUiState(
  val step: OnboardingStep = OnboardingStep.About,
  val seed: String = "",
  val frequency: Int? = null,
  val places: List<PlaceDraftUi> = emptyList(),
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
        OnboardingStep.Places -> places.isNotEmpty() && places.all { it.name.isNotBlank() }
        OnboardingStep.Coach -> true
      }

  /** Coach settings are optional during onboarding and can be filled in Settings later. */
  val aiReady: Boolean
    get() = baseUrl.isNotBlank() && model.isNotBlank() && apiKey.isNotBlank()
}
