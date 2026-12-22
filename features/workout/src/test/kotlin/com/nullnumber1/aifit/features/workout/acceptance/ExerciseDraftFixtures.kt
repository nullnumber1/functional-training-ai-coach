package com.nullnumber1.aifit.features.workout.acceptance

import android.os.Parcel
import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.TimerEditState
import com.nullnumber1.aifit.features.workout.preview.vm.FakeDictation
import com.nullnumber1.aifit.features.workout.preview.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheetEvent
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewViewModel
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.FixedClock
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent
import com.nullnumber1.aifit.features.workout.run.vm.RunSheet
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.features.workout.run.vm.noOpAppScope
import java.time.ZoneId
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.flow.update

internal const val DRAFT_LIFTS = 0
internal const val DRAFT_TABATA = 1

/** Positions in [DRAFT_LIFTS]; the last one is not in the catalog, so its editor has all fields. */
internal const val DRAFT_SQUAT = 0
internal const val DRAFT_PULL_UP = 1
internal const val DRAFT_FULL = 2

internal val draftPlan =
  WorkoutPlan(
    title = "Synthetic draft session",
    rationale = "Synthetic rationale.",
    estimatedMinutes = 40,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Strength,
          format = BlockFormat.Sets,
          timer = TimerSpec(null, null, null, null, null, null),
          items =
            listOf(
              draftItem(PickerExercise.BackSquat.id, kg = 60.0),
              draftItem(PickerExercise.PullUp.id, kg = null),
              draftItem(UNKNOWN_EXERCISE_ID, kg = 40.0)
                .copy(timeSec = 60, distanceM = 100, calories = 20),
            ),
          note = null,
        ),
        Block(
          kind = BlockKind.Metcon,
          format = BlockFormat.Tabata,
          timer = TimerSpec(null, null, null, 20, 10, 8),
          items = listOf(draftItem(PickerExercise.ZercherLunge.id, kg = null)),
          note = null,
        ),
      ),
  )

private fun draftItem(id: String, kg: Double?) =
  Item(
    exerciseId = id,
    newExercise = null,
    sets = 3,
    reps = 8,
    timeSec = null,
    distanceM = null,
    calories = null,
    load = kg?.let { Load(kg = it, rpe = null, percent1rm = null) },
    restSec = 90,
    note = null,
  )

/** The stored workout with the write rules of the real store. */
internal class DraftStore(record: WorkoutRecord) {
  private val base = FakeRunWorkouts(record.copy(plan = draftPlan))
  val workouts = HeldRunWorkouts(base)

  val plan: WorkoutPlan
    get() = assertNotNull(workouts.record, "setup: no workout is stored").plan

  fun item(block: Int, item: Int): Item = plan.blocks[block].items[item]

  /** The plan is replaced by something outside the open sheet. */
  fun replacePlan(plan: WorkoutPlan) {
    base.flow.update { it?.copy(plan = plan) }
  }
}

/** What the user sees over the screen, the same for the preview and for the run. */
internal sealed interface DraftSheet {
  data class Editor(val block: Int, val item: Int, val draft: ItemEditState) : DraftSheet

  data class Picker(
    val query: String,
    val options: List<ExerciseOption>,
    val fromEditor: Boolean,
  ) : DraftSheet

  data class Timer(val block: Int, val draft: TimerEditState) : DraftSheet

  data class Technique(val name: String) : DraftSheet
}

/** The sheets of one screen, driven by the events that the user's actions send. */
internal abstract class DraftFlow(val store: DraftStore, protected val settle: () -> Unit) {
  abstract val sheet: DraftSheet?

  /** No sheet covers the screen that offered the exercises: the plan or the Adjust sheet. */
  abstract val planIsShown: Boolean

  abstract fun openItem(item: Int, block: Int = DRAFT_LIFTS)

  abstract fun openAdd(block: Int)

  abstract fun change(event: ItemEditEvent)

  abstract fun openPicker()

  abstract fun search(text: String)

  abstract fun pick(option: ExerciseOption)

  abstract fun openTechnique(option: ExerciseOption)

  /** The event of a dismissed sheet: Back, a swipe and a tap outside send the same one. */
  abstract fun dismiss()

  abstract fun save(editor: DraftSheet.Editor)

  fun editor(): DraftSheet.Editor = assertIs<DraftSheet.Editor>(sheet, "the open sheet")

  fun picker(): DraftSheet.Picker = assertIs<DraftSheet.Picker>(sheet, "the open sheet")

  fun option(exercise: PickerExercise): ExerciseOption =
    picker().options.single { it.id == exercise.id }

  /** Changes sets, weight and rest and returns the editor with them. */
  fun changeDose(): DraftSheet.Editor {
    val planned = editor()
    change(ItemEditEvent.SetsDelta(1))
    change(ItemEditEvent.KgText("62.5"))
    change(ItemEditEvent.RestDelta(15))
    val changed = editor()
    assertNotEquals(planned.draft.sets, changed.draft.sets, "setup: sets")
    assertNotEquals(planned.draft.kg, changed.draft.kg, "setup: weight")
    assertNotEquals(planned.draft.restSec, changed.draft.restSec, "setup: rest")
    return changed
  }
}

internal class PreviewDraftFlow(
  store: DraftStore = DraftStore(PreviewVmFixtures.record),
  private val savedState: SavedStateHandle = SavedStateHandle(),
  catalog: CatalogRepository = PickerCatalog(TextLanguage.EN),
  settle: () -> Unit,
) : DraftFlow(store, settle) {
  val viewModel =
    WorkoutPreviewViewModel(
      workoutId = PreviewVmFixtures.record.id,
      workouts = store.workouts,
      catalog = catalog,
      reworker = PreviewVmFixtures.reworker,
      confirmer = PreviewVmFixtures.confirmer,
      clock = FixedClock(),
      zone = ZoneId.of("UTC"),
      appScope = noOpAppScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      savedState = savedState,
    )

  override val sheet: DraftSheet?
    get() =
      when (val open = viewModel.sheet.value) {
        null -> null
        is PreviewSheet.ItemEdit -> DraftSheet.Editor(open.block, open.item, open.draft)
        is PreviewSheet.TimerEdit -> DraftSheet.Timer(open.block, open.draft)
        is PreviewSheet.ExercisePicker ->
          DraftSheet.Picker(open.query, open.options, fromEditor = open.item != null)
        is PreviewSheet.Technique -> DraftSheet.Technique(open.content.name)
      }

  override val planIsShown: Boolean
    get() = sheet == null

  override fun openItem(item: Int, block: Int) = send(PreviewSheetEvent.OpenItem(block, item))

  override fun openAdd(block: Int) = send(PreviewSheetEvent.OpenPicker(block))

  override fun change(event: ItemEditEvent) = send(PreviewSheetEvent.ItemEdit(event))

  override fun openPicker() = send(PreviewSheetEvent.OpenPickerFromItem)

  override fun search(text: String) = send(PreviewSheetEvent.Query(text))

  override fun pick(option: ExerciseOption) = send(PreviewSheetEvent.PickExercise(option))

  override fun openTechnique(option: ExerciseOption) =
    send(PreviewSheetEvent.OpenTechniqueFromOption(option))

  override fun dismiss() = send(PreviewSheetEvent.Dismiss)

  override fun save(editor: DraftSheet.Editor) {
    viewModel.saveItem(editor.block, editor.item, editor.draft.toItem())
    settle()
  }

  fun send(event: PreviewSheetEvent) {
    viewModel.onSheetEvent(event)
    settle()
  }

  /** What is left of the screen after the process was killed at this moment. */
  fun saved(): SavedStateHandle = savedState.afterProcessDeath()
}

internal class RunDraftFlow(
  store: DraftStore = DraftStore(RunVmFixtures.record()),
  private val savedState: SavedStateHandle = SavedStateHandle(),
  settle: () -> Unit,
) : DraftFlow(store, settle) {
  val viewModel =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      store.workouts,
      PickerCatalog(TextLanguage.EN),
      FakeTimer(),
      savedState,
      text = { "Synthetic text" },
      clock = FixedClock(),
      appScope = noOpAppScope,
    )

  override val sheet: DraftSheet?
    get() =
      when (val open = viewModel.sheet.value) {
        null -> null
        is RunSheet.ItemEdit -> DraftSheet.Editor(open.block, open.item, open.draft)
        is RunSheet.TimerEdit -> DraftSheet.Timer(open.block, open.draft)
        is RunSheet.ExercisePicker ->
          DraftSheet.Picker(open.query, open.options, fromEditor = open.item != null)
        is RunSheet.Technique -> DraftSheet.Technique(open.content.name)
      }

  override val planIsShown: Boolean
    get() = sheet == null && viewModel.adjust.value != null

  override fun openItem(item: Int, block: Int) {
    send(RunAdjustEvent.Open)
    send(RunAdjustEvent.OpenItem(block, item))
  }

  override fun openAdd(block: Int) {
    send(RunAdjustEvent.Open)
    send(RunAdjustEvent.OpenPicker(block))
  }

  override fun change(event: ItemEditEvent) = send(RunAdjustEvent.ItemEdit(event))

  override fun openPicker() = send(RunAdjustEvent.OpenPickerFromItem)

  override fun search(text: String) = send(RunAdjustEvent.Query(text))

  override fun pick(option: ExerciseOption) = send(RunAdjustEvent.PickExercise(option))

  override fun openTechnique(option: ExerciseOption) =
    send(RunAdjustEvent.OpenTechniqueFromOption(option))

  override fun dismiss() = send(RunAdjustEvent.DismissSheet)

  override fun save(editor: DraftSheet.Editor) =
    send(RunAdjustEvent.SaveItem(editor.block, editor.item, editor.draft.toItem()))

  private fun send(event: RunAdjustEvent) {
    viewModel.onAdjustEvent(event)
    settle()
  }

  fun saved(): SavedStateHandle = savedState.afterProcessDeath()
}

/** Only bytes survive the process, so every saved value goes through a parcel. */
private fun SavedStateHandle.afterProcessDeath(): SavedStateHandle {
  val values = keys().associateWith { get<Any>(it) }
  val written = Parcel.obtain()
  val read = Parcel.obtain()
  try {
    written.writeValue(values)
    val bytes = written.marshall()
    read.unmarshall(bytes, 0, bytes.size)
    read.setDataPosition(0)
    val restored = read.readValue(DraftStore::class.java.classLoader) as Map<*, *>
    return SavedStateHandle(restored.entries.associate { it.key as String to it.value })
  } finally {
    written.recycle()
    read.recycle()
  }
}
