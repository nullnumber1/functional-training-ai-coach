package com.nullnumber1.aifit.core.data.settings

import com.nullnumber1.aifit.core.model.Source
import kotlinx.coroutines.flow.Flow

/**
 * Application settings in DataStore; the AI key is delegated to [AiKeyStore] and the app language
 * to [AppLocaleSource].
 */
interface SettingsRepository : AppLocaleSource {
  val appearance: Flow<AppearanceSettings>

  suspend fun setAppearance(value: AppearanceSettings)

  val ai: Flow<AiSettings>

  /** Stores a trimmed base URL and model; blank values are rejected. */
  suspend fun setAiEndpoint(baseUrl: String, model: String)

  /** Stores a budget in 2_000..200_000 tokens; other values are rejected. */
  suspend fun setTokenBudget(tokens: Int)

  suspend fun apiKey(): String?

  /** Stores a trimmed key; a blank key is rejected. */
  suspend fun setApiKey(key: String)

  suspend fun clearApiKey()

  val onboardingCompleted: Flow<Boolean>

  /** Marks the onboarding as completed. */
  suspend fun setOnboardingCompleted()

  /**
   * Attribution sources of the bundled i18n layer, read off the main thread. A failure is returned
   * to the caller instead of being hidden as an empty list; absent bindings have no sources.
   */
  suspend fun sources(): Result<List<Source>> = Result.success(emptyList())
}
