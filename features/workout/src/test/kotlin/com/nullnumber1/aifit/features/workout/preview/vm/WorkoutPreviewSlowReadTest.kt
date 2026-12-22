package com.nullnumber1.aifit.features.workout.preview.vm

import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.ReworkErrorKind
import java.io.IOException
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Taps that arrive while the preview still reads the workout before it changes the plan. */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutPreviewSlowReadTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(StandardTestDispatcher())
  private val workouts = SlowWorkouts(PreviewVmFixtures.record)
  private val reworker = HeldReworker()
  private val confirmer = CountingConfirmer()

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
  fun `two rework taps during the read send one request`() =
    runTest(dispatcher) {
      val vm = opened()
      val read = workouts.holdReads()

      vm.rework()
      vm.rework()
      advanceUntilIdle()
      assertTrue(content(vm).reworking)
      read.complete(Unit)
      advanceUntilIdle()

      assertEquals(listOf(FEEDBACK), reworker.sent)
    }

  @Test
  fun `Cancel after two rework taps stops the request`() =
    runTest(dispatcher) {
      val vm = opened()
      val read = workouts.holdReads()
      vm.rework()
      vm.rework()
      read.complete(Unit)
      advanceUntilIdle()

      vm.onSheetEvent(PreviewSheetEvent.CancelRework)
      advanceUntilIdle()

      assertEquals(1, reworker.sent.size)
      assertEquals(1, reworker.cancelled)
      assertFalse(content(vm).reworking)
      assertEquals(FEEDBACK, content(vm).feedback)
    }

  @Test
  fun `Cancel during the read sends nothing and allows another rework`() =
    runTest(dispatcher) {
      val vm = opened()
      val read = workouts.holdReads()

      vm.rework()
      vm.onSheetEvent(PreviewSheetEvent.CancelRework)
      read.complete(Unit)
      advanceUntilIdle()

      assertEquals(emptyList<String>(), reworker.sent)
      assertFalse(content(vm).reworking)
      vm.rework()
      advanceUntilIdle()
      assertEquals(listOf(FEEDBACK), reworker.sent)
    }

  @Test
  fun `text typed during the read survives the rework`() =
    runTest(dispatcher) {
      val vm = opened()
      val read = workouts.holdReads()
      vm.rework()
      vm.onFeedbackChange(LATER_FEEDBACK)
      read.complete(Unit)
      advanceUntilIdle()

      assertEquals(listOf(FEEDBACK), reworker.sent)
      assertEquals(LATER_FEEDBACK, content(vm).feedback)
      reworker.gate.complete(Unit)
      advanceUntilIdle()

      assertFalse(content(vm).reworking)
      assertEquals(LATER_FEEDBACK, content(vm).feedback)
    }

  @Test
  fun `a workout that has started clears the busy flag and keeps the text`() =
    runTest(dispatcher) {
      val vm = opened()
      workouts.record = workouts.record.copy(status = WorkoutStatus.InProgress)

      vm.rework()
      advanceUntilIdle()

      assertEquals(emptyList<String>(), reworker.sent)
      assertFalse(content(vm).reworking)
      assertNull(content(vm).reworkError)
      assertEquals(FEEDBACK, content(vm).feedback)
    }

  @Test
  fun `a failed read reports the rework error and clears the busy flag`() =
    runTest(dispatcher) {
      val vm = opened()
      workouts.failReads = true

      vm.rework()
      advanceUntilIdle()

      assertEquals(emptyList<String>(), reworker.sent)
      assertFalse(content(vm).reworking)
      assertEquals(ReworkErrorKind.Server, content(vm).reworkError)
    }

  @Test
  fun `a failed read before a confirmation is reported and allows a retry`() =
    runTest(dispatcher) {
      val vm = opened()
      workouts.failReads = true
      vm.confirmSuggestion(0, 0)
      advanceUntilIdle()
      assertEquals(0, confirmer.calls)
      assertTrue(content(vm).confirmError)

      workouts.failReads = false
      vm.confirmSuggestion(0, 0)
      advanceUntilIdle()

      assertEquals(1, confirmer.calls)
      assertFalse(content(vm).confirmError)
    }

  /** Opens the preview with a typed feedback line; reads are held or fail only after that. */
  private fun TestScope.opened(): WorkoutPreviewViewModel {
    val viewModel =
      WorkoutPreviewViewModel(
        workoutId = PreviewVmFixtures.record.id,
        workouts = workouts,
        catalog = PreviewVmFixtures.catalog,
        reworker = reworker,
        confirmer = confirmer,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
      )
    viewModel.state.launchIn(backgroundScope)
    viewModel.onFeedbackChange(FEEDBACK)
    advanceUntilIdle()
    return viewModel
  }

  private fun content(viewModel: WorkoutPreviewViewModel): PreviewUiState.Content =
    viewModel.state.value as PreviewUiState.Content

  /** Each new read waits for the gate or fails; the reads already open are not affected. */
  private class SlowWorkouts(var record: WorkoutRecord) :
    WorkoutRepository by PreviewVmFixtures.workouts {
    private var gate: CompletableDeferred<Unit>? = null
    var failReads = false

    fun holdReads(): CompletableDeferred<Unit> = CompletableDeferred<Unit>().also { gate = it }

    override fun observe(id: String): Flow<WorkoutRecord?> = flow {
      gate?.await()
      if (failReads) throw IOException("synthetic read failure")
      emit(record)
    }
  }

  private class HeldReworker : WorkoutReworker {
    val sent = mutableListOf<String>()
    val gate = CompletableDeferred<Unit>()
    var cancelled = 0
      private set

    override suspend fun rework(workoutId: String, feedback: String): ReworkOutcome {
      sent += feedback
      try {
        gate.await()
      } finally {
        if (!gate.isCompleted) cancelled++
      }
      return ReworkOutcome.Reworked
    }
  }

  private class CountingConfirmer : NewExerciseConfirmer {
    var calls = 0
      private set

    override suspend fun confirm(
      workoutId: String,
      blockIndex: Int,
      itemIndex: Int,
    ): ExerciseId {
      calls++
      return ExerciseId("custom_synthetic")
    }
  }

  private companion object {
    const val FEEDBACK = "less pressing"
    const val LATER_FEEDBACK = "less pressing, more rowing"
  }
}
