package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures.AMRAP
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
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val TECHNIQUE_ERROR_TEXT = "Workout unavailable"

/**
 * F12 hint tests of the run ViewModel. Separate from [WorkoutRunViewModelTest] to keep both classes
 * below the detekt limit; all collaborators are synthetic and no real catalog is read.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class WorkoutRunTechniqueViewModelTest {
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
  fun `technique opens from the catalog and does not touch the timer`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm =
        viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))), timer)
      val run = content(vm)
      assertTrue(run.techniqueAvailable)

      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(run.blockIndex, run.itemIndex ?: 0))
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.Technique>(vm.sheet.value)
      assertEquals(STRENGTH, sheet.block)
      assertEquals(0, sheet.item)
      assertEquals("Back squat", sheet.content.name)
      assertEquals(listOf("technique.png"), sheet.content.images)
      assertEquals(
        listOf("Brace your core.", "Descend below your knees."),
        sheet.content.instructions,
      )
      assertEquals(emptyList(), timer.calls)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      assertNull(vm.sheet.value)
    }

  @Test
  fun `technique follows the hero item in every non sets format`() =
    runTest(dispatcher) {
      val formats =
        listOf(
          BlockFormat.Flow,
          BlockFormat.Amrap,
          BlockFormat.ForTime,
          BlockFormat.Emom,
          BlockFormat.Intervals,
          BlockFormat.Tabata,
        )
      formats.forEach { format ->
        val base = singleBlockRecord(BlockKind.Metcon, format)
        val block = base.plan.blocks[0]
        val record =
          base.copy(
            plan =
              base.plan.copy(
                blocks =
                  listOf(
                    block.copy(items = listOf(block.items[0].copy(exerciseId = "back-squat"))),
                  ),
              ),
          )
        val vm = viewModel(FakeRunWorkouts(record))
        val run = content(vm)
        assertEquals(0, run.itemIndex, "format $format")
        assertTrue(run.techniqueAvailable, "format $format")

        vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(run.blockIndex, run.itemIndex ?: 0))
        advanceUntilIdle()

        assertEquals(
          "Back squat",
          assertIs<RunSheet.Technique>(vm.sheet.value).content.name,
          "format $format",
        )
      }
    }

  @Test
  fun `technique follows the current emom interval`() =
    runTest(dispatcher) {
      val base = singleBlockRecord(BlockKind.Metcon, BlockFormat.Emom)
      val block = base.plan.blocks[0]
      val template = block.items[0]
      val record =
        base.copy(
          plan =
            base.plan.copy(
              blocks =
                listOf(
                  block.copy(
                    items =
                      listOf(
                        template.copy(exerciseId = "back-squat"),
                        template.copy(exerciseId = "second-movement"),
                      ),
                  ),
                ),
            ),
        )
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(record), timer)
      assertEquals(0, content(vm).itemIndex)

      timer.emit(RunVmFixtures.status(0, TimerPhase.Work, round = 2, totalRounds = 4))
      val run = content(vm)
      assertEquals(1, run.itemIndex)
      assertTrue(run.techniqueAvailable)
      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(run.blockIndex, run.itemIndex ?: 0))
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.Technique>(vm.sheet.value)
      assertEquals(1, sheet.item)
      assertEquals("Second movement", sheet.content.name)
    }

  @Test
  fun `technique follows the sets item the finished rests moved the hero to`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(threePositionRecord()), timer)
      val collector = launch { vm.state.collect {} }
      advanceUntilIdle()
      repeat(2) {
        vm.onAdjustEvent(RunAdjustEvent.Rest)
        advanceUntilIdle()
        vm.skipRest()
        advanceUntilIdle()
      }
      val run = content(vm)
      assertEquals(1, run.itemIndex)

      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(run.blockIndex, run.itemIndex ?: 0))
      advanceUntilIdle()
      collector.cancel()

      val sheet = assertIs<RunSheet.Technique>(vm.sheet.value)
      assertEquals(1, sheet.item)
      assertEquals("Second movement", sheet.content.name)
    }

  @Test
  fun `a position without catalog technique still opens a sheet`() =
    runTest(dispatcher) {
      val vm =
        viewModel(
          FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))),
          catalog = PreviewVmFixtures.catalog,
        )
      assertFalse(content(vm).techniqueAvailable)

      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(STRENGTH, 0))
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.Technique>(vm.sheet.value)
      assertEquals("Back squat", sheet.content.name)
      assertEquals(emptyList<String>(), sheet.content.images)
      assertEquals(emptyList<String>(), sheet.content.instructions)
    }

  @Test
  fun `a non current position opens its own sheet and leaves the timer alone`() =
    runTest(dispatcher) {
      val record = threePositionRecord()
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(record), timer)
      val before = content(vm)

      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(STRENGTH, 2))
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.Technique>(vm.sheet.value)
      assertEquals(STRENGTH, sheet.block)
      assertEquals(2, sheet.item)
      assertEquals("Third movement", sheet.content.name)
      assertEquals(listOf("Third step."), sheet.content.instructions)
      assertEquals(before.itemIndex, content(vm).itemIndex)
      assertEquals(emptyList(), timer.calls)
    }

  @Test
  fun `technique follows a manually shown item and leaves the timer alone`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val vm = viewModel(FakeRunWorkouts(threePositionRecord()), timer)
      assertEquals(0, content(vm).itemIndex)

      assertTrue(vm.onExerciseShown(1))
      val run = content(vm)
      assertEquals(1, run.itemIndex)

      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(run.blockIndex, run.itemIndex ?: 0))
      advanceUntilIdle()

      val sheet = assertIs<RunSheet.Technique>(vm.sheet.value)
      assertEquals(STRENGTH, sheet.block)
      assertEquals(1, sheet.item)
      assertEquals("Second movement", sheet.content.name)
      assertEquals(emptyList(), timer.calls)
    }

  @Test
  fun `edit from the technique sheet returns to Adjust`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(STRENGTH, 0))
      advanceUntilIdle()
      assertIs<RunSheet.Technique>(vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.Open)
      advanceUntilIdle()

      assertNull(vm.sheet.value)
      assertNotNull(vm.adjust.value)
    }

  @Test
  fun `technique never stacks on another open sheet`() =
    runTest(dispatcher) {
      var catalogReads = 0
      val countingCatalog =
        object : CatalogRepository by techniqueCatalog {
          override fun observeAll(): Flow<List<Exercise>> {
            catalogReads++
            return techniqueCatalog.observeAll()
          }
        }
      val vm =
        viewModel(
          FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))),
          catalog = countingCatalog,
        )
      advanceUntilIdle()
      val run = content(vm)
      vm.onAdjustEvent(RunAdjustEvent.OpenItem(STRENGTH, 0))
      advanceUntilIdle()
      val opened = assertIs<RunSheet.ItemEdit>(vm.sheet.value)
      val readsBefore = catalogReads

      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(run.blockIndex, run.itemIndex ?: 0))
      advanceUntilIdle()

      assertEquals(opened, vm.sheet.value)
      // The open sheet must short-circuit the hint before it reads the catalog.
      assertEquals(readsBefore, catalogReads)
    }

  @Test
  fun `technique does not overwrite a sheet opened while its catalog read is pending`() =
    runTest(dispatcher) {
      val timer = FakeTimer()
      val gate = CompletableDeferred<Unit>()
      val gatedCatalog =
        object : CatalogRepository by techniqueCatalog {
          override fun observeAll(): Flow<List<Exercise>> = flow {
            gate.await()
            emit(
              listOf(
                Exercise(
                  ExerciseId("cat_cow"),
                  "Cat cow",
                  MovementPattern.Mobility,
                  emptyList(),
                  instructions = listOf("Round your spine."),
                ),
              ),
            )
          }
        }
      val vm =
        viewModel(
          FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP, STRENGTH))),
          timer,
          catalog = gatedCatalog,
        )
      advanceUntilIdle()

      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueItem(AMRAP, 0))
      runCurrent()
      assertNull(vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.OpenTimer(AMRAP))
      advanceUntilIdle()
      val opened = assertIs<RunSheet.TimerEdit>(vm.sheet.value)

      gate.complete(Unit)
      advanceUntilIdle()
      assertEquals(opened, vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      assertNull(vm.sheet.value)
    }

  @Test
  fun `technique from the item sheet returns to the same draft`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      advanceUntilIdle()
      vm.onAdjustEvent(RunAdjustEvent.OpenItem(STRENGTH, 0))
      advanceUntilIdle()
      val draft = assertIs<RunSheet.ItemEdit>(vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.OpenTechniqueFromItem)
      advanceUntilIdle()
      val technique = assertIs<RunSheet.Technique>(vm.sheet.value)
      assertEquals(draft, technique.returnTo)
      assertEquals(draft.draft, technique.draft)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      assertEquals(draft, vm.sheet.value)
    }

  @Test
  fun `technique from a picker row returns to the same picker and query`() =
    runTest(dispatcher) {
      val vm = viewModel(FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(WARMUP))))
      advanceUntilIdle()
      vm.onAdjustEvent(RunAdjustEvent.OpenItem(STRENGTH, 0))
      advanceUntilIdle()
      vm.onAdjustEvent(RunAdjustEvent.OpenPickerFromItem)
      advanceUntilIdle()
      vm.onAdjustEvent(RunAdjustEvent.Query("squat"))
      val picker = assertIs<RunSheet.ExercisePicker>(vm.sheet.value)

      vm.onAdjustEvent(
        RunAdjustEvent.OpenTechniqueFromOption(picker.options.first { it.id == "back-squat" }),
      )
      advanceUntilIdle()
      assertIs<RunSheet.Technique>(vm.sheet.value)

      vm.onAdjustEvent(RunAdjustEvent.DismissSheet)
      assertEquals(picker, vm.sheet.value)
    }

  /** Three catalog movements in the current block, so a row tap can target a non-hero item. */
  private fun threePositionRecord(): WorkoutRecord {
    val base = RunVmFixtures.record(completedBlocks = setOf(WARMUP))
    val template = base.plan.blocks[STRENGTH].items[0]
    val items =
      listOf("back-squat", "second-movement", "third-movement").map {
        template.copy(exerciseId = it)
      }
    return base.copy(
      plan =
        base.plan.copy(
          blocks =
            base.plan.blocks.mapIndexed { index, block ->
              if (index == STRENGTH) block.copy(items = items) else block
            },
        ),
    )
  }

  /** A one-block record, so a finished timer belongs to the block under test. */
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

  private fun viewModel(
    workouts: FakeRunWorkouts,
    timer: FakeTimer = FakeTimer(),
    catalog: CatalogRepository = techniqueCatalog,
  ) =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      EditableRunWorkouts(workouts),
      catalog,
      timer,
      SavedStateHandle(),
      text = { TECHNIQUE_ERROR_TEXT },
      reworker = RecordingReworker(),
      appScope = noOpAppScope,
    )

  /** Collects the derived flows until the state settles, then snapshots what the screen sees. */
  private fun TestScope.content(vm: WorkoutRunViewModel): TechniqueContent {
    val stateCollector = launch { vm.state.collect {} }
    val rowsCollector = launch { vm.rows.collect {} }
    advanceUntilIdle()
    stateCollector.cancel()
    rowsCollector.cancel()
    val ready = assertIs<RunScreenState.Ready>(vm.state.value).run
    return TechniqueContent(
      ready.blockIndex,
      ready.itemIndex,
      ready.techniqueAvailable,
      vm.rows.value,
    )
  }

  private data class TechniqueContent(
    val blockIndex: Int,
    val itemIndex: Int?,
    val techniqueAvailable: Boolean,
    val rows: List<SetRowUi>,
  )
}

/** Synthetic catalog exercise with F12 content; no network and no real assets. */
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
            instructions = listOf("Brace your core.", "Descend below your knees."),
            images = listOf("technique.png"),
          ),
          Exercise(
            ExerciseId("second-movement"),
            "Second movement",
            MovementPattern.Hinge,
            emptyList(),
            instructions = listOf("Second step."),
          ),
          Exercise(
            ExerciseId("third-movement"),
            "Third movement",
            MovementPattern.Core,
            emptyList(),
            instructions = listOf("Third step."),
          ),
        ),
      )
  }
