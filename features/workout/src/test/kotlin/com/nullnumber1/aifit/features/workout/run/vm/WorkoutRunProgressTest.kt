package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.FOR_TIME
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * The timer keeps running after the run screen is left, so the counted rounds and the stored-draft
 * marker must outlive the navigation entry (#620). Every reopened screen here gets a new
 * [SavedStateHandle], as after Back and a new visit from Today.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRunProgressTest {
  private val dispatcher = StandardTestDispatcher()
  private val progress = InMemoryRunProgressStore()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `a reopened screen shows the count of the running timer and saves it at the finish`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = FakeTimer(working())
      val first = Screen(workouts, timer)
      countRounds(first.vm, 3)
      first.leave()

      val second = Screen(workouts, timer)
      assertEquals(3, rounds(second.vm))

      timer.emit(finished())
      advanceUntilIdle()
      val draft = workouts.timerDrafts.single()
      assertEquals(3, draft.rounds)
      assertEquals(83, draft.timeSec)
    }

  @Test
  fun `a screen reopened after the finish does not write the draft again`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = FakeTimer(working())
      val first = Screen(workouts, timer)
      countRounds(first.vm, 3)
      timer.emit(finished())
      advanceUntilIdle()
      first.leave()

      val second = Screen(workouts, timer)
      assertEquals(3, rounds(second.vm))

      val draft = workouts.timerDrafts.single()
      assertEquals(3, draft.rounds)
      assertEquals(83, draft.timeSec)
    }

  @Test
  fun `a timer that finished while the screen was closed keeps the counted rounds`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = FakeTimer(working())
      val first = Screen(workouts, timer)
      countRounds(first.vm, 3)
      first.leave()
      timer.emit(finished())
      advanceUntilIdle()
      assertTrue(workouts.timerDrafts.isEmpty())

      Screen(workouts, timer)
      advanceUntilIdle()

      assertEquals(3, workouts.timerDrafts.single().rounds)
    }

  @Test
  fun `the stored draft of one run does not hide the finish of another`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      progress.save(RunProgress(RunVmFixtures.ID, AMRAP, 4, SavedTimerDraft(AMRAP, RUN)))

      Screen(workouts, FakeTimer(finished(run = RUN + 1)))
      advanceUntilIdle()

      assertEquals(4, workouts.timerDrafts.single().rounds)
    }

  @Test
  fun `the next block starts at zero, also on a reopened screen`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = FakeTimer(working())
      val first = Screen(workouts, timer)
      countRounds(first.vm, 3)

      first.vm.nextBlock()
      advanceUntilIdle()
      assertEquals(0, rounds(first.vm))
      first.leave()

      val second = Screen(workouts, timer)
      assertEquals(FOR_TIME, ready(second.vm).blockIndex)
      assertEquals(0, rounds(second.vm))
    }

  @Test
  fun `a restarted workout starts at zero, also on a reopened screen`() =
    runTest(dispatcher) {
      // The AMRAP is block 0, so the restarted workout lands on the block that was counted.
      val record = RunVmFixtures.record()
      val plan = record.plan.copy(blocks = listOf(record.plan.blocks[AMRAP]))
      val workouts = FakeRunWorkouts(record.copy(plan = plan))
      val timer = FakeTimer(working(block = 0))
      val first = Screen(workouts, timer)
      countRounds(first.vm, 3)

      first.vm.onAdjustEvent(RunAdjustEvent.Restart)
      advanceUntilIdle()
      assertEquals(0, rounds(first.vm))
      first.leave()

      assertEquals(0, rounds(Screen(workouts, timer).vm))
    }

  @Test
  fun `a timer edit that restarts the block starts at zero, also on a reopened screen`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = FakeTimer(working())
      val first = Screen(workouts, timer)
      countRounds(first.vm, 3)

      val edited = TimerSpec(90, null, null, null, null, null)
      listOf(
          RunAdjustEvent.Open,
          RunAdjustEvent.OpenTimer(AMRAP),
          RunAdjustEvent.SaveTimer(AMRAP, edited),
        )
        .forEach {
          first.vm.onAdjustEvent(it)
          advanceUntilIdle()
        }
      assertEquals(edited, timer.lastSpec)
      assertEquals(0, rounds(first.vm))
      first.leave()

      assertEquals(0, rounds(Screen(workouts, timer).vm))
    }

  @Test
  fun `another workout starts at zero and leaves the running count alone`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(amrapRecord())
      val timer = FakeTimer(working())
      val first = Screen(workouts, timer)
      countRounds(first.vm, 3)
      first.leave()

      val other = Screen(FakeRunWorkouts(amrapRecord().copy(id = OTHER_ID)), timer, OTHER_ID)
      assertEquals(0, rounds(other.vm))
      other.leave()

      assertEquals(3, rounds(Screen(workouts, timer).vm))
    }

  @Test
  fun `a failed next block keeps the count for a reopened screen`() =
    runTest(dispatcher) {
      val base = FakeRunWorkouts(amrapRecord())
      val workouts =
        object : WorkoutRepository by base {
          override suspend fun markBlockCompleted(id: String, blockIndex: Int) =
            error("synthetic write failure")
        }
      val timer = FakeTimer(working())
      val first = Screen(workouts, timer)
      countRounds(first.vm, 3)

      first.vm.nextBlock()
      advanceUntilIdle()
      assertEquals(3, rounds(first.vm))
      first.leave()

      assertEquals(3, rounds(Screen(workouts, timer).vm))
    }

  /** One visit to the run screen; [leave] clears its view model as popping the entry does. */
  private inner class Screen(
    workouts: WorkoutRepository,
    timer: FakeTimer,
    workoutId: String = RunVmFixtures.ID,
  ) {
    private val owner = ViewModelStore()
    val vm =
      WorkoutRunViewModel(
          workoutId,
          if (workouts is FakeRunWorkouts) EditableRunWorkouts(workouts) else workouts,
          PreviewVmFixtures.catalog,
          timer,
          SavedStateHandle(),
          text = { "Workout unavailable" },
          clock = FixedClock(),
          appScope = noOpAppScope,
          runProgress = progress,
        )
        .also { owner.put("run", it) }

    fun leave() = owner.clear()
  }

  private fun TestScope.countRounds(vm: WorkoutRunViewModel, count: Int) {
    advanceUntilIdle()
    repeat(count) {
      vm.roundTap()
      advanceUntilIdle()
    }
  }

  private fun TestScope.rounds(vm: WorkoutRunViewModel): Int = ready(vm).roundsCounted

  private fun TestScope.ready(vm: WorkoutRunViewModel) = launch {
    vm.state.collect {}
  }
    .let { collector ->
      advanceUntilIdle()
      collector.cancel()
      (vm.state.value as RunScreenState.Ready).run
    }

  private fun amrapRecord(): WorkoutRecord =
    RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH))

  private fun working(block: Int = AMRAP) =
    RunVmFixtures.status(
      block,
      TimerPhase.Work,
      remaining = 90.seconds,
      startedAtNanos = RUN,
    )

  private fun finished(run: Long = RUN) =
    RunVmFixtures.status(
      AMRAP,
      TimerPhase.Finished,
      elapsed = TimerEngine.COUNTDOWN + 83.seconds,
      finishReason = FinishReason.Completed,
      startedAtNanos = run,
    )

  private companion object {
    const val RUN = 1_000L
    const val OTHER_ID = "other-workout"
  }
}

/** Stands in for the process-wide store: shared by every screen of one test. */
private class InMemoryRunProgressStore : RunProgressStore {
  private var value: RunProgress? = null

  override fun load(): RunProgress? = value

  override fun save(progress: RunProgress) {
    value = progress
  }
}
