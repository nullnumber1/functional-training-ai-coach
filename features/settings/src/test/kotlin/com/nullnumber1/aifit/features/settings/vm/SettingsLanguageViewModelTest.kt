package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.data.settings.AppLocaleSource
import com.nullnumber1.aifit.features.settings.AppLocaleUi
import java.time.ZoneId
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The app language row of Settings: read from and written through [AppLocaleSource] only. */
class SettingsLanguageViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `language is read from the source and written through it`() =
    runTest(dispatcher) {
      val source = FakeAppLocaleSource()
      val vm = viewModel(source)
      advanceUntilIdle()
      assertEquals(AppLocaleUi.System, vm.ready.content.appLocale)

      source.appLocales.value = listOf(Locale.forLanguageTag("ru"))
      advanceUntilIdle()
      assertEquals(AppLocaleUi.Russian, vm.ready.content.appLocale)

      vm.onEvent(SettingsEvent.Language(AppLocaleUi.Russian))
      advanceUntilIdle()
      assertEquals(listOf(Locale.forLanguageTag("ru")), source.written.single())

      vm.onEvent(SettingsEvent.Language(AppLocaleUi.System))
      advanceUntilIdle()
      assertEquals(emptyList<Locale>(), source.written.last())

      source.appLocales.value = listOf(Locale.ENGLISH)
      advanceUntilIdle()
      assertEquals(AppLocaleUi.English, vm.ready.content.appLocale)
    }

  private fun viewModel(appLocales: AppLocaleSource): SettingsViewModel {
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    val speech = FakeSpeechModelManager()
    val appScope = CoroutineScope(dispatcher)
    return SettingsViewModel(
      deps,
      deps.profile,
      deps,
      deps.backup,
      ai,
      ai,
      SettingsPreviewDocumentIo(),
      Clock.System,
      ZoneId.of("UTC"),
      speechModels = speech,
      appScope = appScope,
      speechDownloads = SpeechDownloadController(speech, appScope),
      appLocales = appLocales,
      places = FakePlaces(),
      pool = FakePool(),
      carried = FakeCarried(),
    )
  }
}

/** In-memory LocaleManager fake: the ViewModel must go through this port for every write. */
internal class FakeAppLocaleSource : AppLocaleSource {
  override val appLocales = MutableStateFlow<List<Locale>>(emptyList())
  val written = mutableListOf<List<Locale>>()

  override fun setAppLocales(locales: List<Locale>) {
    written += locales
    appLocales.value = locales
  }
}

private val SettingsViewModel.ready: SettingsVmUiState.Ready
  get() = state.value as SettingsVmUiState.Ready
