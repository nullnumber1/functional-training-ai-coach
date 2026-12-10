package com.nullnumber1.aifit.features.onboarding

import com.nullnumber1.aifit.core.data.settings.AiBaseUrlError
import com.nullnumber1.aifit.core.data.settings.validateAiBaseUrl

/** UI form of the shared base URL check, kept separate from the domain error type. */
enum class OnboardingBaseUrlError {
  Empty,
  NotHttps,
  Malformed,
}

internal fun validateBaseUrlUi(value: String): OnboardingBaseUrlError? =
  when (validateAiBaseUrl(value)) {
    null -> null
    AiBaseUrlError.Empty -> OnboardingBaseUrlError.Empty
    AiBaseUrlError.NotHttps -> OnboardingBaseUrlError.NotHttps
    AiBaseUrlError.Malformed -> OnboardingBaseUrlError.Malformed
  }

/** Binds the shared base URL check to the Coach step's error strings. */
internal fun OnboardingBaseUrlError.labelRes(): Int =
  when (this) {
    OnboardingBaseUrlError.Empty -> R.string.onboarding_coach_base_url_error_empty
    OnboardingBaseUrlError.NotHttps -> R.string.onboarding_coach_base_url_error_https
    OnboardingBaseUrlError.Malformed -> R.string.onboarding_coach_base_url_error_malformed
  }
