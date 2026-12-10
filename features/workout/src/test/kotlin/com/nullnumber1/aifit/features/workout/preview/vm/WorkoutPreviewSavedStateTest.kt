package com.nullnumber1.aifit.features.workout.preview.vm

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Process death of the preview: the feedback line and the open sheet come back from saved state.
 */
class WorkoutPreviewSavedStateTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(StandardTestDispatcher())

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
    appScope.cancel()
  }

  @Test
  fun `feedback and open sheet are restored from saved state after process death`() =
    runTest(dispatcher) {
      val handle =
        SavedStateHandle().apply {
          set(KEY_FEEDBACK, "dictated note")
          // A timer sheet on block 0, encoded as a bundle-safe string.
          set(KEY_SHEET, "TIMER:0")
        }

      val viewModel = viewModel(handle)
      advanceUntilIdle()

      val sheet = viewModel.sheet.value as? PreviewSheet.TimerEdit
      assertNotNull(sheet)
      assertEquals(0, sheet.block)
      viewModel.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        assertEquals("dictated note", (awaitItem() as PreviewUiState.Content).feedback)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `feedback and open sheet survive a recreated view model with the same saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = viewModel(handle)
      advanceUntilIdle()
      first.onFeedbackChange("less pressing")
      first.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      advanceUntilIdle()
      assertNotNull(first.sheet.value as? PreviewSheet.ItemEdit)
      // Process death keeps only the bundle-backed values of the handle.
      val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })

      val second = viewModel(restoredHandle)
      advanceUntilIdle()

      val sheet = second.sheet.value as? PreviewSheet.ItemEdit
      assertNotNull(sheet)
      assertEquals(0, sheet.block)
      assertEquals(0, sheet.item)
      second.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        assertEquals("less pressing", (awaitItem() as PreviewUiState.Content).feedback)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a picker replacing an item keeps its intent after process death`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = viewModel(handle)
      advanceUntilIdle()
      first.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      advanceUntilIdle()
      first.onSheetEvent(PreviewSheetEvent.OpenPickerFromItem)
      advanceUntilIdle()
      val original = first.sheet.value as? PreviewSheet.ExercisePicker
      assertNotNull(original)
      assertNotNull(original.draft)
      val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })

      val second = viewModel(restoredHandle)
      advanceUntilIdle()

      val restored = second.sheet.value as? PreviewSheet.ExercisePicker
      assertNotNull(restored)
      assertEquals(0, restored.block)
      assertEquals(0, restored.item)
      assertNotNull(restored.draft)
      assertEquals(original.draft, restored.draft)
    }

  @Test
  fun `a stale sheet descriptor survives a failed restore`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle().apply { set(KEY_SHEET, "ITEM:9:0") }

      val viewModel = viewModel(handle)
      advanceUntilIdle()

      assertNull(viewModel.sheet.value)
      assertEquals("ITEM:9:0", handle.get<String>(KEY_SHEET))
    }

  @Test
  fun `an over long feedback is cut before it reaches saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val viewModel = viewModel(handle)
      advanceUntilIdle()

      viewModel.onFeedbackChange("x".repeat(2_001))

      viewModel.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        assertEquals(2_000, (awaitItem() as PreviewUiState.Content).feedback.length)
        cancelAndIgnoreRemainingEvents()
      }
      assertEquals(2_000, handle.get<String>(KEY_FEEDBACK)?.length)
    }

  private fun viewModel(savedState: SavedStateHandle) =
    WorkoutPreviewViewModel(
      workoutId = PreviewVmFixtures.record.id,
      workouts = PreviewVmFixtures.workouts,
      catalog = PreviewVmFixtures.catalog,
      reworker = PreviewVmFixtures.reworker,
      confirmer = PreviewVmFixtures.confirmer,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      savedState = savedState,
    )
}
