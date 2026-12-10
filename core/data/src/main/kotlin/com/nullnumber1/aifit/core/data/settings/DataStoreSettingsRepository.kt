package com.nullnumber1.aifit.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.nullnumber1.aifit.core.model.Source
import java.net.URI
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

private const val APPEARANCE_MODE = "appearance_mode"
private const val APPEARANCE_PURE_BLACK = "appearance_pure_black"
private const val APPEARANCE_DYNAMIC_COLOR = "appearance_dynamic_color"
private const val APPEARANCE_PALETTE = "appearance_palette"
private const val AI_BASE_URL = "ai_base_url"
private const val AI_MODEL = "ai_model"
private const val AI_TOKEN_BUDGET = "ai_token_budget"
private const val ONBOARDING_COMPLETED = "onboarding_completed"
private const val MIN_TOKEN_BUDGET = 2_000
private const val MAX_TOKEN_BUDGET = 200_000

private val appearanceModeKey = stringPreferencesKey(APPEARANCE_MODE)
private val pureBlackKey = booleanPreferencesKey(APPEARANCE_PURE_BLACK)
private val dynamicColorKey = booleanPreferencesKey(APPEARANCE_DYNAMIC_COLOR)
private val paletteKey = stringPreferencesKey(APPEARANCE_PALETTE)
private val baseUrlKey = stringPreferencesKey(AI_BASE_URL)
private val modelKey = stringPreferencesKey(AI_MODEL)
private val tokenBudgetKey = intPreferencesKey(AI_TOKEN_BUDGET)
private val onboardingCompletedKey = booleanPreferencesKey(ONBOARDING_COMPLETED)

private fun requireHttpsUrl(value: String) {
  val uri = runCatching { URI(value) }.getOrNull()
  require(uri != null && uri.scheme == "https" && !uri.host.isNullOrEmpty()) {
    "Base URL must be an absolute https URL with a host."
  }
}

/** DataStore-backed [SettingsRepository]. The AI key is only ever passed to [keyStore]. */
class DataStoreSettingsRepository(
  private val dataStore: DataStore<Preferences>,
  private val keyStore: AiKeyStore,
  private val loadSources: suspend () -> Result<List<Source>> = { Result.success(emptyList()) },
  private val appLocaleSource: AppLocaleSource = NoAppLocales,
) : SettingsRepository, AppLocaleSource by appLocaleSource {

  override val appearance: Flow<AppearanceSettings> =
    dataStore.data.map { preferences ->
      val mode =
        preferences[appearanceModeKey]?.let { stored ->
          ThemeModeSetting.entries.firstOrNull { it.name == stored }
        }
      val palette =
        preferences[paletteKey]?.let { stored ->
          PaletteSetting.entries.firstOrNull { it.name == stored }
        }
      AppearanceSettings(
        mode = mode ?: ThemeModeSetting.System,
        pureBlack = preferences[pureBlackKey] ?: false,
        dynamicColor = preferences[dynamicColorKey] ?: false,
        palette = palette ?: PaletteSetting.Classic,
      )
    }

  override suspend fun setAppearance(value: AppearanceSettings) {
    dataStore.edit { preferences ->
      preferences[appearanceModeKey] = value.mode.name
      preferences[pureBlackKey] = value.pureBlack
      preferences[dynamicColorKey] = value.dynamicColor
      preferences[paletteKey] = value.palette.name
    }
  }

  override val ai: Flow<AiSettings> =
    combine(dataStore.data, keyStore.hasKey) { preferences, hasKey ->
      AiSettings(
        baseUrl = preferences[baseUrlKey] ?: AiDefaults.BASE_URL,
        model = preferences[modelKey] ?: AiDefaults.MODEL,
        tokenBudget =
          preferences[tokenBudgetKey]?.coerceIn(MIN_TOKEN_BUDGET, MAX_TOKEN_BUDGET)
            ?: AiDefaults.TOKEN_BUDGET,
        hasKey = hasKey,
      )
    }

  override suspend fun setAiEndpoint(baseUrl: String, model: String) {
    val trimmedBaseUrl = baseUrl.trim()
    require(trimmedBaseUrl.isNotEmpty()) { "Base URL must not be blank." }
    requireHttpsUrl(trimmedBaseUrl)
    val trimmedModel = model.trim()
    require(trimmedModel.isNotEmpty()) { "Model must not be blank." }
    dataStore.edit { preferences ->
      preferences[baseUrlKey] = trimmedBaseUrl
      preferences[modelKey] = trimmedModel
    }
  }

  override suspend fun setTokenBudget(tokens: Int) {
    require(tokens in MIN_TOKEN_BUDGET..MAX_TOKEN_BUDGET) {
      "Token budget must be in $MIN_TOKEN_BUDGET..$MAX_TOKEN_BUDGET."
    }
    dataStore.edit { preferences -> preferences[tokenBudgetKey] = tokens }
  }

  override suspend fun apiKey(): String? = keyStore.read()

  override suspend fun setApiKey(key: String) {
    val trimmedKey = key.trim()
    require(trimmedKey.isNotEmpty()) { "API key must not be blank." }
    keyStore.write(trimmedKey)
  }

  override suspend fun clearApiKey() = keyStore.clear()

  override suspend fun sources(): Result<List<Source>> = loadSources()

  override val onboardingCompleted: Flow<Boolean> =
    dataStore.data.map { preferences -> preferences[onboardingCompletedKey] ?: false }

  override suspend fun setOnboardingCompleted() {
    dataStore.edit { preferences -> preferences[onboardingCompletedKey] = true }
  }
}
