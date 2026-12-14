package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * A run session reaches the summary without a hand-entered log; its measured elapsed time is kept
 * as a timer draft and the facts come from the debrief (F18, F19).
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRunSessionTest {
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
  fun `a finished run saves elapsed time without opening a log editor`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(runRecord())
      val timer = FakeTimer()
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      vm.sheet.test {
        assertNull(awaitItem())
        timer.emit(
          RunVmFixtures.status(
            0,
            TimerPhase.Finished,
            elapsed = TimerEngine.COUNTDOWN + 1_660.seconds,
            finishReason = FinishReason.Manual,
          ),
        )
        advanceUntilIdle()
        expectNoEvents()
      }

      val draft = workouts.timerDrafts.single()
      assertEquals(0, draft.blockIndex)
      assertEquals(1_660, draft.timeSec)
      assertTrue(workouts.setWrites.isEmpty())
    }

  @Test
  fun `finishing a run without a log completes the block and opens the summary`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(runRecord())
      val vm = viewModel(workouts, FakeTimer())
      advanceUntilIdle()

      vm.nextBlock()
      advanceUntilIdle()

      assertNull(vm.sheet.value)
      assertTrue(workouts.setWrites.isEmpty())
      assertEquals(listOf(0), workouts.completedWrites)
      vm.events.test {
        assertEquals(RunEvent.OpenSummary(RunVmFixtures.ID), awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `an over one hour run keeps its elapsed seconds in the draft`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(runRecord())
      val timer = FakeTimer()
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      timer.emit(
        RunVmFixtures.status(
          0,
          TimerPhase.Finished,
          elapsed = TimerEngine.COUNTDOWN + 4_500.seconds,
          finishReason = FinishReason.Manual,
        ),
      )
      advanceUntilIdle()

      assertEquals(4_500, workouts.timerDrafts.single().timeSec)
      assertNull(vm.sheet.value)
    }

  private fun runRecord() =
    WorkoutRecord(
      id = RunVmFixtures.ID,
      createdAt = Instant.parse("2026-12-11T10:00:00Z"),
      status = WorkoutStatus.InProgress,
      checkin = null,
      plan =
        WorkoutPlan(
          title = "Run",
          rationale = "",
          estimatedMinutes = 60,
          blocks =
            listOf(
              Block(
                kind = BlockKind.Metcon,
                format = BlockFormat.ForTime,
                timer = TimerSpec(null, null, null, null, null, null),
                items =
                  listOf(
                    Item(
                      exerciseId = "outdoor_run",
                      newExercise = null,
                      sets = 1,
                      reps = null,
                      timeSec = null,
                      distanceM = null,
                      calories = null,
                      load = null,
                      restSec = null,
                      note = null,
                    ),
                  ),
                note = null,
              ),
            ),
        ),
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = null,
      completedAt = null,
      placeId = "park",
    )

  private fun viewModel(workouts: FakeRunWorkouts, timer: FakeTimer) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      EditableRunWorkouts(workouts),
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { "Workout unavailable" },
      reworker = WorkoutReworker { _, _ -> ReworkOutcome.NotConfigured },
      clock = FixedClock(),
      appScope = noOpAppScope,
    )
}
