package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.features.workout.model.PlanEditor
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.DeleteItem
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.FeedbackChange
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Open
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.OpenItem
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.Rework
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent.SaveItem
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val TECHNIQUE = TechniqueContent("Synthetic squat", emptyList(), emptyList())

/** Adjust sheet controller: the same sheet checks as the ViewModel tests, without the ViewModel. */
@OptIn(ExperimentalCoroutinesApi::class)
class RunAdjustControllerTest {
  private val dispatcher = StandardTestDispatcher()
  private val scope = CoroutineScope(dispatcher + SupervisorJob())

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    scope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `opening exposes unfinished blocks and dismiss closes the sheet`() =
    runTest(dispatcher) {
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      val (controller, sheets) = fixture(workouts)
      advanceUntilIdle()
      assertNull(controller.state.value)

      controller.onEvent(Open)
      advanceUntilIdle()
      assertEquals(
        listOf(STRENGTH, AMRAP, FOR_TIME),
        assertNotNull(controller.state.value).blocks.map { it.index },
      )

      controller.onEvent(RunAdjustEvent.Dismiss)
      advanceUntilIdle()
      assertNull(controller.state.value)
      assertNull(sheets.value)
    }

  @Test
  fun `saving an item edit writes one manual edit and closes the sheet`() =
    runTest(dispatcher) {
      val original = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
      val edited = original.plan.blocks[STRENGTH].items[0].copy(sets = 4)
      val workouts = EditableRunWorkouts(FakeRunWorkouts(original))
      val (controller, sheets) = fixture(workouts)
      advanceUntilIdle()
      controller.onEvent(Open)
      advanceUntilIdle()
      controller.onEvent(OpenItem(STRENGTH, 0))
      advanceUntilIdle()
      assertIs<RunSheet.ItemEdit>(sheets.value)

      controller.onEvent(SaveItem(STRENGTH, 0, edited))
      advanceUntilIdle()
      assertEquals(
        Edit(
          FIXED_NOW,
          EditSource.Manual,
          null,
          original.plan,
          original.plan.withItem(STRENGTH, 0, edited),
        ),
        workouts.edits.single(),
      )
      assertNull(sheets.value)
    }

  @Test
  fun `deleting an item writes one manual edit and closes the sheet`() =
    runTest(dispatcher) {
      val original = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
      val workouts = EditableRunWorkouts(FakeRunWorkouts(original))
      val (controller, sheets) = fixture(workouts)
      advanceUntilIdle()
      controller.onEvent(Open)
      advanceUntilIdle()
      controller.onEvent(OpenItem(STRENGTH, 0))
      advanceUntilIdle()
      assertIs<RunSheet.ItemEdit>(sheets.value)

      controller.onEvent(DeleteItem(STRENGTH, 0))
      advanceUntilIdle()
      assertEquals(
        Edit(
          FIXED_NOW,
          EditSource.Manual,
          null,
          original.plan,
          original.plan.removeItem(STRENGTH, 0),
        ),
        workouts.edits.single(),
      )
      assertNull(sheets.value)
    }

  @Test
  fun `feedback rework rewrites the plan and closes the sheet`() =
    runTest(dispatcher) {
      val before = RunVmFixtures.plan
      val after = before.copy(title = "Reworked plan")
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      val calls = mutableListOf<Pair<String, String>>()
      val reworker = WorkoutReworker { id, feedback ->
        calls += id to feedback
        val current = checkNotNull(workouts.get(id)).plan
        workouts.applyEdit(id, Edit(FIXED_NOW, EditSource.AiFeedback, feedback, current, after))
        ReworkOutcome.Reworked
      }
      val (controller, sheets) = fixture(workouts, reworker)
      advanceUntilIdle()
      controller.onEvent(Open)
      advanceUntilIdle()

      controller.onEvent(FeedbackChange("less pressing"))
      controller.onEvent(Rework)
      advanceUntilIdle()
      assertEquals(listOf(RunVmFixtures.ID to "less pressing"), calls)
      assertNull(controller.state.value)
      assertNull(sheets.value)
      assertEquals(after, checkNotNull(workouts.get(RunVmFixtures.ID)).plan)
      assertEquals(
        Edit(FIXED_NOW, EditSource.AiFeedback, "less pressing", before, after),
        workouts.edits.single(),
      )
    }

  @Test
  fun `cancelled rework clears the busy indicator`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val reworker = WorkoutReworker { _, _ ->
        gate.await()
        ReworkOutcome.Reworked
      }
      val workouts =
        EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      val (controller, _) = fixture(workouts, reworker)
      advanceUntilIdle()
      controller.onEvent(Open)
      advanceUntilIdle()

      controller.onEvent(FeedbackChange("less pressing"))
      controller.onEvent(Rework)
      runCurrent()
      assertTrue(assertNotNull(controller.state.value).reworking)

      gate.cancel(CancellationException("synthetic client closed"))
      advanceUntilIdle()
      assertFalse(assertNotNull(controller.state.value).reworking)
    }

  @Test
  fun `a waiting delete is dropped when the same exercise was opened again`() =
    runTest(dispatcher) {
      val workouts = strengthWorkouts()
      val writes = Mutex(locked = true)
      val (controller, sheets) = fixture(workouts, writes = writes)
      controller.openFirstExercise()
      advanceUntilIdle()

      controller.onEvent(DeleteItem(STRENGTH, 0))
      runCurrent()
      controller.onEvent(RunAdjustEvent.DismissSheet)
      controller.onEvent(OpenItem(STRENGTH, 0))
      runCurrent()
      writes.unlock()
      advanceUntilIdle()

      assertEquals(0, workouts.edits.size)
      assertIs<RunSheet.ItemEdit>(sheets.value)
    }

  @Test
  fun `a started save leaves the same exercise opened again`() =
    runTest(dispatcher) {
      val workouts = strengthWorkouts()
      val gate = CompletableDeferred<Unit>()
      workouts.afterApply = { gate.await() }
      val (controller, sheets) = fixture(workouts)
      controller.openFirstExercise()
      advanceUntilIdle()

      controller.onEvent(SaveItem(STRENGTH, 0, newItem("squat")))
      runCurrent()
      assertEquals(1, workouts.edits.size)
      controller.onEvent(RunAdjustEvent.DismissSheet)
      controller.onEvent(OpenItem(STRENGTH, 0))
      runCurrent()
      gate.complete(Unit)
      advanceUntilIdle()

      assertIs<RunSheet.ItemEdit>(sheets.value)
    }

  @Test
  fun `a technique opened during a write stays and does not return to the written sheet`() =
    runTest(dispatcher) {
      val workouts = strengthWorkouts()
      val gate = CompletableDeferred<Unit>()
      workouts.afterApply = { gate.await() }
      val (controller, sheets) = fixture(workouts)
      controller.openFirstExercise()
      advanceUntilIdle()

      controller.onEvent(DeleteItem(STRENGTH, 0))
      runCurrent()
      val written = assertIs<RunSheet.ItemEdit>(sheets.value)
      sheets.value = RunSheet.Technique(STRENGTH, 0, TECHNIQUE, returnTo = written)
      gate.complete(Unit)
      advanceUntilIdle()

      assertNull(assertIs<RunSheet.Technique>(sheets.value).returnTo)
      controller.onEvent(RunAdjustEvent.DismissSheet)
      assertNull(sheets.value)
    }

  @Test
  fun `a picker technique opened during a write gives up the place in the plan`() =
    runTest(dispatcher) {
      val workouts = strengthWorkouts()
      val gate = CompletableDeferred<Unit>()
      workouts.afterApply = { gate.await() }
      val (controller, sheets) = fixture(workouts)
      controller.openFirstExercise()
      advanceUntilIdle()

      controller.onEvent(DeleteItem(STRENGTH, 0))
      controller.onEvent(RunAdjustEvent.OpenPickerFromItem)
      runCurrent()
      val picker = assertIs<RunSheet.ExercisePicker>(sheets.value)
      sheets.value = RunSheet.Technique(STRENGTH, 0, TECHNIQUE, returnTo = picker)
      gate.complete(Unit)
      advanceUntilIdle()

      val technique = assertIs<RunSheet.Technique>(sheets.value)
      assertNull(technique.returnTo)
      assertEquals(-1, technique.item)
    }

  @Test
  fun `a plan technique opened during a delete never moves to the next exercise`() =
    runTest(dispatcher) {
      assertEquals(-1, techniqueItemAfterDelete(deleted = 0, opened = 0))
    }

  @Test
  fun `a plan technique of a deleted last exercise gives up its place`() =
    runTest(dispatcher) {
      assertEquals(-1, techniqueItemAfterDelete(deleted = 2, opened = 2))
    }

  @Test
  fun `a plan technique follows its exercise when an earlier one is deleted`() =
    runTest(dispatcher) {
      assertEquals(1, techniqueItemAfterDelete(deleted = 0, opened = 2))
    }

  @Test
  fun `a plan technique keeps its place when its dose is saved`() =
    runTest(dispatcher) {
      val fake = FakeRunWorkouts(threeExercises())
      val (controller, sheets) = fixture(EditableRunWorkouts(fake))
      controller.onEvent(RunAdjustEvent.OpenTechniqueItem(STRENGTH, 1))
      advanceUntilIdle()

      fake.flow.update {
        it?.copy(plan = it.plan.withItem(STRENGTH, 1, newItem("lunge").copy(reps = 4)))
      }
      advanceUntilIdle()

      assertEquals(1, assertIs<RunSheet.Technique>(sheets.value).item)
    }

  @Test
  fun `the technique of a deleted draft keeps its text and gives up the place in the plan`() =
    runTest(dispatcher) {
      val workouts = EditableRunWorkouts(FakeRunWorkouts(threeExercises()))
      val gate = CompletableDeferred<Unit>()
      workouts.afterApply = { gate.await() }
      val (controller, sheets) = fixture(workouts)
      controller.openFirstExercise()
      advanceUntilIdle()

      controller.onEvent(DeleteItem(STRENGTH, 0))
      controller.onEvent(RunAdjustEvent.OpenTechniqueFromItem)
      runCurrent()
      val opened = assertIs<RunSheet.Technique>(sheets.value)
      gate.complete(Unit)
      advanceUntilIdle()

      val technique = assertIs<RunSheet.Technique>(sheets.value)
      assertEquals(opened.content, technique.content)
      assertEquals(opened.draft, technique.draft)
      assertNull(technique.returnTo)
      assertEquals(-1, technique.item)
    }

  /** Taps Delete, closes the sheet and opens the technique of a plan row before the write ends. */
  private fun TestScope.techniqueItemAfterDelete(deleted: Int, opened: Int): Int {
    val workouts = EditableRunWorkouts(FakeRunWorkouts(threeExercises()))
    val gate = CompletableDeferred<Unit>()
    workouts.beforeApply = { gate.await() }
    val (controller, sheets) = fixture(workouts)
    controller.onEvent(Open)
    controller.onEvent(OpenItem(STRENGTH, deleted))
    advanceUntilIdle()

    controller.onEvent(DeleteItem(STRENGTH, deleted))
    runCurrent()
    controller.onEvent(RunAdjustEvent.DismissSheet)
    controller.onEvent(RunAdjustEvent.OpenTechniqueItem(STRENGTH, opened))
    runCurrent()
    val before = assertIs<RunSheet.Technique>(sheets.value)
    assertEquals(opened, before.item)
    gate.complete(Unit)
    advanceUntilIdle()

    assertEquals(1, workouts.edits.size)
    val after = assertIs<RunSheet.Technique>(sheets.value)
    assertEquals(before.content, after.content)
    return after.item
  }

  private fun threeExercises(): WorkoutRecord {
    val record = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
    val items = listOf("squat", "lunge", "cat_cow").map(::newItem)
    val blocks = record.plan.blocks.toMutableList()
    blocks[STRENGTH] = blocks[STRENGTH].copy(items = items)
    return record.copy(plan = record.plan.copy(blocks = blocks))
  }

  @Test
  fun `a save of a changed exercise closes the sheet with a message and writes nothing`() =
    runTest(dispatcher) {
      val fake = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP)))
      val workouts = EditableRunWorkouts(fake)
      val (controller, sheets) = fixture(workouts)
      controller.openFirstExercise()
      advanceUntilIdle()
      val changed = assertNotNull(fake.flow.value).plan.withItem(STRENGTH, 0, newItem("lunge"))
      fake.flow.update { it?.copy(plan = changed) }

      controller.onEvent(SaveItem(STRENGTH, 0, newItem("squat")))
      advanceUntilIdle()

      assertEquals(0, workouts.edits.size)
      assertEquals(changed, fake.flow.value?.plan)
      assertNull(sheets.value)
      assertEquals(PreviewMessage.EditRejected, controller.messageEvents.first())
    }

  private fun strengthWorkouts() =
    EditableRunWorkouts(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))

  private fun RunAdjustController.openFirstExercise() {
    onEvent(Open)
    onEvent(OpenItem(STRENGTH, 0))
  }

  private fun fixture(
    workouts: EditableRunWorkouts,
    reworker: WorkoutReworker = RecordingReworker(),
    writes: Mutex = Mutex(),
  ): Pair<RunAdjustController, MutableStateFlow<RunSheet?>> {
    val sheets = MutableStateFlow<RunSheet?>(null)
    val controller =
      RunAdjustController(
        scope = scope,
        editor = PlanEditor(workouts, FixedClock()),
        reworker = reworker,
        workoutId = RunVmFixtures.ID,
        record = { workouts.get(RunVmFixtures.ID) },
        records = workouts.observe(RunVmFixtures.ID).catch { emit(null) },
        catalog = PreviewVmFixtures.catalog,
        sheets = sheets,
        dictation = RunDictationController(scope, noOpAppScope, null, null),
        writes = writes,
        currentBlock = { STRENGTH },
        onTimerChanged = { _, _ -> },
      )
    return controller to sheets
  }
}
