package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.data.backup.ImportResult
import com.nullnumber1.aifit.features.settings.SettingsMessage
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Import outcomes that need their own snackbar text or their own read boundary. */
class SettingsBackupViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `active workout outcome is reported instead of a generic import error`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps().apply { backup.result = ImportResult.ActiveWorkout }
      val documents = SettingsPreviewDocumentIo()
      val vm = viewModel(deps, documents)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.ImportSelected("content://synthetic/backup"))
      vm.onEvent(SettingsEvent.ImportConfirm)
      advanceUntilIdle()

      assertEquals(SettingsMessage.ImportActiveWorkout, vm.ready.content.message)
      assertEquals(listOf("content://synthetic/backup"), documents.reads)
      assertFalse(vm.ready.content.busy)
    }

  @Test
  fun `oversized import reports the size limit without touching the backup`() =
    runTest(dispatcher) {
      val deps = SettingsPreviewDeps()
      val vm = viewModel(deps, TooLargeDocumentIo())
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.ImportSelected("content://synthetic/backup"))
      vm.onEvent(SettingsEvent.ImportConfirm)
      advanceUntilIdle()

      assertEquals(SettingsMessage.ImportTooLarge, vm.ready.content.message)
      assertFalse(vm.ready.content.busy)
      assertEquals(0, deps.backup.importCalls)
      assertNull(vm.ready.content.importConfirmationUri)
    }

  private fun viewModel(deps: SettingsPreviewDeps, documents: DocumentIo) =
    SettingsViewModel(
      settings = deps,
      profile = deps.profile,
      equipment = deps,
      backup = deps.backup,
      checker = SettingsPreviewAi(),
      clients = SettingsPreviewAi(),
      documents = documents,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      appScope = CoroutineScope(dispatcher),
      places = FakePlaces(),
      pool = FakePool(),
      carried = FakeCarried(),
    )
}

private class TooLargeDocumentIo : DocumentIo {
  override suspend fun read(uri: String): String = throw ImportDocumentTooLargeException()

  override suspend fun write(uri: String, text: String) = Unit
}

private val SettingsViewModel.ready: SettingsVmUiState.Ready
  get() = state.value as SettingsVmUiState.Ready
