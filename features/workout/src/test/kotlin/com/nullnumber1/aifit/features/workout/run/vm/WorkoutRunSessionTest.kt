package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.history.runSessionCaption
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.log.RunLogEvent
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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
 * A run session reaches the summary without a hand-entered log; facts come from the debrief (F18).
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
  fun `finishing a run session opens an empty run log sheet, not a metcon result`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(runRecord())
      val timer = FakeTimer()
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      timer.emit(
        RunVmFixtures.status(
          0,
          TimerPhase.Finished,
          elapsed = TimerEngine.COUNTDOWN + 1_660.seconds,
          finishReason = FinishReason.Manual,
        ),
      )
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.RunEdit>(vm.sheet.value)
      assertEquals(0, sheet.draft.blockIndex)
      assertEquals("", sheet.draft.distanceInput)
      assertEquals("27:40", sheet.draft.timeInput)
      assertEquals(1_660, sheet.draft.timeSec)
      assertNull(sheet.draft.distanceM)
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
  fun `an over one hour run prefills the clock with hours`() =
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

      assertEquals("1:15:00", assertIs<RunSheet.RunEdit>(vm.sheet.value).draft.timeInput)
    }

  @Test
  fun `entering distance and time logs the run, completes it and opens the summary`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(runRecord())
      val timer = FakeTimer()
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      timer.emit(
        RunVmFixtures.status(
          0,
          TimerPhase.Finished,
          elapsed = TimerEngine.COUNTDOWN + 1_660.seconds,
          finishReason = FinishReason.Manual,
        ),
      )
      advanceUntilIdle()
      val sheet = assertIs<RunSheet.RunEdit>(vm.sheet.value)
      vm.onAdjustEvent(
        RunAdjustEvent.RunLogChanged(RunLogEvent.DistanceChanged("5.2")),
      )
      vm.onAdjustEvent(
        RunAdjustEvent.RunLogChanged(RunLogEvent.TimeChanged("27:40")),
      )
      vm.editSet(sheet.row, null, null)
      advanceUntilIdle()

      val log = workouts.setWrites.single()
      assertTrue(log.done)
      assertEquals(5_200.0, log.distanceM!!, 0.001)
      assertEquals(1_660, log.timeSec)
      assertEquals(listOf(0), workouts.completedWrites)
      assertEquals("park", workouts.flow.value?.placeId)
      assertTrue(checkNotNull(workouts.flow.value).isRunSession())
      assertEquals("Run 5.2 km, 27:40", checkNotNull(workouts.flow.value).runSessionCaption())
      vm.events.test {
        assertEquals(RunEvent.OpenSummary(RunVmFixtures.ID), awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a generated run session starts and logs like a manual one`() =
    runTest(dispatcher) {
      val manual = runRecord()
      val generated =
        manual.copy(
          status = WorkoutStatus.Generated,
          promptVersion = 6,
          plan =
            manual.plan.copy(
              rationale = "Cardio week.",
              blocks =
                manual.plan.blocks.map { block ->
                  block.copy(
                    items = block.items.map { item -> item.copy(distanceM = 5_000) },
                  )
                },
            ),
        )
      val workouts = FakeRunWorkouts(generated)
      val timer = FakeTimer()
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      assertEquals(1, workouts.startCalls)
      assertEquals(WorkoutStatus.InProgress, workouts.flow.value?.status)

      timer.emit(
        RunVmFixtures.status(
          0,
          TimerPhase.Finished,
          elapsed = TimerEngine.COUNTDOWN + 1_660.seconds,
          finishReason = FinishReason.Manual,
        ),
      )
      advanceUntilIdle()
      val sheet = assertIs<RunSheet.RunEdit>(vm.sheet.value)
      vm.onAdjustEvent(RunAdjustEvent.RunLogChanged(RunLogEvent.DistanceChanged("5.2")))
      vm.onAdjustEvent(RunAdjustEvent.RunLogChanged(RunLogEvent.TimeChanged("27:40")))
      vm.editSet(sheet.row, null, null)
      advanceUntilIdle()

      val saved = checkNotNull(workouts.flow.value)
      assertTrue(saved.isRunSession())
      assertEquals(5_200.0, workouts.setWrites.single().distanceM!!, 0.001)
      assertEquals(1_660, workouts.setWrites.single().timeSec)
      assertEquals("Run 5.2 km, 27:40", saved.runSessionCaption())
      assertEquals(listOf(0), workouts.completedWrites)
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
      reworker =
        WorkoutReworker { _, _ ->
          com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome.NotConfigured
        },
      clock = FixedClock(),
      appScope = noOpAppScope,
    )
}
