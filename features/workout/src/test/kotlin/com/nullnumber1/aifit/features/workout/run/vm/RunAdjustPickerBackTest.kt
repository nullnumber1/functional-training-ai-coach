package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.addItem
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.model.PlanEditor
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Back in the exercise picker of the run returns to the editor it was opened from (#698). */
@OptIn(ExperimentalCoroutinesApi::class)
class RunAdjustPickerBackTest {
  private val dispatcher = StandardTestDispatcher()
  private val scope = CoroutineScope(dispatcher + SupervisorJob())
  private val stored =
    FakeRunWorkouts(
      RunVmFixtures.record(completedBlocks = setOf(WARMUP)).let {
        it.copy(plan = it.plan.addItem(STRENGTH, newItem("row")))
      },
    )
  private val workouts = EditableRunWorkouts(stored)
  private val sheets = MutableStateFlow<RunSheet?>(null)

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest
  fun tearDown() {
    scope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `Back returns to the editor with its values and a second Back to Adjust`() =
    runTest(dispatcher) {
      val controller = controller()
      val editor = controller.editedRow()
      controller.send(RunAdjustEvent.OpenPickerFromItem, RunAdjustEvent.Query("cow"))
      assertIs<RunSheet.ExercisePicker>(sheets.value)

      controller.onEvent(RunAdjustEvent.DismissSheet)
      assertEquals(editor, sheets.value)

      controller.send(RunAdjustEvent.OpenPickerFromItem)
      assertEquals("", assertIs<RunSheet.ExercisePicker>(sheets.value).query)

      // Two quick presses: the picker, then the editor.
      controller.onEvent(RunAdjustEvent.DismissSheet)
      controller.send(RunAdjustEvent.DismissSheet)
      assertNull(sheets.value)
      assertNotNull(controller.state.value)
      assertEquals(emptyList(), workouts.edits)
    }

  @Test
  fun `a chosen exercise returns to the editor and Add exercise returns to Adjust`() =
    runTest(dispatcher) {
      val controller = controller()
      controller.editedRow()
      controller.send(RunAdjustEvent.OpenPickerFromItem, RunAdjustEvent.PickExercise(CAT_COW))
      val replaced = assertIs<RunSheet.ItemEdit>(sheets.value).draft
      assertEquals("cat_cow", replaced.exerciseId)
      assertEquals(4, replaced.sets)
      controller.send(RunAdjustEvent.DismissSheet)

      controller.send(RunAdjustEvent.OpenPicker(STRENGTH))
      assertIs<RunSheet.ExercisePicker>(sheets.value)
      controller.send(RunAdjustEvent.DismissSheet)
      assertNull(sheets.value)
      assertNotNull(controller.state.value)
    }

  @Test
  fun `a technique of a picker row returns to the search and then to the editor`() =
    runTest(dispatcher) {
      val controller = controller()
      val editor = controller.editedRow()
      controller.send(
        RunAdjustEvent.OpenPickerFromItem,
        RunAdjustEvent.Query("cow"),
        RunAdjustEvent.OpenTechniqueFromOption(CAT_COW),
      )
      assertIs<RunSheet.Technique>(sheets.value)

      controller.send(RunAdjustEvent.DismissSheet)
      assertEquals("cow", assertIs<RunSheet.ExercisePicker>(sheets.value).query)
      controller.send(RunAdjustEvent.DismissSheet)
      assertEquals(editor, sheets.value)
    }

  @Test
  fun `Back opens no editor for an exercise that left the plan`() =
    runTest(dispatcher) {
      val controller = controller()
      controller.editedRow()
      controller.send(RunAdjustEvent.OpenPickerFromItem)

      change { it.removeItem(STRENGTH, ROW) }
      controller.send(RunAdjustEvent.DismissSheet)

      assertNull(sheets.value)
      assertNotNull(controller.state.value)
    }

  @Test
  fun `an exercise that moved is still edited and saved at its new place`() =
    runTest(dispatcher) {
      val controller = controller()
      val editor = controller.editedRow()
      controller.send(RunAdjustEvent.OpenPickerFromItem)

      change { it.removeItem(STRENGTH, 0) }
      controller.send(RunAdjustEvent.DismissSheet)
      assertEquals(editor, sheets.value)
      val value = editor.draft.toItem()
      controller.send(RunAdjustEvent.SaveItem(STRENGTH, ROW, value))

      assertEquals(listOf(value), workouts.edits.single().after.blocks[STRENGTH].items)
      assertNull(sheets.value)
    }

  /** Opens the second exercise of the strength block and adds one set. */
  private fun RunAdjustController.editedRow(): RunSheet.ItemEdit {
    send(
      RunAdjustEvent.Open,
      RunAdjustEvent.OpenItem(STRENGTH, ROW),
      RunAdjustEvent.ItemEdit(ItemEditEvent.SetsDelta(1)),
    )
    val editor = assertIs<RunSheet.ItemEdit>(sheets.value)
    assertEquals(4, editor.draft.sets)
    return editor
  }

  private fun RunAdjustController.send(vararg events: RunAdjustEvent) {
    events.forEach {
      onEvent(it)
      dispatcher.scheduler.advanceUntilIdle()
    }
  }

  private fun change(change: (WorkoutPlan) -> WorkoutPlan) {
    stored.flow.update { it?.copy(plan = change(it.plan)) }
    dispatcher.scheduler.advanceUntilIdle()
  }

  private fun controller() =
    RunAdjustController(
      scope = scope,
      editor = PlanEditor(workouts, FixedClock()),
      reworker = RecordingReworker(),
      workoutId = RunVmFixtures.ID,
      record = { workouts.get(RunVmFixtures.ID) },
      records = workouts.observe(RunVmFixtures.ID),
      catalog = PreviewVmFixtures.catalog,
      sheets = sheets,
      dictation = RunDictationController(scope, noOpAppScope, null, null),
      writes = Mutex(),
      currentBlock = { STRENGTH },
      onTimerChanged = { _, _ -> },
    )

  private companion object {
    const val ROW = 1
    val CAT_COW = ExerciseOption("cat_cow", "Cat cow", MovementPattern.Mobility)
  }
}
