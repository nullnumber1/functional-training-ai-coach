package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.log.MetconInputMode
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
  fun `a step-by-step position is present only for sets blocks`() =
    runTest(dispatcher) {
      assertEquals(0, content(viewModelAt(STRENGTH)).run.itemIndex)
      assertNull(content(viewModelAt(AMRAP)).run.itemIndex)
      assertNull(content(viewModelAt(WARMUP)).run.itemIndex)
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
      val amrap = viewModelAt(AMRAP)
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
  fun `the round counter survives a recreated view model`() =
    runTest(dispatcher) {
      val saved = SavedStateHandle()
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1)))
      val first = viewModel(workouts, saved = saved)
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
  fun `a finished metcon opens the result with the counted rounds once`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(AMRAP, timer = timer)
      repeat(4) {
        vm.roundTap()
        advanceUntilIdle()
      }
      assertNull(vm.sheet.value)

      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()
      val sheet = assertIs<RunSheet.Metcon>(vm.sheet.value)
      assertEquals(AMRAP, sheet.draft.blockIndex)
      assertEquals(MetconInputMode.RoundsAndReps, sheet.draft.mode)
      assertEquals(4, sheet.draft.rounds)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Manual),
      )
      advanceUntilIdle()
      assertNull(vm.sheet.value)
    }

  @Test
  fun `a finished warmup with intervals offers no result sheet`() =
    runTest(dispatcher) {
      assertNull(sheetAfterFinish(BlockKind.Warmup, BlockFormat.Intervals))
    }

  @Test
  fun `a finished metcon with intervals opens the result sheet`() =
    runTest(dispatcher) {
      val sheet =
        assertIs<RunSheet.Metcon>(sheetAfterFinish(BlockKind.Metcon, BlockFormat.Intervals))
      assertEquals(0, sheet.draft.blockIndex)
      assertEquals(MetconInputMode.Rounds, sheet.draft.mode)
    }

  @Test
  fun `a finished metcon with amrap opens the result sheet`() =
    runTest(dispatcher) {
      val sheet = assertIs<RunSheet.Metcon>(sheetAfterFinish(BlockKind.Metcon, BlockFormat.Amrap))
      assertEquals(0, sheet.draft.blockIndex)
      assertEquals(MetconInputMode.RoundsAndReps, sheet.draft.mode)
    }

  @Test
  fun `a for_time block that hits its cap preselects capped out`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModelAt(FOR_TIME, timer = timer)
      timer.emit(
        RunVmFixtures.status(FOR_TIME, TimerPhase.Finished, finishReason = FinishReason.TimeCap),
      )
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.Metcon>(vm.sheet.value)
      assertEquals(MetconInputMode.Time, sheet.draft.mode)
      assertEquals(600, sheet.draft.timeCapSec)
      assertTrue(sheet.draft.cappedOut)
    }

  @Test
  fun `saving the metcon result writes it and closes the sheet`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1)))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      timer.emit(RunVmFixtures.status(AMRAP, TimerPhase.Finished))
      advanceUntilIdle()
      val draft = assertIs<RunSheet.Metcon>(vm.sheet.value).draft

      vm.saveMetcon(draft.toResult())
      advanceUntilIdle()

      assertEquals(listOf(MetconResult(AMRAP, 0, 0, null, false)), workouts.metconWrites)
      assertNull(vm.sheet.value)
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
  fun `a set tap logs the planned set once and starts the rest`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0)))
      val vm = viewModel(workouts, timer)
      val row = content(vm).rows[1]

      vm.tapSet(row)
      vm.tapSet(row)
      advanceUntilIdle()
      vm.tapSet(content(vm).rows[1])
      advanceUntilIdle()

      assertEquals(listOf(SetLog(STRENGTH, 0, 1, 60.0, 5, null, true)), workouts.setWrites)
      assertEquals(listOf("startRest $STRENGTH $REST_SEC"), timer.calls)
    }

  @Test
  fun `the current exercise becomes the next one with an unmarked set`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()))
      advanceUntilIdle()
      assertEquals(0, content(vm).run.itemIndex)

      content(vm)
        .rows
        .filter { it.itemIndex == 0 }
        .forEach { row ->
          vm.tapSet(row)
          advanceUntilIdle()
        }

      val run = content(vm).run
      assertEquals(1, run.itemIndex)
      assertEquals("Cat cow", run.block.items[run.itemIndex!!].name)
    }

  @Test
  fun `rest starts only while the block still has an unmarked set`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(twoItemRecord()), timer)
      advanceUntilIdle()
      val rows = content(vm).rows

      val rest = "startRest $STRENGTH $REST_SEC"
      // The first three taps leave another planned set open, so each one starts a rest.
      listOf(1 to 1, 1 to 0, 0 to 1).forEach { (item, set) ->
        vm.tapSet(rows.first { it.itemIndex == item && it.setIndex == set })
        advanceUntilIdle()
      }
      assertEquals(listOf(rest, rest, rest), timer.calls)

      // The last planned set of the block does not start another rest.
      vm.tapSet(rows.first { it.itemIndex == 0 && it.setIndex == 0 })
      advanceUntilIdle()
      assertEquals(listOf(rest, rest, rest), timer.calls)
      assertEquals(4, content(vm).rows.count { it.done })
    }

  @Test
  fun `two taps waiting for one write start rest only once`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val base = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP)))
      val timer = FakeTimer()
      val vm = viewModel(GatedRunWorkouts(base, gate), timer)
      advanceUntilIdle()
      val rows = content(vm).rows
      assertEquals(2, rows.size)

      // Both coroutines read the same snapshot; the first write is held open until both have
      // passed the "already done" check and are waiting for the write mutex.
      vm.tapSet(rows[0])
      vm.tapSet(rows[1])
      runCurrent()
      assertEquals(emptyList(), base.setWrites)

      gate.complete(Unit)
      advanceUntilIdle()

      assertEquals(2, base.setWrites.size)
      assertEquals(listOf("startRest $STRENGTH $REST_SEC"), timer.calls)
    }

  @Test
  fun `a row outside the plan writes nothing`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0)))
      val vm = viewModel(workouts)
      val row = content(vm).rows[0]
      advanceUntilIdle()

      vm.tapSet(row.copy(setIndex = 2))
      vm.tapSet(row.copy(itemIndex = 1))
      advanceUntilIdle()

      assertEquals(emptyList(), workouts.setWrites)
    }

  @Test
  fun `an edited set is saved as done with the new values`() =
    runTest(dispatcher) {
      val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0)))
      val vm = viewModel(workouts)
      val row = content(vm).rows[0]

      vm.openSetEdit(row)
      vm.editSet(row, 65.0, 3)
      advanceUntilIdle()

      assertEquals(listOf(SetLog(STRENGTH, 0, 0, 65.0, 3, null, true)), workouts.setWrites)
      assertNull(vm.sheet.value)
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

  /** Runs one block's timer to Finished and returns whatever sheet the view model opened. */
  private fun TestScope.sheetAfterFinish(kind: BlockKind, format: BlockFormat): RunSheet? {
    val timer = FakeTimer()
    val vm = viewModel(FakeRunWorkouts(singleBlockRecord(kind, format)), timer)
    advanceUntilIdle()
    timer.emit(RunVmFixtures.status(0, TimerPhase.Finished, finishReason = FinishReason.Completed))
    advanceUntilIdle()
    return vm.sheet.value
  }

  /** A sets block with two exercises of two planned sets each, both known to the catalog. */
  private fun twoItemRecord(): WorkoutRecord {
    val strength = RunVmFixtures.plan.blocks[STRENGTH]
    return RunVmFixtures.record(completedBlocks = setOf(WARMUP))
      .copy(
        plan =
          RunVmFixtures.plan.copy(
            blocks =
              RunVmFixtures.plan.blocks.mapIndexed { index, block ->
                if (index == STRENGTH) {
                  block.copy(
                    items =
                      listOf(strength.items[0], strength.items[0].copy(exerciseId = "cat_cow")),
                  )
                } else {
                  block
                }
              },
          ),
      )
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

  /** A one-block record, so the finished timer belongs to the block under test. */
  private fun singleBlockRecord(kind: BlockKind, format: BlockFormat): WorkoutRecord {
    val template = RunVmFixtures.plan.blocks[0]
    return RunVmFixtures.record()
      .copy(
        plan =
          RunVmFixtures.plan.copy(
            blocks =
              listOf(
                template.copy(
                  kind = kind,
                  format = format,
                  timer = TimerSpec(null, null, null, 30, 30, 4),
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

/** Holds the first set write open so two taps overlap on the same pre-write snapshot. */
private class GatedRunWorkouts(
  private val base: FakeRunWorkouts,
  private val gate: CompletableDeferred<Unit>,
) : WorkoutRepository by base {
  override suspend fun logSet(id: String, log: SetLog) {
    gate.await()
    base.logSet(id, log)
  }
}
