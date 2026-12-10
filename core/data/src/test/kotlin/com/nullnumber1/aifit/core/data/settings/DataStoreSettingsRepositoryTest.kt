package com.nullnumber1.aifit.core.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.rules.TemporaryFolder

class DataStoreSettingsRepositoryTest {
  @get:Rule val tmpFolder = TemporaryFolder()

  private class InMemoryAiKeyStore : AiKeyStore {
    private val stored = MutableStateFlow<String?>(null)
    override val hasKey: Flow<Boolean> = stored.map { it != null }

    override suspend fun read(): String? = stored.value

    override suspend fun write(key: String) {
      stored.value = key
    }

    override suspend fun clear() {
      stored.value = null
    }
  }

  private fun TestScope.newRepository():
    Triple<DataStoreSettingsRepository, InMemoryAiKeyStore, DataStore<Preferences>> {
    val keyStore = InMemoryAiKeyStore()
    val dataStore: DataStore<Preferences> =
      PreferenceDataStoreFactory.create(scope = backgroundScope) {
        tmpFolder.newFile("t.preferences_pb")
      }
    return Triple(DataStoreSettingsRepository(dataStore, keyStore), keyStore, dataStore)
  }

  @Test
  fun `defaults come from AiDefaults and empty key store`() = runTest {
    assertEquals("https://api.anthropic.com/v1/", AiDefaults.BASE_URL)
    assertEquals("claude-sonnet-5-5", AiDefaults.MODEL)
    assertEquals(16_000, AiDefaults.TOKEN_BUDGET)

    val repository = newRepository().first
    assertEquals(AppearanceSettings(), repository.appearance.first())
    assertEquals(
      AiSettings(AiDefaults.BASE_URL, AiDefaults.MODEL, AiDefaults.TOKEN_BUDGET, false),
      repository.ai.first(),
    )
    assertNull(repository.apiKey())
    assertFalse(repository.onboardingCompleted.first())
  }

  @Test
  fun `every appearance field is written and read`() = runTest {
    val repository = newRepository().first
    val value =
      AppearanceSettings(
        ThemeModeSetting.Dark,
        pureBlack = true,
        dynamicColor = true,
        palette = PaletteSetting.Neon,
      )
    repository.setAppearance(value)
    assertEquals(value, repository.appearance.first())

    repository.setAppearance(AppearanceSettings(ThemeModeSetting.Light))
    assertEquals(AppearanceSettings(ThemeModeSetting.Light), repository.appearance.first())
  }

  @Test
  fun `every palette survives a round trip`() = runTest {
    val repository = newRepository().first
    PaletteSetting.entries.forEach { palette ->
      repository.setAppearance(AppearanceSettings(palette = palette))
      assertEquals(palette, repository.appearance.first().palette)
    }
  }

  @Test
  fun `unknown or missing palette falls back to Classic`() = runTest {
    val (repository, _, dataStore) = newRepository()
    val paletteKey = stringPreferencesKey("appearance_palette")

    dataStore.edit { it[paletteKey] = "Holographic" }
    assertEquals(PaletteSetting.Classic, repository.appearance.first().palette)

    // An older record has the other appearance keys but no palette key at all.
    dataStore.edit { preferences ->
      preferences.remove(paletteKey)
      preferences[stringPreferencesKey("appearance_mode")] = ThemeModeSetting.Dark.name
    }
    val stored = repository.appearance.first()
    assertEquals(ThemeModeSetting.Dark, stored.mode)
    assertEquals(PaletteSetting.Classic, stored.palette)
  }

  @Test
  fun `AI endpoint is trimmed and blank values are rejected`() = runTest {
    val repository = newRepository().first
    repository.setAiEndpoint("  https://synthetic.example/v1/  ", "  synthetic-model  ")
    val written = repository.ai.first()
    assertEquals("https://synthetic.example/v1/", written.baseUrl)
    assertEquals("synthetic-model", written.model)

    assertFailsWith<IllegalArgumentException> { repository.setAiEndpoint(" ", "model") }
    assertFailsWith<IllegalArgumentException> { repository.setAiEndpoint("url", "  ") }
    assertEquals(written, repository.ai.first())
  }

  @Test
  fun `AI endpoint requires an absolute https URL with a host`() = runTest {
    val repository = newRepository().first
    repository.setAiEndpoint("https://synthetic.example/v1/", "synthetic-model")
    val written = repository.ai.first()

    for (invalid in
      listOf(
        "http://synthetic.example/v1/",
        "ftp://synthetic.example/v1/",
        "synthetic.example/v1",
        "https://",
        "not a url",
      )) {
      assertFailsWith<IllegalArgumentException> { repository.setAiEndpoint(invalid, "model") }
    }
    assertEquals(written, repository.ai.first())
  }

  @Test
  fun `AI endpoint accepts an uppercase https scheme and stores it lowercase`() = runTest {
    val repository = newRepository().first

    repository.setAiEndpoint("  HTTPS://synthetic.example/v1/  ", "synthetic-model")

    assertEquals("https://synthetic.example/v1/", repository.ai.first().baseUrl)
  }

  @Test
  fun `token budget accepts both boundaries`() = runTest {
    val repository = newRepository().first
    repository.setTokenBudget(2_000)
    assertEquals(2_000, repository.ai.first().tokenBudget)
    repository.setTokenBudget(200_000)
    assertEquals(200_000, repository.ai.first().tokenBudget)
  }

  @Test
  fun `token budget outside range is rejected`() = runTest {
    val repository = newRepository().first
    repository.setTokenBudget(16_001)
    for (invalid in listOf(1_999, 200_001, 0, -1)) {
      assertFailsWith<IllegalArgumentException> { repository.setTokenBudget(invalid) }
    }
    assertEquals(16_001, repository.ai.first().tokenBudget)
  }

  @Test
  fun `corrupt token budget is clamped on read`() = runTest {
    val (repository, _, dataStore) = newRepository()
    // Keys mirror the on-disk names so the test can inject values setTokenBudget would reject.
    val budgetKey = intPreferencesKey("ai_token_budget")

    dataStore.edit { it[budgetKey] = 1_999 }
    assertEquals(2_000, repository.ai.first().tokenBudget)

    dataStore.edit { it[budgetKey] = 200_001 }
    assertEquals(200_000, repository.ai.first().tokenBudget)
  }

  @Test
  fun `unknown appearance mode falls back to System`() = runTest {
    val (repository, _, dataStore) = newRepository()
    val modeKey = stringPreferencesKey("appearance_mode")

    dataStore.edit { it[modeKey] = "Holographic" }
    assertEquals(ThemeModeSetting.System, repository.appearance.first().mode)
  }

  @Test
  fun `API key is trimmed and blank keys are rejected`() = runTest {
    val (repository, keyStore) = newRepository()
    repository.setApiKey("  sk-test-synthetic  ")
    assertEquals("sk-test-synthetic", repository.apiKey())
    assertEquals("sk-test-synthetic", keyStore.read())

    assertFailsWith<IllegalArgumentException> { repository.setApiKey("  ") }
    assertEquals("sk-test-synthetic", repository.apiKey())
    repository.clearApiKey()
    assertNull(repository.apiKey())
  }

  @Test
  fun `AI settings expose key presence from the key store`() = runTest {
    val repository = newRepository().first
    assertFalse(repository.ai.first().hasKey)
    repository.setApiKey("sk-test-synthetic")
    assertTrue(repository.ai.first().hasKey)
    repository.clearApiKey()
    assertFalse(repository.ai.first().hasKey)
  }

  @Test
  fun `API key never appears in DataStore bytes`() = runTest {
    val repository = newRepository().first
    val key = "sk-test-synthetic"
    repository.setAppearance(AppearanceSettings(ThemeModeSetting.Dark))
    repository.setAiEndpoint("https://synthetic.example/v1/", "synthetic-model")
    repository.setApiKey(key)

    val bytes = tmpFolder.root.resolve("t.preferences_pb").readBytes().decodeToString()
    assertTrue("synthetic-model" in bytes)
    assertFalse(key in bytes)
  }

  @Test
  fun `onboarding flag is set only when requested`() = runTest {
    val repository = newRepository().first
    assertFalse(repository.onboardingCompleted.first())
    repository.setOnboardingCompleted()
    assertTrue(repository.onboardingCompleted.first())
  }
}
