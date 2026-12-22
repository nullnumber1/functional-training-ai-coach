package com.nullnumber1.aifit.features.workout.acceptance

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent
import com.nullnumber1.aifit.features.workout.run.vm.RunSheet
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.FOR_TIME
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val pressUp = ExerciseOption("press-up", "Press-up", MovementPattern.PushHorizontal)
private val shorterTimer = TimerSpec(90, null, null, null, null, null)

private object SyntheticClock : Clock {
  override fun now(): Instant = Instant.parse("2026-12-22T09:00:00Z")
}

/**
 * Acceptance tests of #679: a tap that is handled while another write runs never applies an
 * adjustment twice, to another exercise or to a sheet the user has left.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RunAdjustDoubleTapAcceptanceTest {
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
  fun `two taps on one picker row add the exercise once`() = stage {
    open(RunAdjustEvent.OpenPicker(STRENGTH))

    tapTwice(RunAdjustEvent.PickExercise(pressUp))

    assertEquals(listOf("squat", "row", "plank", "press-up"), exercises(STRENGTH))
    assertStoredOnce()
  }

  @Test
  fun `two taps on Delete keep the next exercise`() = stage {
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))

    tapTwice(RunAdjustEvent.DeleteItem(STRENGTH, 0))

    assertEquals(listOf("row", "plank"), exercises(STRENGTH))
    assertStoredOnce()
  }

  @Test
  fun `two taps on Delete keep a block of two exercises`() = stage {
    open(RunAdjustEvent.OpenItem(FOR_TIME, 0))

    tapTwice(RunAdjustEvent.DeleteItem(FOR_TIME, 0))

    assertEquals(4, assertNotNull(workouts.record).plan.blocks.size)
    assertEquals(listOf("lunge"), exercises(FOR_TIME))
    assertStoredOnce()
  }

  @Test
  fun `two taps on Save store one edit of the exercise`() = stage {
    val edited = item(STRENGTH, 1).copy(sets = 5)
    open(RunAdjustEvent.OpenItem(STRENGTH, 1))

    tapTwice(RunAdjustEvent.SaveItem(STRENGTH, 1, edited))

    assertEquals(edited, item(STRENGTH, 1))
    assertStoredOnce()
  }

  @Test
  fun `two taps on Save store one timer edit and restart the timer once`() =
    stage(completed = setOf(WARMUP, STRENGTH), timer = workingTimer()) {
      open(RunAdjustEvent.OpenTimer(AMRAP))

      tapTwice(RunAdjustEvent.SaveTimer(AMRAP, shorterTimer))

      assertEquals(listOf("startBlock $AMRAP Amrap"), timer.calls)
      assertEquals(shorterTimer, timer.lastSpec)
      assertStoredOnce()
    }

  @Test
  fun `a failed write keeps the sheet and the next tap stores it`() {
    val cases =
      listOf(
        RunAdjustEvent.OpenPicker(STRENGTH) to RunAdjustEvent.PickExercise(pressUp),
        RunAdjustEvent.OpenItem(STRENGTH, 0) to RunAdjustEvent.DeleteItem(STRENGTH, 0),
        RunAdjustEvent.OpenItem(STRENGTH, 0) to
          RunAdjustEvent.SaveItem(STRENGTH, 0, exercise("squat").copy(sets = 5)),
        RunAdjustEvent.OpenTimer(AMRAP) to RunAdjustEvent.SaveTimer(AMRAP, shorterTimer),
      )
    cases.forEach { (openSheet, write) ->
      stage {
        open(openSheet)
        val opened = viewModel.sheet.value
        workouts.failWrites = true
        send(write)
        assertEquals(opened, viewModel.sheet.value, "the sheet after a failed $write")
        assertEquals(0, workouts.edits.size)

        workouts.failWrites = false
        send(write)

        assertStoredOnce()
      }
    }
  }

  @Test
  fun `a tap that waits is dropped when its sheet is closed`() {
    listOf(RunAdjustEvent.DismissSheet, RunAdjustEvent.Dismiss).forEach { close ->
      stage(completed = setOf(WARMUP, STRENGTH)) {
        open(RunAdjustEvent.OpenItem(FOR_TIME, 0))
        holdTimerResult()
        tap(RunAdjustEvent.DeleteItem(FOR_TIME, 0))
        tap(close)

        release()

        assertEquals(listOf("burpee", "lunge"), exercises(FOR_TIME), "after $close")
        assertEquals(0, workouts.edits.size, "after $close")
        assertNull(viewModel.sheet.value)
      }
    }
  }

  @Test
  fun `a tap that waits neither writes nor closes the sheet of another exercise`() =
    stage(completed = setOf(WARMUP, STRENGTH)) {
      open(RunAdjustEvent.OpenItem(FOR_TIME, 0))
      holdTimerResult()
      tap(RunAdjustEvent.SaveItem(FOR_TIME, 0, item(FOR_TIME, 0).copy(reps = 21)))
      tap(RunAdjustEvent.DismissSheet)
      tap(RunAdjustEvent.OpenItem(FOR_TIME, 1))
      assertItemSheet(FOR_TIME, 1)

      release()

      assertEquals(0, workouts.edits.size)
      assertItemSheet(FOR_TIME, 1)
    }

  @Test
  fun `a write that has started is stored once and leaves a sheet opened later`() = stage {
    val edited = item(STRENGTH, 0).copy(sets = 5)
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))
    workouts.holdWrites()
    tap(RunAdjustEvent.SaveItem(STRENGTH, 0, edited))
    tap(RunAdjustEvent.DismissSheet)
    tap(RunAdjustEvent.OpenItem(STRENGTH, 1))
    assertItemSheet(STRENGTH, 1)

    release()

    assertEquals(edited, item(STRENGTH, 0))
    assertEquals(1, workouts.edits.size)
    assertItemSheet(STRENGTH, 1)
  }

  @Test
  fun `an edit of another block and a timer result are both stored`() =
    stage(completed = setOf(WARMUP, STRENGTH)) {
      open(RunAdjustEvent.OpenItem(FOR_TIME, 0))
      holdTimerResult()
      tap(RunAdjustEvent.DeleteItem(FOR_TIME, 0))

      release()

      assertEquals(listOf("lunge"), exercises(FOR_TIME))
      assertEquals(listOf(AMRAP), timerResults())
      assertStoredOnce()
    }

  @Test
  fun `an edit of the block that a timer result locks is rejected`() =
    stage(completed = setOf(WARMUP, STRENGTH)) {
      open(RunAdjustEvent.OpenPicker(AMRAP))
      holdTimerResult()
      tap(RunAdjustEvent.PickExercise(pressUp))

      release()

      assertEquals(0, workouts.edits.size)
      assertEquals(listOf(AMRAP), timerResults())
    }

  @Test
  fun `nothing is written after the workout is deleted`() {
    stage {
      open(RunAdjustEvent.OpenItem(STRENGTH, 0))
      workouts.deleteWorkout()
      send(RunAdjustEvent.DeleteItem(STRENGTH, 0))

      assertEquals(0, workouts.edits.size, "deleted before the tap")
      assertNull(workouts.record)
    }
    stage(completed = setOf(WARMUP, STRENGTH)) {
      open(RunAdjustEvent.OpenItem(FOR_TIME, 0))
      holdTimerResult()
      tap(RunAdjustEvent.DeleteItem(FOR_TIME, 0))
      workouts.deleteWorkout()

      release()

      assertEquals(0, workouts.edits.size, "deleted while the tap waits")
      assertNull(workouts.record)
    }
  }

  @Test
  fun `nothing is written after the block is finished`() = stage {
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))
    workouts.markBlockCompleted(RunVmFixtures.ID, STRENGTH)
    send(RunAdjustEvent.DeleteItem(STRENGTH, 0))

    assertEquals(0, workouts.edits.size)
    assertEquals(listOf("squat", "row", "plank"), exercises(STRENGTH))
  }

  private fun stage(
    completed: Set<Int> = setOf(WARMUP),
    timer: FakeTimer = FakeTimer(),
    test: suspend Stage.() -> Unit,
  ) =
    runTest(dispatcher) {
      val record = RunVmFixtures.record(completedBlocks = completed).copy(plan = plan())
      Stage(this, HeldRunWorkouts(FakeRunWorkouts(record)), timer).test()
    }

  private fun workingTimer() =
    FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Work, 60.seconds, 240.seconds))
}

/** The run screen with its sheets, driven by the events that the user's taps send. */
@OptIn(ExperimentalCoroutinesApi::class)
private class Stage(
  private val scope: TestScope,
  val workouts: HeldRunWorkouts,
  val timer: FakeTimer,
) {
  val viewModel =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      workouts,
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      text = { "Synthetic text" },
      clock = SyntheticClock,
      appScope = CoroutineScope(EmptyCoroutineContext),
    )

  /** Opens Adjust and one of its sheets. */
  fun open(sheet: RunAdjustEvent) {
    scope.advanceUntilIdle()
    send(RunAdjustEvent.Open)
    send(sheet)
    assertNotNull(viewModel.sheet.value, "setup: $sheet opens no sheet")
  }

  fun send(event: RunAdjustEvent) {
    viewModel.onAdjustEvent(event)
    scope.advanceUntilIdle()
  }

  /** Handles a tap as far as it gets while a write is held. */
  fun tap(event: RunAdjustEvent) {
    viewModel.onAdjustEvent(event)
    scope.runCurrent()
  }

  /** The second tap comes after the first write is stored and before its sheet closes. */
  fun tapTwice(event: RunAdjustEvent) {
    workouts.holdWrites()
    tap(event)
    assertEquals(1, workouts.edits.size, "setup: the first tap has written")
    assertNotNull(viewModel.sheet.value, "setup: the sheet is still open")
    tap(event)
    release()
  }

  /** The timer of the current block ends, and its result is still being stored. */
  fun holdTimerResult() {
    workouts.holdWrites()
    timer.emit(
      RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
    )
    scope.runCurrent()
    assertEquals(listOf(AMRAP), timerResults(), "setup: the result is being stored")
  }

  fun release() {
    workouts.releaseWrites()
    scope.advanceUntilIdle()
  }

  fun item(block: Int, item: Int): Item =
    assertNotNull(workouts.record).plan.blocks[block].items[item]

  fun exercises(block: Int): List<String?> =
    assertNotNull(workouts.record).plan.blocks[block].items.map { it.exerciseId }

  fun timerResults(): List<Int> = assertNotNull(workouts.record).metconResults.map { it.blockIndex }

  fun assertStoredOnce() {
    assertEquals(1, workouts.edits.size, "stored edits")
    assertNull(viewModel.sheet.value, "the sheet after the write")
  }

  fun assertItemSheet(block: Int, item: Int) {
    val sheet = assertIs<RunSheet.ItemEdit>(viewModel.sheet.value)
    assertEquals(block to item, sheet.block to sheet.item)
  }
}

private fun exercise(id: String) = Item(id, null, 3, 10, null, null, null, null, null, null)

private fun plan() =
  RunVmFixtures.plan.let { plan ->
    val items =
      mapOf(
        STRENGTH to listOf("squat", "row", "plank"),
        AMRAP to listOf("swing", "jump"),
        FOR_TIME to listOf("burpee", "lunge"),
      )
    plan.copy(
      blocks =
        plan.blocks.mapIndexed { index, block ->
          items[index]?.let { ids -> block.copy(items = ids.map(::exercise)) } ?: block
        },
    )
  }
