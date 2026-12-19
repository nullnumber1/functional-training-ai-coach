package com.nullnumber1.aifit.features.workout.preview.vm

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.withItem
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Technique sheet state of the preview; every collaborator is synthetic (F12). */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutPreviewTechniqueViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(StandardTestDispatcher())

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
    appScope.cancel()
  }

  @Test
  fun `row tap opens that item and edit returns to the item sheet`() =
    runTest(dispatcher) {
      val vm = viewModel(PreviewVmFixtures.workouts)

      vm.onSheetEvent(PreviewSheetEvent.OpenTechnique(1, 0))
      advanceUntilIdle()

      val sheet = assertIs<PreviewSheet.Technique>(vm.sheet.value)
      assertEquals(1, sheet.block)
      assertEquals(0, sheet.item)
      assertEquals("Back squat", sheet.content.name)
      assertEquals(listOf("step one", "step two"), sheet.content.instructions)
      assertEquals(listOf("squat.png"), sheet.content.images)

      vm.onSheetEvent(PreviewSheetEvent.OpenItem(sheet.block, sheet.item))
      advanceUntilIdle()
      assertIs<PreviewSheet.ItemEdit>(vm.sheet.value)
    }

  @Test
  fun `technique from the item sheet returns to the same draft`() =
    runTest(dispatcher) {
      val vm = viewModel(PreviewVmFixtures.workouts)
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(1, 0))
      advanceUntilIdle()
      val draft = assertIs<PreviewSheet.ItemEdit>(vm.sheet.value)

      vm.onSheetEvent(PreviewSheetEvent.OpenTechniqueFromItem)
      advanceUntilIdle()
      val technique = assertIs<PreviewSheet.Technique>(vm.sheet.value)
      assertEquals(draft, technique.returnTo)
      assertEquals(draft.draft, technique.draft)

      vm.onSheetEvent(PreviewSheetEvent.Dismiss)
      assertEquals(draft, vm.sheet.value)
    }

  @Test
  fun `technique from a picker row returns to the same picker and query`() =
    runTest(dispatcher) {
      val vm = viewModel(PreviewVmFixtures.workouts)
      vm.onSheetEvent(PreviewSheetEvent.OpenPicker(1))
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.Query("squat"))
      val picker = assertIs<PreviewSheet.ExercisePicker>(vm.sheet.value)

      vm.onSheetEvent(
        PreviewSheetEvent.OpenTechniqueFromOption(picker.options.first { it.id == "back-squat" }),
      )
      advanceUntilIdle()
      assertIs<PreviewSheet.Technique>(vm.sheet.value)

      vm.onSheetEvent(PreviewSheetEvent.Dismiss)
      assertEquals(picker, vm.sheet.value)
    }

  @Test
  fun `a new exercise without a catalog entry still opens a sheet`() =
    runTest(dispatcher) {
      val base = PreviewVmFixtures.record
      val proposed =
        NewExercise("Bird dog", MovementPattern.Core, emptyList(), "Bodyweight movement")
      val item =
        Item(
          exerciseId = null,
          newExercise = proposed,
          sets = 3,
          reps = 8,
          timeSec = null,
          distanceM = null,
          calories = null,
          load = null,
          restSec = null,
          note = null,
        )
      val record = base.copy(plan = base.plan.withItem(0, 0, item))
      val workouts =
        object : WorkoutRepository by PreviewVmFixtures.workouts {
          override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(record)
        }
      val vm = viewModel(workouts)

      vm.onSheetEvent(PreviewSheetEvent.OpenTechnique(0, 0))
      advanceUntilIdle()

      val sheet = assertIs<PreviewSheet.Technique>(vm.sheet.value)
      assertEquals("Bird dog", sheet.content.name)
      assertEquals(emptyList<String>(), sheet.content.images)
      assertEquals(emptyList<String>(), sheet.content.instructions)
    }

  private fun viewModel(workouts: WorkoutRepository) =
    WorkoutPreviewViewModel(
      workoutId = PreviewVmFixtures.record.id,
      workouts = workouts,
      catalog = techniqueCatalog,
      reworker = PreviewVmFixtures.reworker,
      confirmer = PreviewVmFixtures.confirmer,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
    )
}

/** Synthetic catalog with one exercised technique; no assets and no network. */
private val techniqueCatalog: CatalogRepository =
  object : CatalogRepository by PreviewVmFixtures.catalog {
    override fun observeAll(): Flow<List<Exercise>> =
      flowOf(
        listOf(
          Exercise(
            ExerciseId("back-squat"),
            "Back squat",
            MovementPattern.Squat,
            emptyList(),
            instructions = listOf("step one", "step two"),
            images = listOf("squat.png"),
          ),
        ),
      )
  }
