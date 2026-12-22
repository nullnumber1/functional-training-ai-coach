package com.nullnumber1.aifit.features.workout.preview.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.addItem
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.core.model.withTimer
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.TimerEditEvent
import com.nullnumber1.aifit.features.workout.edit.TimerField
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.ExercisePicker
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.ItemEdit
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.Technique
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.TimerEdit
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Values entered in the sheets of the preview (#698): Back in the exercise picker returns to the
 * editor with them, and process death keeps them while the plan has the same item or timer.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PreviewSheetDraftTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(StandardTestDispatcher())
  private val workouts = PlanWorkouts(PreviewVmFixtures.record.copy(plan = plan()))
  private var handle = SavedStateHandle()

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
    appScope.cancel()
  }

  @Test
  fun `Back in the picker returns to the editor and a second Back stores nothing`() = screen { vm ->
    val editor = vm.editedItem()
    vm.send(PreviewSheetEvent.OpenPickerFromItem, PreviewSheetEvent.Query("cow"))
    assertIs<ExercisePicker>(vm.sheet.value)

    vm.onSheetEvent(PreviewSheetEvent.Dismiss)
    assertEquals(editor, vm.sheet.value)

    vm.send(PreviewSheetEvent.OpenPickerFromItem)
    val again = assertIs<ExercisePicker>(vm.sheet.value)
    assertEquals("", again.query)
    assertEquals(editor.draft, again.draft)

    // Two quick presses: the picker, then the editor.
    vm.onSheetEvent(PreviewSheetEvent.Dismiss)
    vm.onSheetEvent(PreviewSheetEvent.Dismiss)
    advanceUntilIdle()
    assertNull(vm.sheet.value)
    assertEquals(emptyList(), workouts.edits)
  }

  @Test
  fun `a chosen exercise returns to the editor and Add exercise returns to the plan`() =
    screen { vm ->
      val editor = vm.editedItem()
      vm.send(PreviewSheetEvent.OpenPickerFromItem, PreviewSheetEvent.PickExercise(CAT_COW))
      val replaced = assertIs<ItemEdit>(vm.sheet.value).draft
      assertEquals("cat_cow", replaced.exerciseId)
      assertEquals(editor.draft.sets, replaced.sets)
      vm.send(PreviewSheetEvent.Dismiss)

      vm.send(PreviewSheetEvent.OpenPicker(SQUATS))
      assertIs<ExercisePicker>(vm.sheet.value)
      vm.onSheetEvent(PreviewSheetEvent.Dismiss)
      assertNull(vm.sheet.value)
    }

  @Test
  fun `a technique of a picker row returns to the search and then to the editor`() = screen { vm ->
    val editor = vm.editedItem()
    vm.send(
      PreviewSheetEvent.OpenPickerFromItem,
      PreviewSheetEvent.Query("cow"),
      PreviewSheetEvent.OpenTechniqueFromOption(CAT_COW),
    )
    assertIs<Technique>(vm.sheet.value)

    vm.onSheetEvent(PreviewSheetEvent.Dismiss)
    assertEquals("cow", assertIs<ExercisePicker>(vm.sheet.value).query)
    vm.onSheetEvent(PreviewSheetEvent.Dismiss)
    assertEquals(editor, vm.sheet.value)
  }

  @Test
  fun `Back in the picker opens no editor for an item that left the plan`() = screen { vm ->
    vm.editedItem()
    vm.send(PreviewSheetEvent.OpenPickerFromItem)

    workouts.change { it.removeItem(SQUATS, 0) }
    advanceUntilIdle()
    vm.send(PreviewSheetEvent.Dismiss)

    assertNull(vm.sheet.value)
  }

  @Test
  fun `every value of the item editor survives process death and is saved once`() = screen { vm ->
    vm.editedItem()
    vm.send(PreviewSheetEvent.OpenPickerFromItem, PreviewSheetEvent.PickExercise(CAT_COW))
    val editor = assertIs<ItemEdit>(vm.sheet.value)

    val restored = recreated()
    assertEquals(editor, restored.sheet.value)
    // Killed again before the restore has ended.
    recreated(settle = false)
    val third = recreated()
    assertEquals(editor, third.sheet.value)

    val item = editor.draft.toItem()
    repeat(2) { third.saveItem(SQUATS, 0, item) }
    advanceUntilIdle()
    assertEquals(item, workouts.edits.single().after.blocks[SQUATS].items[0])
    assertNull(third.sheet.value)
  }

  @Test
  fun `a cleared weight is restored as cleared`() = screen { vm ->
    vm.send(
      PreviewSheetEvent.OpenItem(SQUATS, 0),
      PreviewSheetEvent.ItemEdit(ItemEditEvent.KgText("")),
    )

    assertNull(assertIs<ItemEdit>(recreated().sheet.value).draft.kg)
  }

  @Test
  fun `an exercise that is not in the catalog keeps its name`() = screen { vm ->
    val custom = ExerciseOption("custom_lunge", "Synthetic lunge", MovementPattern.Squat)
    vm.editedItem()
    vm.send(PreviewSheetEvent.OpenPickerFromItem, PreviewSheetEvent.PickExercise(custom))

    val draft = assertIs<ItemEdit>(recreated().sheet.value).draft
    assertEquals("Synthetic lunge", draft.exerciseName)
    assertEquals(MovementPattern.Squat, draft.pattern)
  }

  @Test
  fun `the timer editor survives process death`() = screen { vm ->
    vm.send(
      PreviewSheetEvent.OpenTimer(AMRAP),
      PreviewSheetEvent.TimerEdit(TimerEditEvent.Field(TimerField.DurationSec, 15)),
    )
    val editor = assertIs<TimerEdit>(vm.sheet.value)
    assertEquals(315, editor.draft.timer.durationSec)

    val restored = recreated()
    assertEquals(editor, restored.sheet.value)
    restored.saveTimer(AMRAP, editor.draft.timer)
    advanceUntilIdle()
    assertEquals(315, workouts.edits.single().after.blocks[AMRAP].timer.durationSec)
  }

  @Test
  fun `the picker survives process death with its search and the editor under it`() = screen { vm ->
    val editor = vm.editedItem()
    vm.send(PreviewSheetEvent.OpenPickerFromItem, PreviewSheetEvent.Query("cow"))
    val picker = vm.sheet.value

    val restored = recreated()
    assertEquals(picker, restored.sheet.value)
    restored.onSheetEvent(PreviewSheetEvent.Dismiss)
    assertEquals(editor, restored.sheet.value)
  }

  @Test
  fun `the search of Add exercise survives process death`() = screen { vm ->
    vm.send(PreviewSheetEvent.OpenPicker(SQUATS), PreviewSheetEvent.Query("cow"))

    assertEquals(vm.sheet.value, recreated().sheet.value)
  }

  @Test
  fun `a technique over a sheet keeps the values of that sheet after process death`() =
    screen { vm ->
      val editor = vm.editedItem()
      vm.send(PreviewSheetEvent.OpenTechniqueFromItem)
      val technique = assertIs<Technique>(vm.sheet.value)
      val restored = recreated()
      assertEquals(technique, restored.sheet.value)
      restored.onSheetEvent(PreviewSheetEvent.Dismiss)
      assertEquals(editor, restored.sheet.value)

      restored.send(
        PreviewSheetEvent.OpenPickerFromItem,
        PreviewSheetEvent.Query("cow"),
        PreviewSheetEvent.OpenTechniqueFromOption(CAT_COW),
      )
      val picker = assertIs<ExercisePicker>(recreated().sheet.value)
      assertEquals("cow", picker.query)
      assertEquals(editor.draft, picker.draft)
    }

  @Test
  fun `values made for another item or timer are replaced by the plan`() {
    val newItem = squat(sets = 5)
    val newTimer = plan().blocks[AMRAP].timer.copy(durationSec = 600)
    screen { vm ->
      vm.editedItem()
      workouts.change { it.withItem(SQUATS, 0, newItem) }
      val sheet = assertIs<ItemEdit>(recreated().sheet.value)
      assertEquals(newItem, sheet.draft.original)
      assertEquals(newItem, sheet.draft.toItem())
    }
    screen { vm ->
      vm.editedItem()
      vm.send(PreviewSheetEvent.OpenPickerFromItem, PreviewSheetEvent.Query("cow"))
      workouts.change { it.withItem(SQUATS, 0, squat(sets = 4)) }
      val sheet = assertIs<ExercisePicker>(recreated().sheet.value)
      assertEquals(4, sheet.draft?.sets)
      assertEquals("", sheet.query)
    }
    screen { vm ->
      vm.send(
        PreviewSheetEvent.OpenTimer(AMRAP),
        PreviewSheetEvent.TimerEdit(TimerEditEvent.Field(TimerField.DurationSec, 15)),
      )
      workouts.change { it.withTimer(AMRAP, newTimer) }
      assertEquals(newTimer, assertIs<TimerEdit>(recreated().sheet.value).draft.timer)
    }
  }

  @Test
  fun `Save of a sheet whose item has changed since writes nothing`() = screen { vm ->
    val item = vm.editedItem().draft.toItem()
    val restored = recreated()
    workouts.change { it.withItem(SQUATS, 0, squat(sets = 5)) }

    restored.saveItem(SQUATS, 0, item)
    advanceUntilIdle()

    assertEquals(emptyList(), workouts.edits)
    assertNull(restored.sheet.value)
    assertEquals(PreviewMessage.EditRejected, restored.messageEvents.first())
  }

  @Test
  fun `no sheet opens when the item, its block or the workout is gone`() {
    val losses =
      listOf<(WorkoutPlan) -> WorkoutPlan?>(
        // The next exercise moves to the position of the deleted one.
        { it.removeItem(SQUATS, 0) },
        { it.copy(blocks = it.blocks.filterIndexed { index, _ -> index != SQUATS }) },
        { null },
      )
    losses.forEach { lose ->
      screen { vm ->
        vm.editedItem()
        workouts.change(lose)

        assertNull(recreated().sheet.value)
      }
    }
  }

  @Test
  fun `a timer editor does not move to the block after a deleted one`() = screen { vm ->
    vm.send(PreviewSheetEvent.OpenTimer(SQUATS))
    assertIs<TimerEdit>(vm.sheet.value)
    workouts.change { it.copy(blocks = it.blocks.drop(1)) }

    assertNull(recreated().sheet.value)
  }

  @Test
  fun `a dismissed editor leaves nothing for a restore`() = screen { vm ->
    vm.editedItem()
    vm.send(PreviewSheetEvent.Dismiss)

    assertNull(handle.get<String>(KEY_SHEET))
    assertNull(recreated().sheet.value)
  }

  @Test
  fun `a state of an older version or a damaged one opens the planned values or nothing`() {
    val planned = listOf("ITEM:1:0", "ITEM:1:0{", """ITEM:1:0{"item":{"sets":"many"}}""")
    planned.forEach { saved ->
      screen {
        handle = SavedStateHandle(mapOf(KEY_SHEET to saved))
        val sheet = assertIs<ItemEdit>(recreated().sheet.value, saved)
        assertEquals(squat(), sheet.draft.toItem(), saved)
      }
    }
    listOf("", "{", "ITEM", "ITEM:x:0{}", "OTHER:1:0", 7).forEach { saved ->
      screen {
        handle = SavedStateHandle(mapOf(KEY_SHEET to saved))
        assertNull(recreated().sheet.value, "$saved")
      }
    }
  }

  private fun screen(test: suspend TestScope.(WorkoutPreviewViewModel) -> Unit) =
    runTest(dispatcher) {
      workouts.reset()
      handle = SavedStateHandle()
      test(recreated())
    }

  /** A new view model over the bundle-backed values of the last one, as after process death. */
  private fun TestScope.recreated(settle: Boolean = true): WorkoutPreviewViewModel {
    handle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
    val viewModel =
      WorkoutPreviewViewModel(
        workoutId = PreviewVmFixtures.record.id,
        workouts = workouts,
        catalog = PreviewVmFixtures.catalog,
        reworker = PreviewVmFixtures.reworker,
        confirmer = PreviewVmFixtures.confirmer,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        appScope = appScope,
        dictation = FakeDictation(),
        speechModels = FakeSpeechModels(),
        savedState = handle,
      )
    if (settle) advanceUntilIdle()
    return viewModel
  }

  private fun WorkoutPreviewViewModel.send(vararg events: PreviewSheetEvent) {
    events.forEach {
      onSheetEvent(it)
      dispatcher.scheduler.advanceUntilIdle()
    }
  }

  /** Opens the squat and changes every value of its editor. */
  private fun WorkoutPreviewViewModel.editedItem(): ItemEdit {
    send(PreviewSheetEvent.OpenItem(SQUATS, 0))
    val planned = assertIs<ItemEdit>(sheet.value)
    val changes =
      listOf(
        ItemEditEvent.SetsDelta(1),
        ItemEditEvent.RepsDelta(1),
        ItemEditEvent.KgText("62.5"),
        ItemEditEvent.CaloriesDelta(1),
        ItemEditEvent.DistanceDelta(10),
        ItemEditEvent.TimeDelta(15),
        ItemEditEvent.RestDelta(15),
      )
    changes.forEach { send(PreviewSheetEvent.ItemEdit(it)) }
    val edited = assertIs<ItemEdit>(sheet.value)
    val values =
      listOf<(ItemEditState) -> Any?>(
        ItemEditState::sets,
        ItemEditState::reps,
        ItemEditState::kg,
        ItemEditState::calories,
        ItemEditState::distanceM,
        ItemEditState::timeSec,
        ItemEditState::restSec,
      )
    values.forEach { assertNotEquals(it(planned.draft), it(edited.draft), "setup: not changed") }
    return edited
  }

  private companion object {
    const val SQUATS = 1
    const val AMRAP = 2
    val CAT_COW = ExerciseOption("cat_cow", "Cat cow", MovementPattern.Mobility)

    fun squat(sets: Int = 3) =
      Item(
        exerciseId = "back-squat",
        newExercise = null,
        sets = sets,
        reps = 8,
        timeSec = null,
        distanceM = null,
        calories = null,
        load = Load(kg = 60.0, rpe = null, percent1rm = null),
        restSec = 90,
        note = null,
      )

    /** The fixture plan with a weighted squat and one more exercise after it. */
    fun plan(): WorkoutPlan =
      PreviewVmFixtures.record.plan
        .withItem(SQUATS, 0, squat())
        .addItem(SQUATS, squat(sets = 2).copy(exerciseId = "hip-stretch"))
  }

  /** One stored workout whose plan the preview or somebody else changes. */
  private class PlanWorkouts(private val initial: WorkoutRecord) :
    WorkoutRepository by PreviewVmFixtures.workouts {
    private val stored = MutableStateFlow<WorkoutRecord?>(initial)
    val edits = mutableListOf<Edit>()

    fun reset() {
      stored.value = initial
      edits.clear()
    }

    /** A change made outside the preview; null deletes the workout. */
    fun change(change: (WorkoutPlan) -> WorkoutPlan?) {
      stored.update { record ->
        if (record == null) null else change(record.plan)?.let { record.copy(plan = it) }
      }
    }

    override fun observe(id: String): Flow<WorkoutRecord?> = stored

    override suspend fun get(id: String): WorkoutRecord? = stored.value

    override suspend fun applyEdit(id: String, edit: Edit) {
      edits += edit
      stored.update { it?.copy(plan = edit.after) }
    }
  }
}
