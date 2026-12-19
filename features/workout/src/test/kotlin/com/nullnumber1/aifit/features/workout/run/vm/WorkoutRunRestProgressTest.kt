package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val FIRST_REST = 30
private const val SECOND_REST = 90
private const val THIRD_REST = 60

/** Identities of two different timer runs, as the elapsed clock reports them. */
private const val FIRST_RUN = 1_000L
private const val SECOND_RUN = 2_000L

/**
 * The Sets pager advances on finished rests during the run (#439): a rest that ran out or was
 * skipped counts as one set of the item it was started for. Every cycle goes through the real Rest
 * action and the timer status, never through injected set logs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRunRestProgressTest {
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
  fun `rests that run out move the pager to the next item and keep the last one at the end`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts = FakeRunWorkouts(twoItemRecord())
      val vm = viewModel(workouts, timer)
      screen(vm) {
        assertEquals(0, hero(vm).itemIndex)
        assertEquals(FIRST_REST, hero(vm).restSec)

        restCycle(vm, timer, RestEnd.RunsOut)
        assertEquals(0, hero(vm).itemIndex)
        restCycle(vm, timer, RestEnd.RunsOut)
        assertEquals(1, hero(vm).itemIndex)
        assertEquals(SECOND_REST, hero(vm).restSec)

        repeat(4) { restCycle(vm, timer, RestEnd.RunsOut) }
        // Every item is finished: the last one stays shown.
        assertEquals(1, hero(vm).itemIndex)
      }
      // No set logs or facts are written during the run (D1).
      assertEquals(emptyList<SetLog>(), workouts.setWrites)
      assertEquals(emptyList<MetconResult>(), workouts.metconWrites)
      assertEquals(emptyList<MetconResult>(), workouts.timerDrafts)
    }

  @Test
  fun `skipping the rest on the screen counts every set`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), timer)
      screen(vm) {
        restCycle(vm, timer, RestEnd.ScreenSkip)
        assertEquals(0, hero(vm).itemIndex)
        restCycle(vm, timer, RestEnd.ScreenSkip)
        assertEquals(1, hero(vm).itemIndex)
        assertEquals(SECOND_REST, hero(vm).restSec)
      }
    }

  @Test
  fun `skipping the rest from the notification counts every set`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), timer)
      screen(vm) {
        restCycle(vm, timer, RestEnd.NotificationSkip)
        assertEquals(0, hero(vm).itemIndex)
        restCycle(vm, timer, RestEnd.NotificationSkip)
        assertEquals(1, hero(vm).itemIndex)
      }
    }

  @Test
  fun `a stopped rest does not count`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), timer)
      screen(vm) {
        vm.onAdjustEvent(RunAdjustEvent.Rest)
        advanceUntilIdle()
        timer.stop()
        advanceUntilIdle()
        restCycle(vm, timer, RestEnd.RunsOut)
        // Only the rest that finished counted: one of two sets.
        assertEquals(0, hero(vm).itemIndex)
      }
    }

  @Test
  fun `the finished status of the previous rest never counts for a new one`() =
    runTest(dispatcher) {
      val saved = SavedStateHandle()
      val base = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), AsyncRestTimer(base), saved)
      screen(vm) {
        vm.onAdjustEvent(RunAdjustEvent.Rest)
        advanceUntilIdle()
        base.emit(restStatus(TimerPhase.Rest))
        advanceUntilIdle()
        base.emit(restStatus(TimerPhase.Finished))
        advanceUntilIdle()
        // The service has not reported the next rest yet; the old Finished status is still shown.
        vm.onAdjustEvent(RunAdjustEvent.Rest)
        advanceUntilIdle()
      }

      // The run is recreated before the new rest starts: the old status must not count for it.
      val recreatedBase = FakeTimer(restStatus(TimerPhase.Finished))
      val recreated =
        viewModel(FakeRunWorkouts(twoItemRecord()), AsyncRestTimer(recreatedBase), copyOf(saved))
      screen(recreated) {
        assertEquals(0, hero(recreated).itemIndex)
        recreatedBase.emit(restStatus(TimerPhase.Rest))
        advanceUntilIdle()
        recreatedBase.emit(restStatus(TimerPhase.Finished))
        advanceUntilIdle()
        assertEquals(1, hero(recreated).itemIndex)
      }
    }

  @Test
  fun `a finished item can be shown again and its rest changes no count`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(threeItemRecord()), timer)
      screen(vm) {
        repeat(2) { restCycle(vm, timer, RestEnd.RunsOut) }
        assertEquals(1, hero(vm).itemIndex)
        restCycle(vm, timer, RestEnd.RunsOut)

        // Swiping back to the finished first item is accepted and stays shown.
        assertTrue(vm.onExerciseShown(0))
        advanceUntilIdle()
        assertEquals(0, hero(vm).itemIndex)
        assertEquals(FIRST_REST, hero(vm).restSec)
        restCycle(vm, timer, RestEnd.ScreenSkip)
        assertEquals(0, hero(vm).itemIndex)

        // The second item kept its one counted set: two more rests finish it, not three.
        assertTrue(vm.onExerciseShown(1))
        advanceUntilIdle()
        repeat(2) { restCycle(vm, timer, RestEnd.RunsOut) }
        assertEquals(2, hero(vm).itemIndex)
        assertEquals(THIRD_REST, hero(vm).restSec)
      }
    }

  @Test
  fun `a swipe during a rest still counts it for the item where Rest was tapped`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), timer)
      screen(vm) {
        vm.onAdjustEvent(RunAdjustEvent.Rest)
        advanceUntilIdle()
        assertTrue(vm.onExerciseShown(1))
        advanceUntilIdle()
        timer.emit(restStatus(TimerPhase.Finished))
        advanceUntilIdle()
        // The manual page stays: the count went to the first item, which is not finished.
        assertEquals(1, hero(vm).itemIndex)

        assertTrue(vm.onExerciseShown(0))
        advanceUntilIdle()
        restCycle(vm, timer, RestEnd.RunsOut)
        // The first item reached its two sets: the pager moves to the first item with rests left.
        assertEquals(1, hero(vm).itemIndex)
      }
    }

  @Test
  fun `the pager moves to the first item with rests left, not the next one`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(threeItemRecord()), timer)
      screen(vm) {
        assertTrue(vm.onExerciseShown(2))
        advanceUntilIdle()
        repeat(2) { restCycle(vm, timer, RestEnd.RunsOut) }
        assertEquals(0, hero(vm).itemIndex)
      }
    }

  @Test
  fun `an item planned without rest is skipped but a swipe still shows it`() =
    runTest(dispatcher) {
      val record =
        recordOf(setsBlock(item("no-rest", sets = 2, rest = null), item("rested", 2, FIRST_REST)))
      val vm = viewModel(FakeRunWorkouts(record), FakeTimer())
      screen(vm) {
        assertEquals(1, hero(vm).itemIndex)
        assertTrue(vm.onExerciseShown(0))
        advanceUntilIdle()
        assertEquals(0, hero(vm).itemIndex)
        assertEquals(0, hero(vm).restSec)
      }
    }

  @Test
  fun `counts survive process death and a rest that ran out meanwhile counts once`() =
    runTest(dispatcher) {
      val saved = SavedStateHandle()
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), timer, saved)
      screen(vm) {
        vm.onAdjustEvent(RunAdjustEvent.Rest)
        advanceUntilIdle()
      }

      // The process dies during the rest; it ran out before the run was restored.
      val restored = copyOf(saved)
      val restoredTimer = FakeTimer(restStatus(TimerPhase.Finished))
      val second = viewModel(FakeRunWorkouts(twoItemRecord()), restoredTimer, restored)
      screen(second) { assertEquals(0, hero(second).itemIndex) }

      // Restoring the same state again with the same finished rest adds nothing.
      val third = viewModel(FakeRunWorkouts(twoItemRecord()), restoredTimer, copyOf(restored))
      screen(third) {
        assertEquals(0, hero(third).itemIndex)
        restCycle(third, restoredTimer, RestEnd.RunsOut)
        assertEquals(1, hero(third).itemIndex)
      }
    }

  @Test
  fun `a rest started before process death counts when it ends while the process is dead`() =
    runTest(dispatcher) {
      val saved = SavedStateHandle()
      val base = FakeTimer(restStatus(TimerPhase.Finished, startedAtNanos = FIRST_RUN))
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), AsyncRestTimer(base), saved)
      screen(vm) {
        vm.onAdjustEvent(RunAdjustEvent.Rest)
        advanceUntilIdle()
        // The process dies before the timer reports this rest running.
      }

      // The rest ran out while the process was dead: the restored run is not the finished one.
      val restoredTimer = FakeTimer(restStatus(TimerPhase.Finished, startedAtNanos = SECOND_RUN))
      val restored = viewModel(FakeRunWorkouts(twoItemRecord()), restoredTimer, copyOf(saved))
      screen(restored) {
        assertEquals(0, hero(restored).itemIndex)
        // The restored rest counted: the next one finishes the first item.
        restCycle(restored, restoredTimer, RestEnd.RunsOut)
        assertEquals(1, hero(restored).itemIndex)
      }
    }

  @Test
  fun `the finished rest of the run before the request never counts`() =
    runTest(dispatcher) {
      val saved = SavedStateHandle()
      val base = FakeTimer(restStatus(TimerPhase.Finished, startedAtNanos = FIRST_RUN))
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), AsyncRestTimer(base), saved)
      screen(vm) {
        vm.onAdjustEvent(RunAdjustEvent.Rest)
        advanceUntilIdle()
      }

      // The same finished run is still shown after the restart: it is not the new rest.
      val restoredTimer = FakeTimer(restStatus(TimerPhase.Finished, startedAtNanos = FIRST_RUN))
      val restored = viewModel(FakeRunWorkouts(twoItemRecord()), restoredTimer, copyOf(saved))
      screen(restored) {
        assertEquals(0, hero(restored).itemIndex)
        restCycle(restored, restoredTimer, RestEnd.RunsOut)
        // Only the new rest counted: one of two sets.
        assertEquals(0, hero(restored).itemIndex)
        restCycle(restored, restoredTimer, RestEnd.RunsOut)
        assertEquals(1, hero(restored).itemIndex)
      }
    }

  @Test
  fun `a recreated run with a finished rest adds no count`() =
    runTest(dispatcher) {
      val saved = SavedStateHandle()
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), timer, saved)
      screen(vm) { restCycle(vm, timer, RestEnd.RunsOut) }

      // Rotation with the rest still Finished: the new instance reads the same saved state.
      val recreatedTimer = FakeTimer(restStatus(TimerPhase.Finished))
      val recreated = viewModel(FakeRunWorkouts(twoItemRecord()), recreatedTimer, copyOf(saved))
      screen(recreated) {
        assertEquals(0, hero(recreated).itemIndex)
        restCycle(recreated, recreatedTimer, RestEnd.RunsOut)
        assertEquals(1, hero(recreated).itemIndex)
      }
    }

  @Test
  fun `the next block starts without the counts of the previous one`() =
    runTest(dispatcher) {
      val block = setsBlock(item("first", 2, FIRST_REST), item("second", 2, SECOND_REST))
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(recordOf(block, block)), timer)
      screen(vm) {
        restCycle(vm, timer, RestEnd.RunsOut)
        vm.nextBlock()
        advanceUntilIdle()
        assertEquals(1, hero(vm).blockIndex)

        restCycle(vm, timer, RestEnd.RunsOut, block = 1)
        assertEquals(0, hero(vm).itemIndex)
      }
    }

  @Test
  fun `a restart clears the counts`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), timer)
      screen(vm) {
        restCycle(vm, timer, RestEnd.RunsOut)
        vm.onAdjustEvent(RunAdjustEvent.Restart)
        advanceUntilIdle()

        restCycle(vm, timer, RestEnd.RunsOut)
        assertEquals(0, hero(vm).itemIndex)
      }
    }

  @Test
  fun `an edit of planned sets clears the counts of the current block`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts = FakeRunWorkouts(twoItemRecord())
      val vm = viewModel(workouts, timer)
      screen(vm) {
        restCycle(vm, timer, RestEnd.RunsOut)
        workouts.flow.update { current ->
          current?.let { record ->
            val block = record.plan.blocks[0]
            val items =
              block.items.mapIndexed { i, item -> if (i == 0) item.copy(sets = 3) else item }
            record.copy(plan = record.plan.copy(blocks = listOf(block.copy(items = items))))
          }
        }
        advanceUntilIdle()

        repeat(2) { restCycle(vm, timer, RestEnd.RunsOut) }
        assertEquals(0, hero(vm).itemIndex)
        restCycle(vm, timer, RestEnd.RunsOut)
        assertEquals(1, hero(vm).itemIndex)
      }
    }

  @Test
  fun `a failed block completion restores the counts with the shown page`() =
    runTest(dispatcher) {
      val block = setsBlock(item("first", 2, FIRST_REST), item("second", 2, SECOND_REST))
      val timer = FakeTimer()
      val workouts = FailingCompletionWorkouts(FakeRunWorkouts(recordOf(block, block)))
      val vm = viewModel(workouts, timer)
      screen(vm) {
        restCycle(vm, timer, RestEnd.RunsOut)
        vm.nextBlock()
        advanceUntilIdle()
        assertEquals(0, hero(vm).blockIndex)

        restCycle(vm, timer, RestEnd.RunsOut)
        assertEquals(1, hero(vm).itemIndex)
      }
    }

  private enum class RestEnd {
    RunsOut,
    ScreenSkip,
    NotificationSkip,
  }

  /** One Rest tap and its end through the real run paths. */
  private fun TestScope.restCycle(
    vm: WorkoutRunViewModel,
    timer: FakeTimer,
    end: RestEnd,
    block: Int = 0,
  ) {
    vm.onAdjustEvent(RunAdjustEvent.Rest)
    advanceUntilIdle()
    when (end) {
      RestEnd.RunsOut -> timer.emit(restStatus(TimerPhase.Finished, block))
      RestEnd.ScreenSkip -> vm.skipRest()
      // The notification Skip calls the runtime directly, bypassing skipRest().
      RestEnd.NotificationSkip -> timer.skipPhase()
    }
    advanceUntilIdle()
  }

  /** Keeps the screen subscribed, as the route does, so state and paging stay current. */
  private fun TestScope.screen(vm: WorkoutRunViewModel, body: TestScope.() -> Unit) {
    val collector: Job = launch { vm.state.collect {} }
    advanceUntilIdle()
    try {
      body()
    } finally {
      collector.cancel()
    }
  }

  private fun hero(vm: WorkoutRunViewModel): RunUiState =
    assertIs<RunScreenState.Ready>(vm.state.value).run

  private fun restStatus(phase: TimerPhase, block: Int = 0, startedAtNanos: Long? = null) =
    RunVmFixtures.status(
      block,
      phase,
      remaining = if (phase == TimerPhase.Finished) 0.seconds else FIRST_REST.seconds,
      restOnly = true,
      startedAtNanos = startedAtNanos,
    )

  private fun copyOf(saved: SavedStateHandle) =
    SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) })

  private fun item(id: String, sets: Int?, rest: Int?) =
    Item(id, null, sets, 5, null, null, null, null, rest, null)

  private fun setsBlock(vararg items: Item) =
    Block(
      BlockKind.Strength,
      BlockFormat.Sets,
      TimerSpec(null, null, null, null, null, null),
      items.toList(),
      null,
    )

  private fun recordOf(vararg blocks: Block): WorkoutRecord =
    RunVmFixtures.record().copy(plan = RunVmFixtures.plan.copy(blocks = blocks.toList()))

  private fun twoItemRecord() =
    recordOf(setsBlock(item("first", 2, FIRST_REST), item("second", 2, SECOND_REST)))

  private fun threeItemRecord() =
    recordOf(
      setsBlock(
        item("first", 2, FIRST_REST),
        item("second", 3, SECOND_REST),
        item("third", 2, THIRD_REST),
      ),
    )

  private fun viewModel(
    workouts: WorkoutRepository,
    timer: WorkoutTimerController,
    saved: SavedStateHandle = SavedStateHandle(),
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      if (workouts is FakeRunWorkouts) EditableRunWorkouts(workouts) else workouts,
      PreviewVmFixtures.catalog,
      timer,
      saved,
      text = { "Workout unavailable" },
      reworker = RecordingReworker(),
      clock = FixedClock(),
      appScope = noOpAppScope,
    )
}

/**
 * A timer service that reports a started rest only when the test emits it, as the real one does.
 */
private class AsyncRestTimer(private val base: FakeTimer) : WorkoutTimerController by base {
  override fun startRest(workoutId: String, blockIndex: Int, seconds: Int) {
    base.calls += "startRest $blockIndex $seconds"
  }
}

/** Marking a block done fails, so the run rolls back to the block it was on. */
private class FailingCompletionWorkouts(private val base: FakeRunWorkouts) :
  WorkoutRepository by base {
  override suspend fun markBlockCompleted(id: String, blockIndex: Int) {
    error("synthetic write failure")
  }
}
