package com.nullnumber1.aifit.features.workout.acceptance

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.FIXED_NOW
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.FixedClock
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustEvent
import com.nullnumber1.aifit.features.workout.run.vm.RunSheet
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.STRENGTH
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.WARMUP
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.features.workout.run.vm.newItem
import com.nullnumber1.aifit.features.workout.run.vm.noOpAppScope
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val replacement = ExerciseOption("lunge", "Lunge", MovementPattern.Squat)
private val editedTimer = TimerSpec(90, null, null, null, null, null)

/**
 * Acceptance tests of #685: a sheet of the run's Adjust flow never changes an exercise, a block or
 * a timer it was not opened for, whatever happened to the plan since.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class StaleAdjustSheetAcceptanceTest {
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
  fun `replacing right after Delete keeps the next exercise`() = screen {
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))

    viewModel.onAdjustEvent(RunAdjustEvent.DeleteItem(STRENGTH, 0))
    viewModel.onAdjustEvent(RunAdjustEvent.OpenPickerFromItem)
    settle()
    replaceAndSaveIfOffered()

    assertEquals(listOf("row", "plank"), exercises())
    assertNull(viewModel.sheet.value)
  }

  @Test
  fun `a picker that loads longer than Delete does not open`() = screen {
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))

    writeWhilePickerLoads(RunAdjustEvent.DeleteItem(STRENGTH, 0))
    replaceAndSaveIfOffered()

    assertEquals(listOf("row", "plank"), exercises())
    assertNull(viewModel.sheet.value)
  }

  @Test
  fun `a picker that loads longer than Save does not open`() = screen {
    val edited = newItem("squat").copy(sets = 5)
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))

    writeWhilePickerLoads(RunAdjustEvent.SaveItem(STRENGTH, 0, edited))

    assertNull(viewModel.sheet.value)
    assertEquals(edited, plan().blocks[STRENGTH].items[0])
    assertEquals(1, workouts.edits.size)
  }

  @Test
  fun `Back before the picker is shown keeps it closed`() = screen {
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))
    catalog.hold()
    tap(RunAdjustEvent.OpenPickerFromItem)
    tap(RunAdjustEvent.DismissSheet)

    catalog.release()
    settle()

    assertNull(viewModel.sheet.value)
  }

  @Test
  fun `Save of an exercise opened during a delete keeps the one after it`() = screen {
    openDuringDelete(RunAdjustEvent.OpenItem(STRENGTH, 1))

    writeFromOpenSheet()

    assertEquals(listOf("row", "plank"), exercises())
  }

  @Test
  fun `Delete of an exercise opened during a delete keeps the one after it`() = screen {
    openDuringDelete(RunAdjustEvent.OpenItem(STRENGTH, 1))

    deleteFromOpenSheet()

    assertContains(exercises(), "plank")
  }

  @Test
  fun `a sheet of a later block never writes to the block after it`() {
    val sheets =
      listOf(
        RunAdjustEvent.OpenItem(AMRAP, 0),
        RunAdjustEvent.OpenTimer(AMRAP),
        RunAdjustEvent.OpenPicker(AMRAP),
      )
    sheets.forEach { sheet ->
      screen(strength = listOf("squat")) {
        val next = plan().blocks.single { it.format == BlockFormat.ForTime }
        openDuringDelete(sheet)
        assertEquals(3, plan().blocks.size, "setup: the emptied block is gone")

        writeFromOpenSheet()

        assertEquals(next, plan().blocks.single { it.format == BlockFormat.ForTime }, "$sheet")
      }
    }
  }

  @Test
  fun `a sheet opened during a rework does not change the new plan`() {
    val writes =
      listOf<AdjustScreen.() -> Unit>({ writeFromOpenSheet() }, { deleteFromOpenSheet() })
    writes.forEach { write ->
      screen {
        val reworked = plan().withItem(STRENGTH, 0, newItem("lunge"))
        startRework {
          val edit = Edit(FIXED_NOW, EditSource.AiFeedback, "lighter", plan(), reworked)
          workouts.applyEdit(RunVmFixtures.ID, edit)
          ReworkOutcome.Reworked
        }
        tap(RunAdjustEvent.OpenItem(STRENGTH, 0))
        finishRework()
        assertEquals(reworked, plan(), "setup: the new plan is stored")

        write()

        assertEquals(reworked, plan())
      }
    }
  }

  @Test
  fun `a failed rework leaves a sheet that can be saved`() = screen {
    startRework { ReworkOutcome.Failed(AiFailureKind.Server, emptyList()) }
    tap(RunAdjustEvent.OpenItem(STRENGTH, 0))
    finishRework()

    writeFromOpenSheet()

    assertEquals(newItem("squat").copy(sets = 5), plan().blocks[STRENGTH].items[0])
    assertEquals(1, workouts.edits.size)
  }

  @Test
  fun `an exercise can be replaced after a failed delete`() = screen {
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))
    workouts.failWrites = true
    send(RunAdjustEvent.DeleteItem(STRENGTH, 0))
    workouts.failWrites = false

    send(RunAdjustEvent.OpenPickerFromItem)
    replaceAndSaveIfOffered()

    assertEquals(listOf("lunge", "row", "plank"), exercises())
  }

  @Test
  fun `two taps on the name replace the exercise once`() = screen {
    open(RunAdjustEvent.OpenItem(STRENGTH, 1))

    viewModel.onAdjustEvent(RunAdjustEvent.OpenPickerFromItem)
    viewModel.onAdjustEvent(RunAdjustEvent.OpenPickerFromItem)
    settle()
    assertIs<RunSheet.ExercisePicker>(viewModel.sheet.value)
    replaceAndSaveIfOffered()

    assertEquals(listOf("squat", "lunge", "plank"), exercises())
    assertEquals(1, workouts.edits.size)
    assertNull(viewModel.sheet.value)
  }

  @Test
  fun `an exercise opened again shows its stored values`() = screen {
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))
    writeFromOpenSheet()

    send(RunAdjustEvent.OpenItem(STRENGTH, 0))

    assertEquals(5, assertIs<RunSheet.ItemEdit>(viewModel.sheet.value).draft.sets)
  }

  private fun screen(
    strength: List<String> = listOf("squat", "row", "plank"),
    test: suspend AdjustScreen.() -> Unit,
  ) = runTest(dispatcher) { AdjustScreen(this, strength).test() }
}

/** The run's Adjust flow, driven by the events that the user's taps send. */
@OptIn(ExperimentalCoroutinesApi::class)
private class AdjustScreen(private val scope: TestScope, strength: List<String>) {
  private var rework: suspend () -> ReworkOutcome = { error("setup: no rework is expected") }
  private val reworkHold = CompletableDeferred<Unit>()

  val catalog = HeldCatalog(PreviewVmFixtures.catalog)
  val workouts = HeldRunWorkouts(FakeRunWorkouts(record(strength)))
  val viewModel =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      workouts,
      catalog,
      FakeTimer(),
      SavedStateHandle(),
      text = { "Synthetic text" },
      reworker =
        WorkoutReworker { _, _ ->
          reworkHold.await()
          rework()
        },
      clock = FixedClock(),
      appScope = noOpAppScope,
    )

  fun plan(): WorkoutPlan = assertNotNull(workouts.record).plan

  fun exercises(): List<String?> = plan().blocks[STRENGTH].items.map { it.exerciseId }

  fun settle() = scope.advanceUntilIdle()

  fun send(event: RunAdjustEvent) {
    viewModel.onAdjustEvent(event)
    settle()
  }

  /** Handles a tap as far as it gets while something is held. */
  fun tap(event: RunAdjustEvent) {
    viewModel.onAdjustEvent(event)
    scope.runCurrent()
  }

  fun open(sheet: RunAdjustEvent) {
    settle()
    send(RunAdjustEvent.Open)
    send(sheet)
    assertNotNull(viewModel.sheet.value, "setup: $sheet opens no sheet")
  }

  /** The user taps [write] and then the exercise name; the catalog answers after the write. */
  fun writeWhilePickerLoads(write: RunAdjustEvent) {
    workouts.holdWrites()
    tap(write)
    catalog.hold()
    tap(RunAdjustEvent.OpenPickerFromItem)
    workouts.releaseWrites()
    settle()
    assertEquals(1, workouts.edits.size, "setup: the write is stored")
    catalog.release()
    settle()
  }

  /** The first strength exercise is being deleted while the user goes on to [sheet]. */
  fun openDuringDelete(sheet: RunAdjustEvent) {
    open(RunAdjustEvent.OpenItem(STRENGTH, 0))
    workouts.holdCommits()
    tap(RunAdjustEvent.DeleteItem(STRENGTH, 0))
    tap(RunAdjustEvent.DismissSheet)
    tap(sheet)
    workouts.releaseCommits()
    settle()
    assertEquals(1, workouts.edits.size, "setup: the delete is stored")
  }

  fun startRework(result: suspend () -> ReworkOutcome) {
    rework = result
    settle()
    send(RunAdjustEvent.Open)
    send(RunAdjustEvent.FeedbackChange("lighter"))
    tap(RunAdjustEvent.Rework)
  }

  fun finishRework() {
    reworkHold.complete(Unit)
    settle()
  }

  /** Picks another exercise and saves it, as far as the open sheet lets the user. */
  fun replaceAndSaveIfOffered() {
    send(RunAdjustEvent.PickExercise(replacement))
    val open = viewModel.sheet.value as? RunSheet.ItemEdit ?: return
    send(RunAdjustEvent.SaveItem(open.block, open.item, open.draft.toItem()))
  }

  /** Confirms the open sheet with a changed value; a sheet that has closed writes nothing. */
  fun writeFromOpenSheet() {
    when (val open = viewModel.sheet.value) {
      is RunSheet.ItemEdit -> {
        val edited = open.draft.toItem().copy(sets = 5)
        send(RunAdjustEvent.SaveItem(open.block, open.item, edited))
      }
      is RunSheet.TimerEdit -> send(RunAdjustEvent.SaveTimer(open.block, editedTimer))
      is RunSheet.ExercisePicker -> send(RunAdjustEvent.PickExercise(replacement))
      else -> Unit
    }
  }

  fun deleteFromOpenSheet() {
    val open = viewModel.sheet.value as? RunSheet.ItemEdit ?: return
    send(RunAdjustEvent.DeleteItem(open.block, open.item))
  }

  private fun record(strength: List<String>) =
    RunVmFixtures.record(completedBlocks = setOf(WARMUP)).let { record ->
      val blocks =
        record.plan.blocks.mapIndexed { index, block ->
          if (index == STRENGTH) block.copy(items = strength.map(::newItem)) else block
        }
      record.copy(plan = record.plan.copy(blocks = blocks))
    }
}

/** A catalog whose next reads can be held, as on a slow start of the database. */
private class HeldCatalog(private val base: CatalogRepository) : CatalogRepository by base {
  private var hold: CompletableDeferred<Unit>? = null

  fun hold() {
    hold = CompletableDeferred()
  }

  fun release() {
    checkNotNull(hold) { "setup: no read is held" }.complete(Unit)
  }

  override fun observeAll(): Flow<List<Exercise>> = flow {
    hold?.await()
    emitAll(base.observeAll())
  }
}
