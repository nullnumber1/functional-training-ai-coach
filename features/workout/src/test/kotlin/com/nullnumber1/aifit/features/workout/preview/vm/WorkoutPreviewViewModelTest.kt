package com.nullnumber1.aifit.features.workout.preview.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.core.model.withTimer
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.TimerEditEvent
import com.nullnumber1.aifit.features.workout.edit.TimerField
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.ReworkErrorKind
import java.io.IOException
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

@OptIn(ExperimentalCoroutinesApi::class)
class WorkoutPreviewViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(StandardTestDispatcher())
  private val clock = FixedClock(Instant.parse("2026-12-07T09:00:00Z"))
  private val id = PreviewVmFixtures.record.id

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
  fun `content maps the plan names and facts from the record and catalog`() =
    runTest(dispatcher) {
      val record =
        record(completedBlocks = setOf(1), setLogs = listOf(SetLog(2, 0, 0, 40.0, 5, null, true)))
      viewModel(FakeWorkouts(record)).state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        val content = awaitItem() as PreviewUiState.Content
        assertEquals("Synthetic session", content.title)
        assertEquals("Synthetic rationale for the preview.", content.rationale)
        assertEquals(45, content.estimatedMinutes)
        assertEquals(
          listOf("Cat cow", "Back squat", "hip-stretch"),
          content.blocks.flatMap { it.items.map { item -> item.name } },
        )
        assertEquals(listOf(false, true, false), content.blocks.map { it.completed })
        assertEquals(listOf(false, true, true), content.blocks.map { it.locked })
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `missing record is not found`() =
    runTest(dispatcher) {
      viewModel(FakeWorkouts(null)).state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        assertEquals(PreviewUiState.NotFound, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `each manual edit stores manual source and exact before and after`() =
    runTest(dispatcher) {
      val original = record()
      val edited = original.plan.blocks[0].items[0].copy(sets = 5)
      val timer = TimerSpec(120, null, null, null, null, null)
      val cases =
        listOf(
          Triple(
            PreviewSheetEvent.OpenItem(0, 0),
            { vm: WorkoutPreviewViewModel -> vm.saveItem(0, 0, edited) },
            original.plan.withItem(0, 0, edited),
          ),
          Triple(
            PreviewSheetEvent.OpenItem(2, 0),
            { vm: WorkoutPreviewViewModel -> vm.deleteItem(2, 0) },
            original.plan.copy(blocks = original.plan.blocks.dropLast(1)),
          ),
          Triple(
            PreviewSheetEvent.OpenPicker(0),
            { vm: WorkoutPreviewViewModel -> vm.addItem(0, "back-squat") },
            original.plan.addItem(0, newItem("back-squat")),
          ),
          Triple(
            PreviewSheetEvent.OpenTimer(0),
            { vm: WorkoutPreviewViewModel -> vm.saveTimer(0, timer) },
            original.plan.withTimer(0, timer),
          ),
        )
      cases.forEach { (open, act, after) ->
        val workouts = FakeWorkouts(original)
        val vm = viewModel(workouts)
        advanceUntilIdle()
        vm.onSheetEvent(open)
        advanceUntilIdle()
        act(vm)
        advanceUntilIdle()
        assertEquals(
          Edit(clock.now(), EditSource.Manual, null, original.plan, after),
          workouts.edits.single(),
        )
        assertNull(vm.sheet.value)
      }
    }

  @Test
  fun `new item uses the standard dose`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(record())
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenPicker(0))
      advanceUntilIdle()
      vm.addItem(0, "back-squat")
      advanceUntilIdle()

      val added = workouts.edits.single().after.blocks[0].items.last()
      assertEquals("back-squat", added.exerciseId)
      assertEquals(3, added.sets)
      assertEquals(10, added.reps)
      assertNull(added.load)
      assertNull(added.restSec)
      assertNull(added.note)
    }

  @Test
  fun `frozen blocks ignore item and timer edits`() =
    runTest(dispatcher) {
      val timer = TimerSpec(120, null, null, null, null, null)
      val cases =
        listOf<Pair<PreviewSheetEvent, (WorkoutPreviewViewModel) -> Unit>>(
          PreviewSheetEvent.OpenItem(1, 0) to { it.saveItem(1, 0, newItem("changed")) },
          PreviewSheetEvent.OpenTimer(1) to { it.saveTimer(1, timer) },
          PreviewSheetEvent.OpenItem(1, 0) to { it.deleteItem(1, 0) },
          PreviewSheetEvent.OpenPicker(1) to { it.addItem(1, "changed") },
        )
      cases.forEach { (open, act) ->
        val workouts = FakeWorkouts(record())
        val vm = viewModel(workouts)
        advanceUntilIdle()
        vm.onSheetEvent(open)
        advanceUntilIdle()
        // Freeze after opening: the sheet stays open but the block is no longer editable.
        workouts.replace(record(completedBlocks = setOf(1)))
        advanceUntilIdle()
        act(vm)
        advanceUntilIdle()
        assertTrue(workouts.edits.isEmpty())
      }
    }

  @Test
  fun `restructure is refused before a locked block and allowed after it`() =
    runTest(dispatcher) {
      val frozen = record(completedBlocks = setOf(1))
      val cases =
        listOf<Pair<PreviewSheetEvent, (WorkoutPreviewViewModel) -> Unit>>(
          PreviewSheetEvent.OpenItem(0, 0) to { it.deleteItem(0, 0) },
          PreviewSheetEvent.OpenPicker(0) to { it.addItem(0, "back-squat") },
        )
      cases.forEach { (open, act) ->
        val workouts = FakeWorkouts(record())
        val vm = viewModel(workouts)
        advanceUntilIdle()
        vm.onSheetEvent(open)
        advanceUntilIdle()
        workouts.replace(frozen)
        advanceUntilIdle()
        act(vm)
        advanceUntilIdle()
        assertTrue(workouts.edits.isEmpty())
      }

      val workouts = FakeWorkouts(frozen)
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenPicker(2))
      advanceUntilIdle()
      vm.addItem(2, "back-squat")
      advanceUntilIdle()
      assertEquals(1, workouts.edits.size)
    }

  @Test
  fun `successful rework clears the feedback field`() =
    runTest(dispatcher) {
      val reworker = FakeReworker(ReworkOutcome.Reworked)
      val vm = viewModel(reworker = reworker)
      vm.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        awaitItem()
        vm.onFeedbackChange("less pressing")
        assertEquals("less pressing", (awaitItem() as PreviewUiState.Content).feedback)

        vm.rework()
        advanceUntilIdle()
        val done = awaitItem() as PreviewUiState.Content
        assertNull(done.reworkError)
        assertTrue(!done.reworking)
        assertEquals("", done.feedback)
        cancelAndIgnoreRemainingEvents()
      }
      assertEquals(listOf(id to "less pressing"), reworker.calls)
    }

  @Test
  fun `each rework failure maps to its preview error`() =
    runTest(dispatcher) {
      val cases =
        listOf<Pair<ReworkOutcome, ReworkErrorKind>>(
          ReworkOutcome.NotConfigured to ReworkErrorKind.NotConfigured,
          ReworkOutcome.NothingToRework to ReworkErrorKind.NothingToRework,
          *AiFailureKind.entries
            .map { it to ReworkErrorKind.valueOf(it.name) }
            .map { (kind, error) -> ReworkOutcome.Failed(kind, emptyList()) to error }
            .toTypedArray(),
        )
      cases.forEach { (outcome, expected) ->
        val vm = viewModel(reworker = FakeReworker(outcome))
        vm.state.test {
          awaitItem()
          awaitItem()
          vm.onFeedbackChange("less pressing")
          awaitItem()
          vm.rework()
          advanceUntilIdle()
          val failed = awaitItem() as PreviewUiState.Content
          assertEquals(expected, failed.reworkError)
          assertTrue(!failed.reworking)
          assertEquals("less pressing", failed.feedback)
          cancelAndIgnoreRemainingEvents()
        }
      }
    }

  @Test
  fun `blank feedback never reaches the reworker`() =
    runTest(dispatcher) {
      val reworker = FakeReworker()
      val vm = viewModel(reworker = reworker)
      advanceUntilIdle()
      vm.onFeedbackChange("   ")
      vm.rework()
      advanceUntilIdle()
      assertTrue(reworker.calls.isEmpty())
    }

  @Test
  fun `confirmation forwards block and item indices`() =
    runTest(dispatcher) {
      val confirmer = FakeConfirmer()
      viewModel(confirmer = confirmer).confirmSuggestion(0, 1)
      advanceUntilIdle()
      assertEquals(listOf(Triple(id, 0, 1)), confirmer.calls)
    }

  @Test
  fun `confirmation failure is visible, dismissible and cleared by a retry`() =
    runTest(dispatcher) {
      val confirmer = FakeConfirmer(failures = 1)
      val vm = viewModel(confirmer = confirmer)
      vm.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        assertFalse((awaitItem() as PreviewUiState.Content).confirmError)

        vm.confirmSuggestion(0, 1)
        advanceUntilIdle()
        assertTrue((awaitItem() as PreviewUiState.Content).confirmError)

        vm.dismissConfirmError()
        assertFalse((awaitItem() as PreviewUiState.Content).confirmError)

        vm.confirmSuggestion(0, 1)
        advanceUntilIdle()
        assertFalse((vm.state.value as PreviewUiState.Content).confirmError)
        cancelAndIgnoreRemainingEvents()
      }
      assertEquals(2, confirmer.calls.size)
    }

  @Test
  fun `a repeated confirmation tap while one is in flight is ignored`() =
    runTest(dispatcher) {
      val confirmer = GatedConfirmer()
      val vm = viewModel(confirmer = confirmer)
      vm.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        awaitItem()

        vm.confirmSuggestion(0, 1)
        advanceUntilIdle()
        vm.confirmSuggestion(0, 1)
        advanceUntilIdle()
        // The second tap never reaches the confirmer, so the first one owns the catalog write.
        assertEquals(1, confirmer.calls.size)
        assertFalse((vm.state.value as PreviewUiState.Content).confirmError)

        // A dismissal while the first call is in flight must hide its late failure as well.
        vm.dismissConfirmError()
        advanceUntilIdle()
        confirmer.first.complete(Unit)
        advanceUntilIdle()
        assertFalse((vm.state.value as PreviewUiState.Content).confirmError)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `successful rework closes the sheet without saving its draft`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(record())
      val vm = viewModel(workouts, reworker = FakeReworker(ReworkOutcome.Reworked))
      advanceUntilIdle()

      vm.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      advanceUntilIdle()
      val sheet = vm.sheet.value as PreviewSheet.ItemEdit
      vm.onSheetEvent(PreviewSheetEvent.ItemEdit(ItemEditEvent.SetsDelta(1)))
      assertEquals(4, (vm.sheet.value as PreviewSheet.ItemEdit).draft.sets)

      vm.onFeedbackChange("less pressing")
      vm.rework()
      advanceUntilIdle()

      assertNull(vm.sheet.value)
      vm.saveItem(sheet.block, sheet.item, newItem("changed"))
      advanceUntilIdle()
      assertTrue(workouts.edits.isEmpty())
    }

  @Test
  fun `sheet closes when its indices fall outside the replaced plan`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(recordWithFiveItemsInLastBlock(record()))
      val vm = viewModel(workouts)
      advanceUntilIdle()

      vm.onSheetEvent(PreviewSheetEvent.OpenItem(2, 4))
      advanceUntilIdle()
      assertNotNull(vm.sheet.value as? PreviewSheet.ItemEdit)

      val shorter = record().let { it.copy(plan = it.plan.copy(blocks = it.plan.blocks.take(2))) }
      workouts.replace(shorter)
      advanceUntilIdle()

      assertNull(vm.sheet.value)
      vm.saveItem(2, 4, newItem("changed"))
      advanceUntilIdle()
      assertTrue(workouts.edits.isEmpty())
    }

  @Test
  fun `a timer saved after a successful rework is ignored`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(record())
      val vm = viewModel(workouts, reworker = FakeReworker(ReworkOutcome.Reworked))
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenTimer(0))
      advanceUntilIdle()
      assertNotNull(vm.sheet.value as? PreviewSheet.TimerEdit)

      vm.onFeedbackChange("less pressing")
      vm.rework()
      advanceUntilIdle()
      assertNull(vm.sheet.value)

      vm.saveTimer(0, TimerSpec(120, null, null, null, null, null))
      advanceUntilIdle()
      assertTrue(workouts.edits.isEmpty())
    }

  @Test
  fun `an item deleted after the sheet is dismissed is ignored`() =
    runTest(dispatcher) {
      val original = record()
      val twoItems = original.plan.addItem(0, newItem("cat_cow"))
      val workouts = FakeWorkouts(original.copy(plan = twoItems))
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(0, 1))
      advanceUntilIdle()
      assertNotNull(vm.sheet.value as? PreviewSheet.ItemEdit)

      vm.onSheetEvent(PreviewSheetEvent.Dismiss)
      vm.deleteItem(0, 1)
      advanceUntilIdle()

      assertTrue(workouts.edits.isEmpty())
      assertEquals(twoItems, workouts.get(id)?.plan)
    }

  @Test
  fun `an item added after the picker is dismissed is ignored`() =
    runTest(dispatcher) {
      val original = record()
      val workouts = FakeWorkouts(original)
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenPicker(1))
      advanceUntilIdle()
      val picker = checkNotNull(vm.sheet.value as? PreviewSheet.ExercisePicker)
      assertEquals(1, picker.block)
      assertNull(picker.item)

      vm.onSheetEvent(PreviewSheetEvent.Dismiss)
      vm.addItem(1, "squat")
      advanceUntilIdle()

      assertTrue(workouts.edits.isEmpty())
      assertEquals(original.plan, workouts.get(id)?.plan)
    }

  @Test
  fun `deleting an item from its open sheet applies the edit and closes the sheet`() =
    runTest(dispatcher) {
      val original = record()
      val workouts = FakeWorkouts(original)
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      advanceUntilIdle()

      vm.deleteItem(0, 0)
      advanceUntilIdle()

      assertEquals(
        Edit(clock.now(), EditSource.Manual, null, original.plan, original.plan.removeItem(0, 0)),
        workouts.edits.single(),
      )
      assertNull(vm.sheet.value)
    }

  @Test
  fun `saves at indices outside the plan are ignored without an edit`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(record())
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(2, 0))
      advanceUntilIdle()
      assertNull((vm.sheet.value as PreviewSheet.ItemEdit).draft.pattern)

      vm.saveItem(2, 99, newItem("changed"))
      vm.saveTimer(99, TimerSpec(120, null, null, null, null, null))
      vm.deleteItem(99, 0)
      vm.addItem(99, "changed")
      advanceUntilIdle()

      assertTrue(workouts.edits.isEmpty())
      assertNotNull(vm.sheet.value)
    }

  @Test
  fun `failed rework keeps the open sheet`() =
    runTest(dispatcher) {
      val vm =
        viewModel(
          reworker = FakeReworker(ReworkOutcome.Failed(AiFailureKind.Server, emptyList())),
        )
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      advanceUntilIdle()
      val opened = vm.sheet.value
      assertNotNull(opened)

      vm.onFeedbackChange("less pressing")
      vm.rework()
      advanceUntilIdle()

      assertEquals(opened, vm.sheet.value)
    }

  @Test
  fun `start emits one open run event`() =
    runTest(dispatcher) {
      val vm = viewModel()
      vm.start()
      vm.events.test {
        assertEquals(PreviewEvent.OpenRun(id), awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `sheets keep drafts and picker choices`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(record())
      val vm = viewModel(workouts)
      advanceUntilIdle()

      vm.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      advanceUntilIdle()
      val item = vm.sheet.value as PreviewSheet.ItemEdit
      assertEquals(3, item.draft.sets)
      assertEquals(MovementPattern.Mobility, item.draft.pattern)
      vm.onSheetEvent(PreviewSheetEvent.ItemEdit(ItemEditEvent.SetsDelta(1)))
      assertEquals(4, (vm.sheet.value as PreviewSheet.ItemEdit).draft.sets)

      val option = ExerciseOption("back-squat", "Back squat", MovementPattern.Squat)
      vm.onSheetEvent(PreviewSheetEvent.OpenPickerFromItem)
      advanceUntilIdle()
      val picker = vm.sheet.value as PreviewSheet.ExercisePicker
      assertEquals(
        PreviewVmFixtures.exercises.map {
          ExerciseOption(it.id.value, it.name, it.pattern)
        },
        picker.options,
      )
      vm.onSheetEvent(PreviewSheetEvent.Query("squat"))
      assertEquals("squat", (vm.sheet.value as PreviewSheet.ExercisePicker).query)
      vm.onSheetEvent(PreviewSheetEvent.PickExercise(option))
      advanceUntilIdle()
      val replaced = (vm.sheet.value as PreviewSheet.ItemEdit).draft
      assertEquals("back-squat", replaced.exerciseId)
      assertEquals(MovementPattern.Squat, replaced.pattern)

      vm.onSheetEvent(PreviewSheetEvent.OpenTimer(2))
      advanceUntilIdle()
      vm.onSheetEvent(
        PreviewSheetEvent.TimerEdit(TimerEditEvent.Field(TimerField.DurationSec, 15)),
      )
      assertEquals(315, (vm.sheet.value as PreviewSheet.TimerEdit).draft.timer.durationSec)

      vm.onSheetEvent(PreviewSheetEvent.OpenPicker(2))
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.PickExercise(option))
      advanceUntilIdle()
      assertEquals("back-squat", workouts.edits.single().after.blocks[2].items.last().exerciseId)
      assertNull(vm.sheet.value)
    }

  @Test
  fun `two simultaneous item saves write only one edit`() =
    runTest(dispatcher) {
      val original = record()
      val workouts = GatedWorkouts(original)
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      advanceUntilIdle()

      val changed = original.plan.blocks[0].items[0].copy(sets = 5)
      val first = launch { vm.saveItem(0, 0, changed) }
      val second = launch { vm.saveItem(0, 0, changed) }
      advanceUntilIdle()
      // The first write waits with the old plan still stored; the queued tap must see the sheet
      // closed when it reaches the lock and must not write a second, no-op edit.
      workouts.releaseFirst.complete(Unit)
      advanceUntilIdle()
      first.join()
      second.join()

      assertEquals(original.plan, workouts.edits.single().before)
      assertEquals(changed, workouts.get(id)?.plan?.blocks?.get(0)?.items?.get(0))
      assertNull(vm.sheet.value)
    }

  @Test
  fun `two simultaneous deletes remove only one item`() =
    runTest(dispatcher) {
      val original = recordWithFiveItemsInLastBlock(record())
      val workouts = GatedWorkouts(original)
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(2, 0))
      advanceUntilIdle()

      val first = launch { vm.deleteItem(2, 0) }
      val second = launch { vm.deleteItem(2, 0) }
      advanceUntilIdle()
      workouts.releaseFirst.complete(Unit)
      advanceUntilIdle()
      first.join()
      second.join()

      // The second tap must not delete a different item shifted into index 0 by the first one.
      assertEquals(1, workouts.edits.size)
      assertEquals(4, workouts.get(id)?.plan?.blocks?.get(2)?.items?.size)
      assertNull(vm.sheet.value)
    }

  @Test
  fun `two simultaneous adds append only one item`() =
    runTest(dispatcher) {
      val original = record()
      val workouts = GatedWorkouts(original)
      val vm = viewModel(workouts)
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenPicker(0))
      advanceUntilIdle()

      val first = launch { vm.addItem(0, "back-squat") }
      val second = launch { vm.addItem(0, "back-squat") }
      advanceUntilIdle()
      workouts.releaseFirst.complete(Unit)
      advanceUntilIdle()
      first.join()
      second.join()

      assertEquals(1, workouts.edits.size)
      assertEquals(
        original.plan.blocks[0].items.size + 1,
        workouts.get(id)?.plan?.blocks?.get(0)?.items?.size,
      )
      assertNull(vm.sheet.value)
    }

  @Test
  fun `an item save racing a rework keeps the reworked plan`() =
    runTest(dispatcher) {
      val original = record()
      val workouts = GatedWorkouts(original)
      val reworked = original.plan.copy(title = "Reworked plan")
      val reworkGate = CompletableDeferred<Unit>()
      val reworker = WorkoutReworker { _, feedback ->
        workouts.replacePlanSilently(reworked)
        reworkGate.await()
        ReworkOutcome.Reworked
      }
      val vm = viewModel(workouts, reworker = reworker)
      val messages = mutableListOf<PreviewMessage>()
      val collector = launch(dispatcher) { vm.messageEvents.collect(messages::add) }
      advanceUntilIdle()
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      advanceUntilIdle()

      val changed = original.plan.blocks[0].items[0].copy(sets = 5)
      val save = launch { vm.saveItem(0, 0, changed) }
      advanceUntilIdle()
      assertTrue(workouts.firstEntered.isCompleted)

      vm.onFeedbackChange("less pressing")
      vm.rework()
      advanceUntilIdle()
      workouts.releaseFirst.complete(Unit)
      advanceUntilIdle()
      save.join()
      reworkGate.complete(Unit)
      advanceUntilIdle()

      // A stale edit must be reported, not thrown into the coroutine, and must not replace the
      // reworked plan.
      assertEquals(reworked, workouts.get(id)?.plan)
      assertEquals(emptyList<Edit>(), workouts.edits.filter { it.source == EditSource.Manual })
      assertEquals(listOf(PreviewMessage.EditRejected), messages)
      collector.cancel()
    }

  private fun viewModel(
    workouts: WorkoutRepository = FakeWorkouts(record()),
    reworker: WorkoutReworker = FakeReworker(),
    confirmer: NewExerciseConfirmer = FakeConfirmer(),
  ) =
    WorkoutPreviewViewModel(
      workoutId = id,
      workouts = workouts,
      catalog = PreviewVmFixtures.catalog,
      reworker = reworker,
      confirmer = confirmer,
      clock = clock,
      zone = ZoneId.of("UTC"),
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
    )

  private fun record(
    completedBlocks: Set<Int> = emptySet(),
    setLogs: List<SetLog> = emptyList(),
  ): WorkoutRecord =
    PreviewVmFixtures.record.copy(completedBlocks = completedBlocks, setLogs = setLogs)
}

/** The preview of a workout whose run has already started: read-only plan, continue the run. */
class WorkoutPreviewInProgressTest {
  private val dispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(StandardTestDispatcher())
  private val clock = FixedClock(Instant.parse("2026-12-07T09:00:00Z"))
  private val id = PreviewVmFixtures.record.id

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
  fun `an in progress preview keeps the record and continues the run`() =
    runTest(dispatcher) {
      val running =
        PreviewVmFixtures.record.copy(
          completedBlocks = setOf(0),
          setLogs = listOf(SetLog(1, 0, 0, 40.0, 5, null, true)),
          status = WorkoutStatus.InProgress,
          startedAt = clock.now(),
        )
      val workouts = FakeWorkouts(running)
      val vm = viewModel(workouts)
      advanceUntilIdle()

      vm.state.test {
        assertEquals(PreviewUiState.Loading, awaitItem())
        assertTrue((awaitItem() as PreviewUiState.Content).inProgress)
        cancelAndIgnoreRemainingEvents()
      }
      vm.start()
      vm.events.test { assertEquals(PreviewEvent.OpenRun(id), awaitItem()) }

      val after = workouts.get(id)
      assertNotNull(after)
      // Field by field: opening the preview is a read and the primary action resumes the run.
      assertEquals(running.status, after.status)
      assertEquals(running.plan, after.plan)
      assertEquals(running.setLogs, after.setLogs)
      assertEquals(running.metconResults, after.metconResults)
      assertEquals(running.completedBlocks, after.completedBlocks)
      assertEquals(running.startedAt, after.startedAt)
      assertEquals(running, after)
      assertEquals(emptyList<Edit>(), workouts.edits)
    }

  @Test
  fun `an in progress preview ignores rework and plan edits`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(PreviewVmFixtures.record.copy(status = WorkoutStatus.InProgress))
      val reworker = FakeReworker()
      val vm = viewModel(workouts, reworker = reworker)
      advanceUntilIdle()

      vm.onFeedbackChange("less pressing")
      vm.rework()
      vm.onSheetEvent(PreviewSheetEvent.OpenItem(0, 0))
      vm.onSheetEvent(PreviewSheetEvent.OpenTimer(0))
      vm.onSheetEvent(PreviewSheetEvent.OpenPicker(0))
      advanceUntilIdle()

      assertNull(vm.sheet.value)
      assertEquals(emptyList<Pair<String, String>>(), reworker.calls)
      assertEquals(emptyList<Edit>(), workouts.edits)
    }

  private fun viewModel(
    workouts: WorkoutRepository,
    reworker: WorkoutReworker = FakeReworker(),
  ) =
    WorkoutPreviewViewModel(
      workoutId = id,
      workouts = workouts,
      catalog = PreviewVmFixtures.catalog,
      reworker = reworker,
      confirmer = FakeConfirmer(),
      clock = clock,
      zone = ZoneId.of("UTC"),
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
    )
}

private class FixedClock(private val instant: Instant) : Clock {
  override fun now(): Instant = instant
}

/**
 * Reads a mutable record and records every applied edit; unused repository methods are delegated.
 */
private class FakeWorkouts(initial: WorkoutRecord?) :
  WorkoutRepository by PreviewVmFixtures.workouts {
  private val flow = MutableStateFlow(initial)
  val edits = mutableListOf<Edit>()

  fun replace(record: WorkoutRecord?) {
    flow.value = record
  }

  override fun observe(id: String): Flow<WorkoutRecord?> = flow.map { record ->
    record?.takeIf { it.id == id }
  }

  override suspend fun get(id: String): WorkoutRecord? = flow.value?.takeIf { it.id == id }

  override suspend fun applyEdit(id: String, edit: Edit) {
    edits += edit
    flow.update { current -> current?.copy(plan = edit.after, edits = current.edits + edit) }
  }
}

/**
 * Enforces the Room staleness check and holds the first write at a gate, so two callers can read
 * the same plan before either applies it. A second write released after the first one is stale.
 */
private class GatedWorkouts(initial: WorkoutRecord) :
  WorkoutRepository by PreviewVmFixtures.workouts {
  private val flow = MutableStateFlow(initial)
  val edits = mutableListOf<Edit>()
  val firstEntered = CompletableDeferred<Unit>()
  val releaseFirst = CompletableDeferred<Unit>()
  private var applies = 0

  override fun observe(id: String): Flow<WorkoutRecord?> = flow.map {
    it.takeIf { record ->
      record.id == id
    }
  }

  override suspend fun get(id: String): WorkoutRecord? = flow.value.takeIf { it.id == id }

  /** A write from outside the preview, like a rework saving its new plan. */
  fun replacePlanSilently(plan: WorkoutPlan) {
    flow.value = flow.value.copy(plan = plan)
  }

  override suspend fun applyEdit(id: String, edit: Edit) {
    if (++applies == 1) {
      firstEntered.complete(Unit)
      releaseFirst.await()
    }
    // Room checks the plan after entering the transaction, so the check belongs after the gate.
    val current = flow.value
    check(current.plan == edit.before) { "Edit of $id is based on a stale plan" }
    edits += edit
    flow.value = current.copy(plan = edit.after, edits = current.edits + edit)
  }
}

private class FakeReworker(private val outcome: ReworkOutcome = ReworkOutcome.Reworked) :
  WorkoutReworker {
  val calls = mutableListOf<Pair<String, String>>()

  override suspend fun rework(workoutId: String, feedback: String): ReworkOutcome {
    calls += workoutId to feedback
    return outcome
  }
}

private class FakeConfirmer(private val failures: Int = 0) : NewExerciseConfirmer {
  val calls = mutableListOf<Triple<String, Int, Int>>()
  private var remaining = failures

  override suspend fun confirm(workoutId: String, blockIndex: Int, itemIndex: Int): ExerciseId {
    calls += Triple(workoutId, blockIndex, itemIndex)
    if (remaining > 0) {
      remaining--
      throw IOException("synthetic catalog failure")
    }
    return ExerciseId("custom_synthetic")
  }
}

/** Suspends the first confirmation so a later attempt can finish while it is still in flight. */
private class GatedConfirmer : NewExerciseConfirmer {
  val calls = mutableListOf<Triple<String, Int, Int>>()
  val first = CompletableDeferred<Unit>()
  private var started = false

  override suspend fun confirm(workoutId: String, blockIndex: Int, itemIndex: Int): ExerciseId {
    calls += Triple(workoutId, blockIndex, itemIndex)
    if (!started) {
      started = true
      first.await()
      throw IOException("synthetic catalog failure")
    }
    return ExerciseId("custom_synthetic")
  }
}

/** Keeps the expected plan readable in the manual-edit table. */
private fun WorkoutPlan.addItem(block: Int, item: Item): WorkoutPlan =
  copy(
    blocks =
      blocks.mapIndexed { index, value ->
        if (index == block) value.copy(items = value.items + item) else value
      },
  )

private fun recordWithFiveItemsInLastBlock(base: WorkoutRecord): WorkoutRecord {
  val blocks = base.plan.blocks.toMutableList()
  blocks[2] = blocks[2].copy(items = List(5) { newItem("cat_cow") })
  return base.copy(plan = base.plan.copy(blocks = blocks))
}

private fun newItem(exerciseId: String) =
  Item(exerciseId, null, 3, 10, null, null, null, null, null, null)
