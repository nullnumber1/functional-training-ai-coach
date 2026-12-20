package com.nullnumber1.aifit.features.settings.vm

import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Custom weekly frequencies go through the same immediate event as the quick choices. */
class SettingsFrequencyViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `custom frequency is saved like a quick option`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val speech = FakeSpeechModelManager()
      val scope = CoroutineScope(dispatcher)
      val vm =
        SettingsViewModel(
          deps,
          deps.profile,
          deps,
          deps.backup,
          SettingsPreviewAi(),
          SettingsPreviewAi(),
          SettingsPreviewDocumentIo(),
          Clock.System,
          ZoneId.of("UTC"),
          speechModels = speech,
          appScope = scope,
          speechDownloads = SpeechDownloadController(speech, scope),
          places = FakePlaces(),
          pool = FakePool(),
          carried = FakeCarried(),
        )
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Frequency(4))
      advanceUntilIdle()
      assertEquals(4, deps.profile.get()?.frequencyPerWeek)

      vm.onEvent(SettingsEvent.Frequency(8))
      advanceUntilIdle()
      assertEquals(4, deps.profile.get()?.frequencyPerWeek)
    }
}
