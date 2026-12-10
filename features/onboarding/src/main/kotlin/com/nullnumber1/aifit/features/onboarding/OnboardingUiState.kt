package com.nullnumber1.aifit.features.onboarding

import android.os.Bundle
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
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

/**
 * Saved-state Saver for the form. The API key is deliberately excluded: saved state goes to
 * system_server and task snapshots, so the user re-enters it after recreation. Transient state
 * (connection result, saving, key visibility) is restored to its defaults.
 */
val OnboardingUiStateSaver: Saver<MutableState<OnboardingUiState>, Bundle> =
  Saver(
    save = { holder ->
      val state = holder.value
      Bundle().apply {
        putString(STEP, state.step.name)
        putString(SEED, state.seed)
        putBoolean(HAS_FREQUENCY, state.frequency != null)
        state.frequency?.let { putInt(FREQUENCY, it) }
        putStringArrayList(
          EQUIPMENT,
          ArrayList(state.equipment.map { "${it.key.name}|${it.value.name}" }),
        )
        putString(BASE_URL, state.baseUrl)
        putString(MODEL, state.model)
      }
    },
    restore = { bundle ->
      val equipment = Equipment.entries.associateWith { EquipmentStatus.Unverified }.toMutableMap()
      bundle.getStringArrayList(EQUIPMENT)?.forEach { entry ->
        val parts = entry.split('|')
        if (parts.size == 2) {
          val item = Equipment.entries.firstOrNull { it.name == parts[0] }
          val status = EquipmentStatus.entries.firstOrNull { it.name == parts[1] }
          if (item != null && status != null) equipment[item] = status
        }
      }
      mutableStateOf(
        OnboardingUiState(
          step =
            OnboardingStep.entries.firstOrNull { it.name == bundle.getString(STEP) }
              ?: OnboardingStep.About,
          seed = bundle.getString(SEED).orEmpty(),
          frequency =
            if (bundle.getBoolean(HAS_FREQUENCY, false)) bundle.getInt(FREQUENCY) else null,
          equipment = equipment,
          baseUrl = bundle.getString(BASE_URL).orEmpty(),
          baseUrlError =
            bundle.getString(BASE_URL)?.takeIf { it.isNotBlank() }?.let(::validateBaseUrlUi),
          model = bundle.getString(MODEL).orEmpty(),
        ),
      )
    },
  )

private const val STEP = "onboarding_step"
private const val SEED = "onboarding_seed"
private const val HAS_FREQUENCY = "onboarding_has_frequency"
private const val FREQUENCY = "onboarding_frequency"
private const val EQUIPMENT = "onboarding_equipment"
private const val BASE_URL = "onboarding_base_url"
private const val MODEL = "onboarding_model"
