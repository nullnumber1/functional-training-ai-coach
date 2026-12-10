package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.addItem
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.core.model.withTimer
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import com.nullnumber1.aifit.features.workout.preview.ReworkErrorKind
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.DeleteItem
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.FeedbackChange
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Open
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.OpenItem
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.OpenPicker
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.OpenTimer
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.PickExercise
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Rework
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.SaveItem
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.SaveTimer
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.FOR_TIME
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val ERROR_TEXT = "Workout unavailable"

/** In-run Adjust sheet: feedback rework and manual edits of unfinished blocks (#93). */
@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutRunAdjustViewModelTest {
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
  fun `feedback rework rewrites the plan through the flow and keeps the current block`() =
    runTest(dispatcher) {
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      val calls = mutableListOf<Pair<String, String>>()
      val reworker = WorkoutReworker { id, feedback ->
        calls += id to feedback
        val before = checkNotNull(workouts.get(id)).plan
        val after = before.copy(title = "Reworked plan")
        workouts.applyEdit(id, Edit(FIXED_NOW, EditSource.AiFeedback, feedback, before, after))
        ReworkOutcome.Reworked
      }
      val vm = viewModel(workouts, reworker = reworker)
      advanceUntilIdle()
      assertEquals(STRENGTH, content(vm).run.blockIndex)

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      assertEquals(
        listOf(STRENGTH, AMRAP, FOR_TIME),
        assertNotNull(vm.adjust.value).blocks.map { it.index },
      )
      send(vm, FeedbackChange("less pressing"), Rework)

      assertEquals(listOf(RunVmFixtures.ID to "less pressing"), calls)
      assertNull(vm.adjust.value)
      assertNull(vm.sheet.value)
      assertEquals("Reworked plan", content(vm).run.title)
      assertEquals(STRENGTH, content(vm).run.blockIndex)
    }

  @Test
  fun `a failed rework reports its error and keeps the sheet and the text`() =
    runTest(dispatcher) {
      val reworker = RecordingReworker(ReworkOutcome.Failed(AiFailureKind.Server, emptyList()))
      val vm = viewModel(FakeRunWorkouts(RunVmFixtures.record()), reworker = reworker)
      advanceUntilIdle()
      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, FeedbackChange("less pressing"), Rework)

      val draft = assertNotNull(vm.adjust.value)
      assertEquals(ReworkErrorKind.Server, draft.error)
      assertEquals("less pressing", draft.feedback)
      assertTrue(!draft.reworking)
    }

  @Test
  fun `manual edits of an unfinished block write one manual edit`() =
    runTest(dispatcher) {
      val original = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
      val edited = original.plan.blocks[STRENGTH].items[0].copy(sets = 4)
      val timer = TimerSpec(120, null, null, null, null, null)
      val cases =
        listOf(
          listOf<RunAdjustEvent>(OpenItem(STRENGTH, 0), SaveItem(STRENGTH, 0, edited)) to
            original.plan.withItem(STRENGTH, 0, edited),
          listOf<RunAdjustEvent>(OpenTimer(STRENGTH), SaveTimer(STRENGTH, timer)) to
            original.plan.withTimer(STRENGTH, timer),
          listOf<RunAdjustEvent>(OpenItem(STRENGTH, 0), DeleteItem(STRENGTH, 0)) to
            original.plan.removeItem(STRENGTH, 0),
          listOf<RunAdjustEvent>(
            OpenPicker(STRENGTH),
            PickExercise(ExerciseOption("back-squat", "Back squat", MovementPattern.Squat)),
          ) to original.plan.addItem(STRENGTH, newItem("back-squat")),
        )
      cases.forEach { (events, after) ->
        val workouts = EditableRunWorkouts(FakeRunWorkouts(original))
        val vm = viewModel(workouts)
        advanceUntilIdle()
        vm.onAdjustEvent(Open)
        advanceUntilIdle()
        send(vm, *events.toTypedArray())
        assertEquals(
          Edit(FIXED_NOW, EditSource.Manual, null, original.plan, after),
          workouts.edits.single(),
        )
        assertNull(vm.sheet.value)
      }
    }

  @Test
  fun `edits of a block with a recorded fact are ignored`() =
    runTest(dispatcher) {
      // D19 freezes a block with any fact, not only a completed one.
      val frozen =
        listOf(
          RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)),
          RunVmFixtures.record(setLogs = listOf(SetLog(STRENGTH, 0, 0, 60.0, 5, null, true))),
          RunVmFixtures.record()
            .copy(metconResults = listOf(MetconResult(STRENGTH, 2, 0, null, false))),
        )
      val timer = TimerSpec(120, null, null, null, null, null)
      val cases =
        listOf(
          listOf<RunAdjustEvent>(OpenItem(STRENGTH, 0), SaveItem(STRENGTH, 0, newItem("changed"))),
          listOf<RunAdjustEvent>(OpenTimer(STRENGTH), SaveTimer(STRENGTH, timer)),
          listOf<RunAdjustEvent>(OpenItem(STRENGTH, 0), DeleteItem(STRENGTH, 0)),
          listOf<RunAdjustEvent>(
            OpenPicker(STRENGTH),
            PickExercise(ExerciseOption("back-squat", "Back squat", MovementPattern.Squat)),
          ),
        )
      frozen.forEach { record ->
        cases.forEach { events ->
          val workouts = EditableRunWorkouts(FakeRunWorkouts(record))
          val vm = viewModel(workouts)
          advanceUntilIdle()
          vm.onAdjustEvent(Open)
          advanceUntilIdle()
          send(vm, *events.toTypedArray())
          assertTrue(workouts.edits.isEmpty())
        }
      }
    }

  @Test
  fun `a failed manual edit is swallowed and keeps the sheet open`() =
    runTest(dispatcher) {
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, OpenItem(STRENGTH, 0))
      val opened = assertNotNull(vm.sheet.value)
      assertEquals(
        MovementPattern.Squat,
        assertIs<RunSheet.ItemEdit>(opened).draft.pattern,
      )

      workouts.failApply = true
      send(vm, SaveItem(STRENGTH, 0, newItem("changed")))

      assertTrue(workouts.edits.isEmpty())
      assertEquals(opened, vm.sheet.value)
    }

  @Test
  fun `a metcon result sheet preserves the adjust draft and returns to it on dismissal`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm =
        viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1))), timer)
      advanceUntilIdle()
      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, FeedbackChange("less pressing"))

      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()
      assertIs<RunSheet.Metcon>(vm.sheet.value)
      assertEquals("less pressing", assertNotNull(vm.adjust.value).feedback)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      advanceUntilIdle()
      assertNull(vm.sheet.value)
      assertEquals("less pressing", assertNotNull(vm.adjust.value).feedback)
    }

  @Test
  fun `deleting the last item of the last block keeps finishing the workout`() =
    runTest(dispatcher) {
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1, 2))))
      val vm = viewModel(workouts)
      advanceUntilIdle()
      assertEquals(FOR_TIME, content(vm).run.blockIndex)

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, OpenItem(FOR_TIME, 0), DeleteItem(FOR_TIME, 0))

      assertEquals(3, checkNotNull(workouts.get(RunVmFixtures.ID)).plan.blocks.size)
      assertEquals(AMRAP, content(vm).run.blockIndex)

      val events = mutableListOf<RunEvent>()
      val collector = launch { vm.events.collect { events += it } }
      vm.nextBlock()
      advanceUntilIdle()
      collector.cancel()
      assertEquals(listOf<RunEvent>(RunEvent.OpenSummary(RunVmFixtures.ID)), events)
    }

  @Test
  fun `a rework with fewer blocks keeps finishing the workout`() =
    runTest(dispatcher) {
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1, 2))))
      val reworker = WorkoutReworker { id, feedback ->
        val before = checkNotNull(workouts.get(id)).plan
        val after = before.copy(blocks = before.blocks.dropLast(1))
        workouts.applyEdit(id, Edit(FIXED_NOW, EditSource.AiFeedback, feedback, before, after))
        ReworkOutcome.Reworked
      }
      val vm = viewModel(workouts, reworker = reworker)
      advanceUntilIdle()

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, FeedbackChange("shorter"), Rework)
      assertEquals(3, checkNotNull(workouts.get(RunVmFixtures.ID)).plan.blocks.size)

      val events = mutableListOf<RunEvent>()
      val collector = launch { vm.events.collect { events += it } }
      vm.nextBlock()
      advanceUntilIdle()
      collector.cancel()
      assertEquals(listOf<RunEvent>(RunEvent.OpenSummary(RunVmFixtures.ID)), events)
    }

  @Test
  fun `dismissing Adjust cancels an in-progress rework`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1))))
      val reworker = WorkoutReworker { id, feedback ->
        gate.await()
        val before = checkNotNull(workouts.get(id)).plan
        workouts.applyEdit(
          id,
          Edit(FIXED_NOW, EditSource.AiFeedback, feedback, before, before.copy(title = "Late")),
        )
        ReworkOutcome.Reworked
      }
      val vm = viewModel(workouts, reworker = reworker)
      advanceUntilIdle()

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      vm.onAdjustEvent(FeedbackChange("less pressing"))
      vm.onAdjustEvent(Rework)
      runCurrent()
      vm.onAdjustEvent(RunAdjustEvent.Dismiss)
      gate.complete(Unit)
      advanceUntilIdle()

      assertTrue(workouts.edits.isEmpty())
      assertNull(vm.adjust.value)
    }

  @Test
  fun `a rework answer leaves a metcon result sheet open`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val timer = FakeTimer()
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1))))
      val reworker = WorkoutReworker { id, feedback ->
        gate.await()
        val before = checkNotNull(workouts.get(id)).plan
        workouts.applyEdit(
          id,
          Edit(FIXED_NOW, EditSource.AiFeedback, feedback, before, before.copy(title = "Reworked")),
        )
        ReworkOutcome.Reworked
      }
      val vm = viewModel(workouts, timer, reworker = reworker)
      advanceUntilIdle()

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      vm.onAdjustEvent(FeedbackChange("less pressing"))
      vm.onAdjustEvent(Rework)
      runCurrent()
      timer.emit(
        RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
      )
      advanceUntilIdle()
      assertIs<RunSheet.Metcon>(vm.sheet.value)

      gate.complete(Unit)
      advanceUntilIdle()
      assertIs<RunSheet.Metcon>(vm.sheet.value)
      assertEquals("Reworked", checkNotNull(workouts.get(RunVmFixtures.ID)).plan.title)
    }

  @Test
  fun `editing the timer of the current block restarts its running timer`() =
    runTest(dispatcher) {
      val timer = FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Work, 60.seconds, 240.seconds))
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1))))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()

      val edited = TimerSpec(90, null, null, null, null, null)
      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, OpenTimer(AMRAP), SaveTimer(AMRAP, edited))

      assertEquals(listOf("startBlock $AMRAP Amrap"), timer.calls)
      assertEquals(edited, timer.lastSpec)
    }

  @Test
  fun `a rework changing the current timer restarts its running timer`() =
    runTest(dispatcher) {
      val timer = FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Work, 60.seconds, 240.seconds))
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1))))
      val edited = TimerSpec(90, null, null, null, null, null)
      val reworker = WorkoutReworker { id, feedback ->
        val before = checkNotNull(workouts.get(id)).plan
        val after = before.withTimer(AMRAP, edited)
        workouts.applyEdit(id, Edit(FIXED_NOW, EditSource.AiFeedback, feedback, before, after))
        ReworkOutcome.Reworked
      }
      val vm = viewModel(workouts, timer, reworker = reworker)
      advanceUntilIdle()

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, FeedbackChange("shorter"), Rework)

      assertEquals(listOf("startBlock $AMRAP Amrap"), timer.calls)
      assertEquals(edited, timer.lastSpec)
    }

  @Test
  fun `deleting the running block stops its timer and selects an uncompleted block`() =
    runTest(dispatcher) {
      // A fifth block keeps an uncompleted block in the plan after the running block is removed,
      // so the run has somewhere to move without falling back to a completed block.
      val formats =
        listOf(
          BlockFormat.Amrap to TimerSpec(300, null, null, null, null, null),
          BlockFormat.Emom to TimerSpec(null, null, 60, null, null, 4),
          BlockFormat.ForTime to TimerSpec(null, 600, null, null, null, null),
        )
      formats.forEach { (format, spec) ->
        val template = RunVmFixtures.plan.blocks
        val plan =
          RunVmFixtures.plan.copy(
            blocks =
              template.take(2) +
                template[AMRAP].copy(format = format, timer = spec) +
                template[STRENGTH] +
                template[STRENGTH],
          )
        val workouts =
          EditableRunWorkouts(
            FakeRunWorkouts(
              RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)).copy(plan = plan),
            ),
          )
        val timer = FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Work, 60.seconds, 240.seconds))
        val vm = viewModel(workouts, timer)
        advanceUntilIdle()
        assertEquals(AMRAP, content(vm).run.blockIndex)

        vm.onAdjustEvent(Open)
        advanceUntilIdle()
        send(vm, OpenItem(AMRAP, 0), DeleteItem(AMRAP, 0))

        val blocks = checkNotNull(workouts.get(RunVmFixtures.ID)).plan.blocks
        assertEquals(4, blocks.size)
        assertTrue("stop" in timer.calls, "$format timer was not stopped")
        assertNull(timer.status.value, "$format timer is still active")
        val selected = content(vm).run.blockIndex
        assertEquals(FOR_TIME - 1, selected)
        assertTrue(selected in blocks.indices)
        assertTrue(selected !in setOf(WARMUP, STRENGTH), "$format selected a completed block")
        assertTrue(timer.calls.none { it.startsWith("startBlock") }, "$format restarted silently")
      }
    }

  @Test
  fun `a rework inserting a block before the current one stops the timer and follows the block`() =
    runTest(dispatcher) {
      // Only the completed warmup is locked, so inserting after it is a rework production accepts.
      // The current block keeps its identity at the next index; its old timer belongs to the
      // inserted block now and must be stopped before that index is reused (#21).
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      val timer =
        FakeTimer(RunVmFixtures.status(STRENGTH, TimerPhase.Work, 60.seconds, 240.seconds))
      val reworker = WorkoutReworker { id, feedback ->
        val before = checkNotNull(workouts.get(id)).plan
        val inserted = before.blocks[STRENGTH].copy(note = "inserted")
        val after =
          before.copy(blocks = listOf(before.blocks[WARMUP], inserted) + before.blocks.drop(1))
        workouts.applyEdit(id, Edit(FIXED_NOW, EditSource.AiFeedback, feedback, before, after))
        ReworkOutcome.Reworked
      }
      val vm = viewModel(workouts, timer, reworker = reworker)
      advanceUntilIdle()
      assertEquals(STRENGTH, content(vm).run.blockIndex)

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, FeedbackChange("insert"), Rework)

      val after = checkNotNull(workouts.get(RunVmFixtures.ID)).plan.blocks
      assertEquals(5, after.size)
      assertNull(timer.status.value)
      assertEquals(STRENGTH + 1, content(vm).run.blockIndex)
      assertEquals(RunVmFixtures.plan.blocks[STRENGTH], after[STRENGTH + 1])
      assertTrue(timer.calls.none { it.startsWith("startBlock") })
    }

  @Test
  fun `appending a block after the current one keeps its timer running`() =
    runTest(dispatcher) {
      val timer = FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Work, 60.seconds, 240.seconds))
      val workouts =
        EditableRunWorkouts(
          FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH))),
        )
      val reworker = WorkoutReworker { id, feedback ->
        val before = checkNotNull(workouts.get(id)).plan
        val after = before.copy(blocks = before.blocks + before.blocks.last())
        workouts.applyEdit(id, Edit(FIXED_NOW, EditSource.AiFeedback, feedback, before, after))
        ReworkOutcome.Reworked
      }
      val vm = viewModel(workouts, timer, reworker = reworker)
      advanceUntilIdle()
      assertEquals(AMRAP, content(vm).run.blockIndex)

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, FeedbackChange("append"), Rework)

      assertEquals(5, checkNotNull(workouts.get(RunVmFixtures.ID)).plan.blocks.size)
      assertEquals(AMRAP, content(vm).run.blockIndex)
      assertEquals(AMRAP, timer.status.value?.blockIndex)
      assertTrue("stop" !in timer.calls)
      assertTrue(timer.calls.none { it.startsWith("startBlock") })
    }

  @Test
  fun `deleting a finished block gives the block taking its index a clean timer`() =
    runTest(dispatcher) {
      // The AMRAP finished, its result was dismissed and the owner removes the block in Adjust.
      // The finished status and counted rounds belong to the removed block; the second AMRAP that
      // shifts into its index has never started and must show a ready clock (#21).
      val template = RunVmFixtures.plan.blocks
      val second = template[AMRAP].copy(note = "second")
      val plan = RunVmFixtures.plan.copy(blocks = template.take(AMRAP + 1) + second)
      val workouts =
        EditableRunWorkouts(
          FakeRunWorkouts(
            RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH)).copy(plan = plan),
          ),
        )
      val timer =
        FakeTimer(
          RunVmFixtures.status(AMRAP, TimerPhase.Finished, finishReason = FinishReason.Completed),
        )
      val saved =
        SavedStateHandle(
          mapOf(
            "run_metcon_offered" to AMRAP,
            "run_rounds_block" to AMRAP,
            "run_rounds" to 5,
          ),
        )
      val vm = viewModel(workouts, timer, saved = saved)
      advanceUntilIdle()
      assertEquals(RunPhase.Finished, content(vm).run.timer?.phase)

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, OpenItem(AMRAP, 0), DeleteItem(AMRAP, 0))

      val blocks = checkNotNull(workouts.get(RunVmFixtures.ID)).plan.blocks
      assertEquals(listOf(template[WARMUP], template[STRENGTH], second), blocks)
      assertNull(timer.status.value, "the finished status of the removed block is still loaded")
      val run = content(vm).run
      assertEquals(AMRAP, run.blockIndex)
      val clock = assertNotNull(run.timer)
      assertEquals(RunPhase.Ready, clock.phase)
      assertEquals(300.seconds, clock.remaining)
      assertEquals(0, run.roundsCounted)
      assertTrue(vm.sheet.value !is RunSheet.Metcon)
      assertTrue(timer.calls.none { it.startsWith("startBlock") })
    }

  @Test
  fun `deleting a block after the current one keeps its timer running`() =
    runTest(dispatcher) {
      val timer = FakeTimer(RunVmFixtures.status(AMRAP, TimerPhase.Work, 60.seconds, 240.seconds))
      val workouts =
        EditableRunWorkouts(
          FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH))),
        )
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      assertEquals(AMRAP, content(vm).run.blockIndex)

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, OpenItem(FOR_TIME, 0), DeleteItem(FOR_TIME, 0))

      assertEquals(3, checkNotNull(workouts.get(RunVmFixtures.ID)).plan.blocks.size)
      assertEquals(AMRAP, content(vm).run.blockIndex)
      assertEquals(AMRAP, timer.status.value?.blockIndex)
      assertTrue("stop" !in timer.calls)
      assertTrue(timer.calls.none { it.startsWith("startBlock") })
    }

  @Test
  fun `deleting a running block never reanchors to a completed block of equal content`() =
    runTest(dispatcher) {
      // Two identical AMRAP blocks are legal. The earlier one is done; removing the running one
      // must not re-anchor by identity to that completed block and offer a ready clock with Start.
      val amrap = RunVmFixtures.plan.blocks[AMRAP]
      val plan = RunVmFixtures.plan.copy(blocks = listOf(amrap, amrap))
      val workouts =
        EditableRunWorkouts(
          FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0)).copy(plan = plan)),
        )
      val timer = FakeTimer(RunVmFixtures.status(1, TimerPhase.Work, 60.seconds, 240.seconds))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      assertEquals(1, content(vm).run.blockIndex)

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, OpenItem(1, 0), DeleteItem(1, 0))

      assertNull(timer.status.value)
      assertNull(vm.currentBlockIndex.value)
      val run = content(vm).run
      assertNull(run.timer)
      assertFalse(run.timerAvailable)
      assertFalse(run.canCountRounds)
      assertNull(run.remainingMinutes)
      assertTrue(run.isLastBlock)
      assertTrue(run.isFinished)
      assertTrue(timer.calls.none { it.startsWith("startBlock") })
    }

  @Test
  fun `deleting the last uncompleted block leaves only the finish action`() =
    runTest(dispatcher) {
      val base = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1, 2)))
      val workouts = EditableRunWorkouts(base)
      val timer =
        FakeTimer(RunVmFixtures.status(FOR_TIME, TimerPhase.Work, 30.seconds, 570.seconds))
      val vm = viewModel(workouts, timer)
      advanceUntilIdle()
      assertEquals(FOR_TIME, content(vm).run.blockIndex)

      vm.onAdjustEvent(Open)
      advanceUntilIdle()
      send(vm, OpenItem(FOR_TIME, 0), DeleteItem(FOR_TIME, 0))

      assertNull(timer.status.value)
      assertNull(vm.currentBlockIndex.value)
      val run = content(vm).run
      assertFalse(run.timerAvailable)
      assertNull(run.timer)
      assertFalse(run.canCountRounds)
      assertFalse(run.canFinishEarly)
      assertNull(run.remainingMinutes)
      assertTrue(run.isLastBlock)
      assertTrue(run.isFinished)

      val events = mutableListOf<RunEvent>()
      val collector = launch { vm.events.collect { events += it } }
      vm.nextBlock()
      advanceUntilIdle()
      collector.cancel()
      assertEquals(listOf<RunEvent>(RunEvent.OpenSummary(RunVmFixtures.ID)), events)
      assertEquals(emptyList<Int>(), base.completedWrites)
    }

  private fun viewModel(
    workouts: WorkoutRepository,
    timer: FakeTimer = FakeTimer(),
    saved: SavedStateHandle = SavedStateHandle(),
    reworker: WorkoutReworker = RecordingReworker(),
    clock: Clock = FixedClock(),
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      if (workouts is FakeRunWorkouts) EditableRunWorkouts(workouts) else workouts,
      PreviewVmFixtures.catalog,
      timer,
      saved,
      text = { ERROR_TEXT },
      reworker = reworker,
      clock = clock,
      appScope = noOpAppScope,
    )

  private fun TestScope.send(vm: WorkoutRunViewModel, vararg events: RunAdjustEvent) {
    events.forEach { event ->
      vm.onAdjustEvent(event)
      advanceUntilIdle()
    }
  }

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
