package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.FOR_TIME
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.REST_SEC
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val ERROR_TEXT = "Workout unavailable"

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRunViewModelTest {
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
  fun `opening a generated workout starts it`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(RunVmFixtures.record(status = WorkoutStatus.Generated))
      viewModel(workouts)
      advanceUntilIdle()

      assertEquals(1, workouts.startCalls)
      assertEquals(WorkoutStatus.InProgress, workouts.flow.value?.status)
    }

  @Test
  fun `an in-progress workout is not started again`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(RunVmFixtures.record())
      viewModel(workouts)
      advanceUntilIdle()

      assertEquals(0, workouts.startCalls)
    }

  @Test
  fun `a restarted run opens the first block not marked done`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1))))
      assertEquals(AMRAP, content(vm).run.blockIndex)
    }

  @Test
  fun `with every block done a fresh run offers only the finish action`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1, 2, 3))))
      val run = content(vm).run
      assertNull(vm.currentBlockIndex.value)
      assertNull(run.timer)
      assertFalse(run.timerAvailable)
      assertFalse(run.canCountRounds)
      assertFalse(run.canFinishEarly)
      assertNull(run.remainingMinutes)
      assertNull(run.itemIndex)
      assertTrue(run.isLastBlock)
      assertTrue(run.isFinished)
    }

  @Test
  fun `a recreated run with every block done never reopens a completed block`() =
    runTest(dispatcher) {
      val saved = SavedStateHandle()
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1)))
      val first = viewModel(workouts, saved = saved)
      advanceUntilIdle()
      assertEquals(AMRAP, content(first).run.blockIndex)

      workouts.flow.value = RunVmFixtures.record(completedBlocks = setOf(0, 1, 2, 3))
      val second = viewModel(workouts, saved = saved)
      assertNull(content(second).run.timer)
      assertNull(second.currentBlockIndex.value)
      assertTrue(content(second).run.isLastBlock)
      assertTrue(content(second).run.isFinished)
    }

  @Test
  fun `state goes from loading to ready`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      vm.state.test {
        assertEquals(RunScreenState.Loading, awaitItem())
        val ready = assertIs<RunScreenState.Ready>(awaitItem())
        assertEquals(STRENGTH, ready.run.blockIndex)
        assertEquals(0, ready.run.itemIndex)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a missing workout is an error`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(null))
      vm.state.test {
        assertEquals(RunScreenState.Loading, awaitItem())
        assertEquals(ERROR_TEXT, assertIs<RunScreenState.Error>(awaitItem()).message)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a read failure is an error`() =
    runTest(dispatcher) {
      val workouts =
        object : WorkoutRepository by PreviewVmFixtures.workouts {
          override fun observe(id: String): Flow<WorkoutRecord?> = flow { error("read failed") }
        }
      val vm = viewModel(workouts)
      vm.state.test {
        assertEquals(RunScreenState.Loading, awaitItem())
        assertEquals(ERROR_TEXT, assertIs<RunScreenState.Error>(awaitItem()).message)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `every format has a shown position for the exercise pager`() =
    runTest(dispatcher) {
      assertEquals(0, content(viewModelAt(STRENGTH)).run.itemIndex)
      assertEquals(0, content(viewModelAt(AMRAP)).run.itemIndex)
      assertEquals(0, content(viewModelAt(WARMUP)).run.itemIndex)
    }

  @Test
  fun `paging to an exercise survives a recreated run and resets on the next block`() =
    runTest(dispatcher) {
      val base = RunVmFixtures.record()
      val first = base.plan.blocks[0].items[0]
      val record =
        base.copy(
          plan =
            base.plan.copy(
              blocks =
                base.plan.blocks.mapIndexed { index, block ->
                  if (index == 0) block.copy(items = List(3) { first }) else block
                },
            ),
        )
      val saved = SavedStateHandle()
      val vm = viewModel(FakeRunWorkouts(record), saved = saved)
      advanceUntilIdle()
      assertEquals(0, content(vm).run.itemIndex)

      vm.onExerciseShown(1)
      assertEquals(1, content(vm).run.itemIndex)

      val restored = viewModel(FakeRunWorkouts(record), saved = saved)
      assertEquals(1, content(restored).run.itemIndex)

      vm.nextBlock()
      advanceUntilIdle()
      val run = content(vm).run
      assertEquals(1, run.blockIndex)
      // The page belongs to the finished block: the new one opens at its first exercise.
      assertEquals(0, run.itemIndex)
    }

  @Test
  fun `a completed sets page is shown when swiped to and keeps rest in sync`() =
    runTest(dispatcher) {
      val base = RunVmFixtures.record(completedBlocks = setOf(0))
      val template = base.plan.blocks[STRENGTH].items[0]
      val record =
        base.copy(
          plan =
            base.plan.copy(
              blocks =
                base.plan.blocks.mapIndexed { index, block ->
                  if (index == STRENGTH) {
                    block.copy(
                      items =
                        listOf(
                          template.copy(restSec = 30),
                          template.copy(exerciseId = "second-movement", restSec = 90),
                        ),
                    )
                  } else block
                },
            ),
          setLogs =
            listOf(
              SetLog(STRENGTH, 0, 0, null, null, null, true),
              SetLog(STRENGTH, 0, 1, null, null, null, true),
            ),
        )
      val vm = viewModel(FakeRunWorkouts(record))
      val initial = content(vm).run
      assertEquals(1, initial.itemIndex)
      assertEquals(90, initial.restSec)

      // A finished item may be looked at again (#439): the page and its rest are shown.
      assertTrue(vm.onExerciseShown(0))
      val finished = content(vm).run
      assertEquals(0, finished.itemIndex)
      assertEquals(30, finished.restSec)

      assertTrue(vm.onExerciseShown(1))
      assertEquals(1, content(vm).run.itemIndex)
    }

  @Test
  fun `an emom block shows the position of the current interval`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(emomRecord()), timer)
      advanceUntilIdle()
      assertEquals(0, content(vm).run.itemIndex)

      timer.emit(RunVmFixtures.status(0, TimerPhase.Work, round = 2, totalRounds = 4))
      val run = content(vm).run
      assertEquals(1, run.itemIndex)
      assertEquals("Back squat", run.block.items[run.itemIndex!!].name)

      timer.emit(RunVmFixtures.status(0, TimerPhase.Countdown, round = 0, totalRounds = 4))
      assertEquals(0, content(vm).run.itemIndex)
    }

  @Test
  fun `start then pause then resume drive the timer of a timed block`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(AMRAP, timer = timer)

      vm.startPause()
      advanceUntilIdle()
      vm.startPause()
      advanceUntilIdle()
      vm.startPause()
      advanceUntilIdle()

      assertEquals(listOf("startBlock 2 Amrap", "pause", "resume"), timer.calls)
    }

  @Test
  fun `a finished run starts again on the start control`() =
    runTest(dispatcher) {
      val timer = FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Finished))
      val vm = viewModelAt(AMRAP, timer = timer)

      vm.startPause()
      advanceUntilIdle()

      assertEquals(listOf("startBlock 2 Amrap"), timer.calls)
    }

  @Test
  fun `start on an untimed block does not reach the timer engine`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(WARMUP, timer = timer)

      vm.startPause()
      advanceUntilIdle()

      assertEquals(emptyList(), timer.calls)
    }

  /** The screen derives play availability from the format, not from a currently visible clock. */
  @Test
  fun `timer availability follows the block format`() =
    runTest(dispatcher) {
      assertTrue(content(viewModelAt(AMRAP)).run.timerAvailable)
      assertFalse(content(viewModelAt(WARMUP)).run.timerAvailable)
      assertFalse(content(viewModelAt(STRENGTH)).run.timerAvailable)
    }

  @Test
  fun `timer phases and progress map from the status of this block only`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(AMRAP, timer = timer)

      val ready = content(vm).run.timer
      assertEquals(RunPhase.Ready, ready?.phase)
      assertEquals(300.seconds, ready?.remaining)
      assertEquals(0f, ready?.progress)

      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Work, 60.seconds, 240.seconds))
      val work = content(vm).run.timer
      assertEquals(RunPhase.Work, work?.phase)
      assertEquals(240.seconds, work?.remaining)
      assertEquals(0.2f, work?.progress ?: -1f, 0.0001f)

      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Rest, 5.seconds, 15.seconds, paused = true))
      val rest = content(vm).run.timer
      assertEquals(RunPhase.Rest, rest?.phase)
      assertEquals(true, rest?.paused)

      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Finished))
      assertEquals(RunPhase.Finished, content(vm).run.timer?.phase)
      assertEquals(1f, content(vm).run.timer?.progress)

      // A status of another block is not this block's clock: the block is Ready again.
      timer.emit(RunVmFixtures.status(STRENGTH, TimerPhase.Work, 1.seconds, 9.seconds))
      assertEquals(RunPhase.Ready, content(vm).run.timer?.phase)
    }

  @Test
  fun `rounds show only for timers with more than one round`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(AMRAP, timer = timer)

      timer.emit(
        RunVmFixtures.status(
          AMRAP,
          TimerPhase.Work,
          1.seconds,
          9.seconds,
          round = 3,
          totalRounds = 8,
        ),
      )
      assertEquals(3, content(vm).run.timer?.round)
      assertEquals(8, content(vm).run.timer?.totalRounds)

      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Work, 1.seconds, 9.seconds))
      assertNull(content(vm).run.timer?.round)
    }

  @Test
  fun `a sets block shows a clock only while the rest between sets runs`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(STRENGTH, timer = timer)
      assertNull(content(vm).run.timer)

      timer.emit(
        RunVmFixtures.status(STRENGTH, TimerPhase.Rest, 10.seconds, 80.seconds, restOnly = true),
      )
      assertEquals(RunPhase.Rest, content(vm).run.timer?.phase)

      timer.emit(RunVmFixtures.status(STRENGTH, TimerPhase.Finished, restOnly = true))
      assertNull(content(vm).run.timer)
    }

  @Test
  fun `round taps count on amrap and are ignored on sets`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val amrap = viewModelAt(AMRAP, timer = timer)
      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Work, remaining = 60.seconds))
      advanceUntilIdle()
      repeat(3) {
        amrap.roundTap()
        advanceUntilIdle()
      }
      assertEquals(3, content(amrap).run.roundsCounted)
      assertTrue(content(amrap).run.canCountRounds)

      val sets = viewModelAt(STRENGTH)
      sets.roundTap()
      advanceUntilIdle()
      assertEquals(0, content(sets).run.roundsCounted)
    }

  @Test
  fun `a round tap on a ready amrap leaves the count at zero`() =
    runTest(dispatcher) {
      val amrap = viewModelAt(AMRAP)
      assertEquals(RunPhase.Ready, content(amrap).run.timer?.phase)

      amrap.roundTap()
      advanceUntilIdle()
      assertEquals(0, content(amrap).run.roundsCounted)

      val timer = FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Work, remaining = 60.seconds))
      val running = viewModelAt(AMRAP, timer = timer)
      running.roundTap()
      advanceUntilIdle()
      assertEquals(1, content(running).run.roundsCounted)
    }

  @Test
  fun `the round counter survives a recreated view model`() =
    runTest(dispatcher) {
      val saved = SavedStateHandle()
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1)))
      val timer = FakeTimer()
      val first = viewModel(workouts, timer = timer, saved = saved)
      advanceUntilIdle()
      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Work, remaining = 60.seconds))
      advanceUntilIdle()
      repeat(2) {
        first.roundTap()
        advanceUntilIdle()
      }

      val second = viewModel(workouts, saved = saved)
      assertEquals(2, content(second).run.roundsCounted)
    }

  @Test
  fun `finish early ends only a running for_time block`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(FOR_TIME, timer = timer)
      vm.finishEarly()
      advanceUntilIdle()
      assertEquals(emptyList(), timer.calls)

      timer.emit(RunVmFixtures.status(FOR_TIME, TimerPhase.Work, 30.seconds, 570.seconds))
      assertTrue(content(vm).run.canFinishEarly)
      vm.finishEarly()
      advanceUntilIdle()
      assertEquals(listOf("finish"), timer.calls)
    }

  @Test
  fun `set rows follow the plan and the logged facts`() =
    runTest(dispatcher) {
      val logged = SetLog(STRENGTH, 0, 0, 62.5, 4, null, true)
      val vm =
        viewModel(
          FakeRunWorkouts(
            RunVmFixtures.record(completedBlocks = setOf(0), setLogs = listOf(logged)),
          ),
        )

      assertEquals(
        listOf(
          SetRowUi(0, 0, "Back squat", 60.0, 5, 62.5, 4, true, blockIndex = STRENGTH),
          SetRowUi(0, 1, "Back squat", 60.0, 5, null, null, false, blockIndex = STRENGTH),
        ),
        content(vm).rows,
      )
    }

  @Test
  fun `next block marks it done, stops the timer and moves on`() =
    runTest(dispatcher) {
      val timer = FakeTimer(RunVmFixtures.status(STRENGTH, TimerPhase.Rest, restOnly = true))
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0)))
      val vm = viewModel(workouts, timer)
      assertEquals(STRENGTH, content(vm).run.blockIndex)

      vm.nextBlock()
      vm.nextBlock()
      advanceUntilIdle()

      assertEquals(listOf(STRENGTH), workouts.completedWrites)
      assertEquals(listOf("stop"), timer.calls)
      assertEquals(AMRAP, content(vm).run.blockIndex)
    }

  @Test
  fun `next on the last block opens the summary`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1, 2)))
      val vm = viewModel(workouts)
      advanceUntilIdle()

      vm.events.test {
        vm.nextBlock()
        assertEquals(RunEvent.OpenSummary(RunVmFixtures.ID), awaitItem())
      }
      assertEquals(listOf(FOR_TIME), workouts.completedWrites)
    }

  /** The Rest action and its label change with the block in one frame, with no stale frame. */
  @Test
  fun `next block switches the rest action without a frame of the previous block`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0))))
      val frames = mutableListOf<RunScreenState>()
      val collector = launch { vm.state.collect { frames += it } }
      advanceUntilIdle()
      val start = assertIs<RunScreenState.Ready>(vm.state.value).run
      assertEquals(STRENGTH, start.blockIndex)
      assertEquals(REST_SEC, start.restSec)
      frames.clear()

      vm.nextBlock()
      advanceUntilIdle()
      collector.cancel()

      assertTrue(frames.isNotEmpty())
      frames.forEach { frame ->
        val run = (frame as RunScreenState.Ready).run
        assertEquals(
          AMRAP,
          run.blockIndex,
          "frames: ${frames.map { (it as RunScreenState.Ready).run.blockIndex to it.run.restSec }}",
        )
        assertNull(run.restSec)
      }
    }

  /** The count is reset with the anchor, not after the completion write (review of #233). */
  @Test
  fun `next block resets the round count while the completion write is pending`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val base = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)))
      val timer = FakeTimer()
      val vm = viewModel(GatedCompletionWorkouts(base, gate), timer = timer)
      val frames = mutableListOf<RunScreenState>()
      val collector = launch { vm.state.collect { frames += it } }
      advanceUntilIdle()
      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Work, remaining = 60.seconds))
      advanceUntilIdle()
      repeat(3) {
        vm.roundTap()
        advanceUntilIdle()
      }
      val start = assertIs<RunScreenState.Ready>(vm.state.value).run
      assertEquals(AMRAP, start.blockIndex)
      assertEquals(3, start.roundsCounted)
      frames.clear()

      vm.nextBlock()
      runCurrent()
      // The completion write is still held open, so these are the intermediate frames.
      assertTrue(frames.isNotEmpty())
      gate.complete(Unit)
      advanceUntilIdle()
      collector.cancel()

      assertTrue(frames.isNotEmpty())
      frames.forEach { frame ->
        val run = (frame as RunScreenState.Ready).run
        assertEquals(FOR_TIME, run.blockIndex)
        assertEquals(
          0,
          run.roundsCounted,
          "frames: ${frames.map { (it as RunScreenState.Ready).run.roundsCounted }}",
        )
      }
      assertEquals(listOf(AMRAP), base.completedWrites)
    }

  /** A one-block EMOM record with two positions, so the timer's interval selects the hero. */
  private fun emomRecord(): WorkoutRecord {
    val template = RunVmFixtures.plan.blocks[0]
    return RunVmFixtures.record()
      .copy(
        plan =
          RunVmFixtures.plan.copy(
            blocks =
              listOf(
                template.copy(
                  format = BlockFormat.Emom,
                  timer =
                    TimerSpec(
                      durationSec = null,
                      timeCapSec = null,
                      intervalSec = 60,
                      workSec = null,
                      restSec = null,
                      rounds = 4,
                    ),
                  items =
                    listOf(template.items[0], template.items[0].copy(exerciseId = "back-squat")),
                ),
              ),
          ),
      )
  }

  private fun TestScope.viewModelAt(
    block: Int,
    timer: FakeTimer = FakeTimer(),
  ): WorkoutRunViewModel {
    val vm =
      viewModel(
        FakeRunWorkouts(RunVmFixtures.record(completedBlocks = (0 until block).toSet())),
        timer,
      )
    advanceUntilIdle()
    return vm
  }

  private fun viewModel(
    workouts: WorkoutRepository,
    timer: FakeTimer = FakeTimer(),
    saved: SavedStateHandle = SavedStateHandle(),
    reworker: WorkoutReworker = RecordingReworker(),
    clock: Clock = FixedClock(),
    catalog: CatalogRepository = PreviewVmFixtures.catalog,
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      if (workouts is FakeRunWorkouts) EditableRunWorkouts(workouts) else workouts,
      catalog,
      timer,
      saved,
      text = { ERROR_TEXT },
      reworker = reworker,
      clock = clock,
      appScope = noOpAppScope,
    )

  /**
   * Collects both derived flows until the combined flow settles. A background-scope collector would
   * not run under advanceUntilIdle, so these are regular children cancelled afterwards.
   */
  private fun TestScope.content(vm: WorkoutRunViewModel): RunContent {
    val stateCollector = launch { vm.state.collect {} }
    val rowsCollector = launch { vm.rows.collect {} }
    advanceUntilIdle()
    stateCollector.cancel()
    rowsCollector.cancel()
    return RunContent(assertIs<RunScreenState.Ready>(vm.state.value).run, vm.rows.value)
  }

  private data class RunContent(val run: RunUiState, val rows: List<SetRowUi>)
}

/** Holds the block-completion write open so a test can inspect intermediate screen states. */
private class GatedCompletionWorkouts(
  private val base: FakeRunWorkouts,
  private val gate: CompletableDeferred<Unit>,
) : WorkoutRepository by base {
  override suspend fun markBlockCompleted(id: String, blockIndex: Int) {
    gate.await()
    base.markBlockCompleted(id, blockIndex)
  }
}
