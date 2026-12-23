package com.nullnumber1.aifit.features.workout.acceptance

import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.core.model.withTimer
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.TimerEditEvent
import com.nullnumber1.aifit.features.workout.edit.TimerField
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheetEvent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The key and the values of the open sheet that the released versions save. */
private const val OLD_SHEET_KEY = "sheet"

/**
 * Acceptance tests of #698, part 2: values entered in the editors of the preview survive process
 * death, and they never land on an item or a timer they were not made for.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class ExerciseDraftProcessDeathAcceptanceTest {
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
  fun `every value of the item editor and the new exercise are back and can be saved`() =
    runTest(dispatcher) {
      val killed = start()
      val changed = killed.changeEverything()

      val restored = restart(killed)

      assertEquals(changed, restored.editor())
      restored.save(restored.editor())
      assertEquals(changed.draft.toItem(), restored.store.item(DRAFT_LIFTS, DRAFT_FULL))
      assertEquals(1, restored.store.workouts.edits.size, "stored edits")
      assertNull(restored.sheet)
    }

  @Test
  fun `every value of the timer editor is back and can be saved`() =
    runTest(dispatcher) {
      val killed = start()
      val changed = killed.changeTimer()

      val restored = restart(killed)

      assertEquals(changed, restored.timer())
      restored.viewModel.saveTimer(DRAFT_TABATA, restored.timer())
      advanceUntilIdle()
      assertEquals(changed, restored.store.plan.blocks[DRAFT_TABATA].timer)
      assertEquals(1, restored.store.workouts.edits.size, "stored edits")
    }

  @Test
  fun `the picker is back with its search and Back returns to the changed values`() =
    runTest(dispatcher) {
      val killed = start()
      killed.openItem(DRAFT_SQUAT)
      val changed = killed.changeDose()
      killed.openPicker()
      killed.search("pull")

      val restored = restart(killed)

      assertEquals("pull", restored.picker().query)
      assertEquals(true, restored.picker().fromEditor)
      restored.dismiss()
      assertEquals(changed, restored.editor())
    }

  @Test
  fun `the picker of Add exercise is back with its search`() =
    runTest(dispatcher) {
      val killed = start()
      killed.openAdd(DRAFT_LIFTS)
      killed.search("pull")

      val restored = restart(killed)

      assertEquals("pull", restored.picker().query)
      assertEquals(false, restored.picker().fromEditor)
      restored.dismiss()
      assertNull(restored.sheet)
    }

  @Test
  fun `a cleared weight is back as cleared`() =
    runTest(dispatcher) {
      val killed = start()
      killed.openItem(DRAFT_SQUAT)
      killed.change(ItemEditEvent.KgText(""))
      val changed = killed.editor()
      assertNull(changed.draft.kg, "setup: the weight is cleared")

      val restored = restart(killed)

      assertNull(restored.editor().draft.kg)
      assertEquals(changed, restored.editor())
    }

  @Test
  fun `an item with a new dose shows the plan and not the old draft`() =
    assertPlanWins(
      draftPlan.withItem(DRAFT_LIFTS, DRAFT_SQUAT, squat().copy(sets = 5, restSec = 120)),
    )

  @Test
  fun `another exercise at the position shows the plan and not the old draft`() =
    assertPlanWins(
      draftPlan.withItem(
        DRAFT_LIFTS,
        DRAFT_SQUAT,
        squat().copy(exerciseId = PickerExercise.ZercherLunge.id),
      ),
    )

  @Test
  fun `a changed timer shows the plan and not the old draft`() =
    runTest(dispatcher) {
      val planned = TimerSpec(null, null, null, 40, 20, 6)
      val killed = start()
      assertNotEquals(planned, killed.changeTimer(), "setup: the draft")
      killed.store.replacePlan(draftPlan.withTimer(DRAFT_TABATA, planned))

      val restored = restart(killed)

      assertEquals(planned, restored.timer())
      restored.viewModel.saveTimer(DRAFT_TABATA, restored.timer())
      advanceUntilIdle()
      assertEquals(planned, restored.store.plan.blocks[DRAFT_TABATA].timer)
    }

  @Test
  fun `Back in a restored picker never shows the old draft when the item has changed`() =
    runTest(dispatcher) {
      val planned = squat().copy(sets = 5)
      val killed = start()
      killed.openItem(DRAFT_SQUAT)
      killed.changeDose()
      killed.openPicker()
      killed.store.replacePlan(draftPlan.withItem(DRAFT_LIFTS, DRAFT_SQUAT, planned))

      val restored = restart(killed)
      assertIs<DraftSheet.Picker>(restored.sheet)
      restored.dismiss()

      // Without an editor the plan itself is shown.
      (restored.sheet as? DraftSheet.Editor)?.let { assertEquals(planned, it.draft.toItem()) }
      assertEquals(planned, restored.store.item(DRAFT_LIFTS, DRAFT_SQUAT))
    }

  @Test
  fun `a draft is not written over an exercise that has moved to its position`() =
    runTest(dispatcher) {
      val killed = start()
      killed.openItem(DRAFT_SQUAT)
      killed.changeDose()
      val shorter = draftPlan.removeItem(DRAFT_LIFTS, DRAFT_SQUAT)
      killed.store.replacePlan(shorter)

      val restored = restart(killed)
      (restored.sheet as? DraftSheet.Editor)?.let { restored.save(it) }

      assertEquals(shorter, restored.store.plan)
    }

  @Test
  fun `the saved state of an older version opens the same sheets as today`() =
    runTest(dispatcher) {
      val editor = startWith("ITEM:$DRAFT_LIFTS:$DRAFT_SQUAT")
      assertEquals(squat(), editor.editor().draft.toItem())

      val timer = startWith("TIMER:$DRAFT_TABATA")
      assertEquals(draftPlan.blocks[DRAFT_TABATA].timer, timer.timer())

      val picker = startWith("PICKER:$DRAFT_LIFTS:$DRAFT_SQUAT")
      assertEquals("", picker.picker().query)
      assertEquals(true, picker.picker().fromEditor)

      val add = startWith("PICKER:$DRAFT_LIFTS:-1")
      assertEquals("", add.picker().query)
      assertEquals(false, add.picker().fromEditor)

      val technique = startWith("TECHNIQUE:$DRAFT_LIFTS:$DRAFT_SQUAT")
      assertIs<DraftSheet.Technique>(technique.sheet)
    }

  /** A crash of a restore fails the test: the test dispatcher reports what the screen throws. */
  @Test
  fun `a damaged saved state opens the sheet of the plan or no sheet`() =
    runTest(dispatcher) {
      val killed = start()
      killed.changeEverything()
      val item = killed.saved()
      val timerScreen = start()
      timerScreen.changeTimer()
      val timer = timerScreen.saved()

      listOf(item, timer).flatMap(::damaged).forEach { (name, handle) ->
        val restored = start(handle = handle)
        when (val sheet = restored.sheet) {
          is DraftSheet.Editor ->
            assertEquals(
              restored.store.item(sheet.block, sheet.item),
              sheet.draft.original,
              "the item of the editor after $name",
            )
          is DraftSheet.Timer -> assertEquals(DRAFT_TABATA, sheet.block, name)
          else -> Unit
        }
        assertEquals(draftPlan, restored.store.plan, name)
      }
    }

  @Test
  fun `a dismissed editor leaves no sheet and no values behind`() =
    runTest(dispatcher) {
      val killed = start()
      killed.openItem(DRAFT_SQUAT)
      killed.changeDose()
      killed.dismiss()
      killed.changeTimer()
      killed.dismiss()
      assertNull(killed.sheet, "setup: the editors are closed")

      val restored = restart(killed)

      assertNull(restored.sheet)
      restored.openItem(DRAFT_SQUAT)
      assertEquals(squat(), restored.editor().draft.toItem())
      restored.dismiss()
      restored.send(PreviewSheetEvent.OpenTimer(DRAFT_TABATA))
      assertEquals(draftPlan.blocks[DRAFT_TABATA].timer, restored.timer())
    }

  @Test
  fun `a saved editor leaves no sheet behind`() =
    runTest(dispatcher) {
      val killed = start()
      killed.openItem(DRAFT_SQUAT)
      val changed = killed.changeDose()
      killed.save(changed)

      val restored = restart(killed)

      assertNull(restored.sheet)
      restored.openItem(DRAFT_SQUAT)
      assertEquals(changed.draft.toItem(), restored.editor().draft.toItem())
    }

  @Test
  fun `the values survive a process that is killed before its restore has begun`() =
    runTest(dispatcher) {
      val killed = start()
      val changed = killed.changeEverything()

      // The second process is killed right after the screen was created.
      val second = PreviewDraftFlow(killed.store, killed.saved()) { advanceUntilIdle() }
      val restored = restart(second)

      assertEquals(changed, restored.editor())
    }

  @Test
  fun `the values survive a process that is killed during its restore`() =
    runTest(dispatcher) {
      val killed = start()
      val changed = killed.changeEverything()

      val second =
        PreviewDraftFlow(killed.store, killed.saved(), SilentDraftCatalog()) { advanceUntilIdle() }
      advanceUntilIdle()
      val restored = restart(second)

      assertEquals(changed, restored.editor())
    }

  @Test
  fun `two taps on Save after a restore store one edit`() =
    runTest(dispatcher) {
      val killed = start()
      killed.openItem(DRAFT_SQUAT)
      val changed = killed.changeDose()
      val restored = restart(killed)
      assertEquals(changed, restored.editor())

      val value = restored.editor().draft.toItem()
      restored.viewModel.saveItem(DRAFT_LIFTS, DRAFT_SQUAT, value)
      restored.viewModel.saveItem(DRAFT_LIFTS, DRAFT_SQUAT, value)
      advanceUntilIdle()

      assertEquals(1, restored.store.workouts.edits.size, "stored edits")
      assertEquals(changed.draft.toItem(), restored.store.item(DRAFT_LIFTS, DRAFT_SQUAT))
      assertNull(restored.sheet)
    }

  @Test
  fun `no sheet opens when the exercise was deleted`() =
    runTest(dispatcher) {
      val killed = start()
      killed.changeEverything()
      killed.store.replacePlan(draftPlan.removeItem(DRAFT_LIFTS, DRAFT_FULL))

      assertNull(restart(killed).sheet)
    }

  @Test
  fun `no sheet opens when the block was deleted`() =
    runTest(dispatcher) {
      val killed = start()
      killed.changeTimer()
      killed.store.replacePlan(draftPlan.copy(blocks = draftPlan.blocks.take(DRAFT_TABATA)))

      assertNull(restart(killed).sheet)
    }

  @Test
  fun `no sheet opens when the workout was deleted`() =
    runTest(dispatcher) {
      val killed = start()
      killed.changeEverything()
      killed.store.workouts.deleteWorkout()

      assertNull(restart(killed).sheet)
    }

  /** The restored editor shows the item of [plan], and Save cannot bring the old draft back. */
  private fun assertPlanWins(plan: WorkoutPlan) =
    runTest(dispatcher) {
      val planned = plan.blocks[DRAFT_LIFTS].items[DRAFT_SQUAT]
      val killed = start()
      killed.openItem(DRAFT_SQUAT)
      assertNotEquals(planned, killed.changeDose().draft.toItem(), "setup: the draft")
      killed.store.replacePlan(plan)

      val restored = restart(killed)

      assertEquals(planned, restored.editor().draft.toItem())
      restored.save(restored.editor())
      assertEquals(planned, restored.store.item(DRAFT_LIFTS, DRAFT_SQUAT))
    }

  private fun squat(): Item = draftPlan.blocks[DRAFT_LIFTS].items[DRAFT_SQUAT]

  private fun TestScope.start(handle: SavedStateHandle = SavedStateHandle()): PreviewDraftFlow {
    val flow = PreviewDraftFlow(savedState = handle) { advanceUntilIdle() }
    advanceUntilIdle()
    return flow
  }

  private fun TestScope.startWith(oldSheet: String): PreviewDraftFlow =
    start(SavedStateHandle(mapOf(OLD_SHEET_KEY to oldSheet)))

  /**
   * A new process with the same store. The saved state is read before the killed screen can see a
   * plan that was replaced just before: the plan has changed while the app was dead.
   */
  private fun TestScope.restart(killed: PreviewDraftFlow): PreviewDraftFlow {
    val flow = PreviewDraftFlow(killed.store, killed.saved()) { advanceUntilIdle() }
    advanceUntilIdle()
    return flow
  }

  private fun PreviewDraftFlow.timer(): TimerSpec = assertIs<DraftSheet.Timer>(sheet).draft.timer

  /** Changes all seven values of the editor and then the exercise. */
  private fun PreviewDraftFlow.changeEverything(): DraftSheet.Editor {
    openItem(DRAFT_FULL)
    val planned = editor().draft
    listOf(
        ItemEditEvent.SetsDelta(1),
        ItemEditEvent.RepsDelta(1),
        ItemEditEvent.KgText("42.5"),
        ItemEditEvent.CaloriesDelta(1),
        ItemEditEvent.DistanceDelta(10),
        ItemEditEvent.TimeDelta(15),
        ItemEditEvent.RestDelta(15),
      )
      .forEach { event ->
        val before = editor()
        change(event)
        assertNotEquals(before, editor(), "setup: $event changes nothing")
      }
    openPicker()
    pick(option(PickerExercise.ZercherLunge))
    assertNotEquals(planned.exerciseId, editor().draft.exerciseId, "setup: the exercise")
    return editor()
  }

  private fun PreviewDraftFlow.changeTimer(): TimerSpec {
    send(PreviewSheetEvent.OpenTimer(DRAFT_TABATA))
    val steps = mapOf(TimerField.WorkSec to 15, TimerField.RestSec to 15, TimerField.Rounds to 1)
    steps.forEach { (field, delta) ->
      val before = timer()
      send(PreviewSheetEvent.TimerEdit(TimerEditEvent.Field(field, delta)))
      assertNotEquals(before, timer(), "setup: $field does not change")
    }
    return timer()
  }

  /** Every saved value in turn is lost, cut, emptied or replaced by nonsense. */
  private fun damaged(saved: SavedStateHandle): List<Pair<String, SavedStateHandle>> {
    val values = saved.keys().associateWith { saved.get<Any>(it) }
    return values.flatMap { (key, value) ->
      val lost = "$key lost" to values - key
      val texts = (value as? String)?.let { broken(it) }.orEmpty()
      val changed = texts.map { text ->
        "$key = $text" to values + (key to text)
      }
      (changed + lost).map { (name, state) -> name to SavedStateHandle(state) }
    }
  }

  private fun broken(value: String): List<String> =
    listOf(
        "",
        ":",
        "{",
        "null",
        "ITEM",
        "ITEM:x:y",
        "ITEM:-1:-1",
        "ITEM:99999999999:0",
        "TIMER:-1",
        "PICKER:$DRAFT_LIFTS:99",
        "UNKNOWN:0:0",
        value.take(value.length / 2),
        value.dropLast(1),
        value + value,
        value.replace(Regex("\\d"), "9"),
        value.replace(Regex("\\d"), "x"),
      )
      .filter { it != value }
}

/** A catalog that has not answered yet. */
private class SilentDraftCatalog(base: CatalogRepository = PickerCatalog(TextLanguage.EN)) :
  CatalogRepository by base {
  override fun observeAll(): Flow<List<Exercise>> = flow { awaitCancellation() }
}
