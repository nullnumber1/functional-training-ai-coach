package com.nullnumber1.aifit.features.workout.acceptance

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #698, part 1, on the state of a screen: a dismissed exercise picker returns
 * to the editor it was opened from, with everything entered there. Both screens keep the same
 * rules, so each of them runs all the tests of this class.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
abstract class ExerciseDraftPickerBackRules {
  protected val dispatcher = StandardTestDispatcher()

  internal abstract fun flow(settle: () -> Unit): DraftFlow

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `Back in the picker returns to the changed values and the old exercise`() = onScreen {
    openItem(DRAFT_SQUAT)
    val changed = changeDose()

    openPicker()
    assertIs<DraftSheet.Picker>(sheet)
    dismiss()

    assertEquals(changed, editor())
    assertEquals(PickerExercise.BackSquat.id, editor().draft.exerciseId)
    assertEquals(0, store.workouts.edits.size, "stored edits")
  }

  @Test
  fun `a second Back closes the editor without storing anything`() = onScreen {
    openItem(DRAFT_SQUAT)
    val changed = changeDose()
    openPicker()
    dismiss()
    assertEquals(changed, editor())

    dismiss()

    assertNull(sheet)
    assertTrue(planIsShown, "the plan or the Adjust sheet is shown")
    assertEquals(draftPlan, store.plan)
    assertEquals(0, store.workouts.edits.size, "stored edits")
  }

  @Test
  fun `the values can be saved after Back in the picker`() = onScreen {
    openItem(DRAFT_SQUAT)
    val changed = changeDose()
    openPicker()
    dismiss()

    save(editor())

    assertEquals(changed.draft.toItem(), store.item(DRAFT_LIFTS, DRAFT_SQUAT))
    assertEquals(1, store.workouts.edits.size, "stored edits")
  }

  @Test
  fun `choosing an exercise returns to the changed values with the new exercise`() = onScreen {
    openItem(DRAFT_SQUAT)
    val changed = changeDose()
    openPicker()

    pick(option(PickerExercise.ZercherLunge))

    val draft = editor().draft
    assertEquals(PickerExercise.ZercherLunge.id, draft.exerciseId)
    assertEquals(PickerExercise.ZercherLunge.english, draft.exerciseName)
    assertEquals(changed.draft.sets, draft.sets)
    assertEquals(changed.draft.kg, draft.kg)
    assertEquals(changed.draft.restSec, draft.restSec)
  }

  @Test
  fun `Back in a second picker keeps the exercise chosen in the first one`() = onScreen {
    openItem(DRAFT_SQUAT)
    changeDose()
    openPicker()
    pick(option(PickerExercise.ZercherLunge))
    val changed = editor()

    openPicker()
    dismiss()

    assertEquals(changed, editor())
  }

  @Test
  fun `Add exercise and Back return to the plan`() = onScreen {
    openAdd(DRAFT_LIFTS)
    search("pull")
    assertEquals(false, picker().fromEditor)

    dismiss()

    assertNull(sheet)
    assertTrue(planIsShown, "the plan or the Adjust sheet is shown")
    assertEquals(draftPlan, store.plan)
  }

  @Test
  fun `Back from the technique of a row leads to the search and then to the editor`() = onScreen {
    openItem(DRAFT_SQUAT)
    val changed = changeDose()
    openPicker()
    search("pull")
    val picker = picker()
    openTechnique(option(PickerExercise.PullUp))
    assertIs<DraftSheet.Technique>(sheet)

    dismiss()
    assertEquals(picker, picker())
    dismiss()

    assertEquals(changed, editor())
  }

  @Test
  fun `the picker opened again after Back has an empty search and the draft stays`() = onScreen {
    openItem(DRAFT_SQUAT)
    val changed = changeDose()
    openPicker()
    search("pull")
    dismiss()
    assertEquals(changed, editor())

    openPicker()
    assertEquals("", picker().query)
    dismiss()

    assertEquals(changed, editor())
  }

  @Test
  fun `Back closes the picker without an editor when the exercise is gone`() = onScreen {
    openItem(DRAFT_FULL)
    change(ItemEditEvent.SetsDelta(1))
    openPicker()
    assertIs<DraftSheet.Picker>(sheet)

    store.replacePlan(draftPlan.removeItem(DRAFT_LIFTS, DRAFT_FULL))
    settled()
    dismiss()

    assertNull(sheet)
    assertTrue(planIsShown, "the plan or the Adjust sheet is shown")
    assertEquals(0, store.workouts.edits.size, "stored edits")
  }

  @Test
  fun `Back closes the picker without an editor when the block is gone`() = onScreen {
    openItem(0, DRAFT_TABATA)
    change(ItemEditEvent.SetsDelta(1))
    openPicker()
    assertIs<DraftSheet.Picker>(sheet)

    store.replacePlan(draftPlan.copy(blocks = draftPlan.blocks.take(DRAFT_TABATA)))
    settled()
    dismiss()

    assertNull(sheet)
    assertTrue(planIsShown, "the plan or the Adjust sheet is shown")
    assertEquals(0, store.workouts.edits.size, "stored edits")
  }

  private var settled: () -> Unit = {}

  internal fun onScreen(test: DraftFlow.() -> Unit) =
    runTest(dispatcher) {
      settled = { advanceUntilIdle() }
      val flow = flow(settled)
      advanceUntilIdle()
      flow.test()
    }
}

class ExerciseDraftPreviewPickerBackAcceptanceTest : ExerciseDraftPickerBackRules() {
  override fun flow(settle: () -> Unit): DraftFlow = PreviewDraftFlow(settle = settle)
}

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseDraftRunPickerBackAcceptanceTest : ExerciseDraftPickerBackRules() {
  override fun flow(settle: () -> Unit): DraftFlow = RunDraftFlow(settle = settle)

  /** The rule of #685: the draft belongs to its exercise and not to the number of the row. */
  @Test
  fun `a draft kept over a shorter plan never lands on another exercise`() = onScreen {
    openItem(DRAFT_PULL_UP)
    change(ItemEditEvent.SetsDelta(1))
    val edited = editor().draft.toItem()
    assertNotEquals(edited, store.item(DRAFT_LIFTS, DRAFT_PULL_UP), "setup: the draft")
    openPicker()
    store.replacePlan(draftPlan.removeItem(DRAFT_LIFTS, DRAFT_SQUAT))

    dismiss()
    (sheet as? DraftSheet.Editor)?.let { save(it) }

    val stored = store.plan.blocks[DRAFT_LIFTS].items
    val planned = draftPlan.blocks[DRAFT_LIFTS].items
    assertEquals(2, stored.size)
    assertTrue(stored[0] == edited || stored[0] == planned[DRAFT_PULL_UP], "${stored[0]}")
    assertEquals(planned[DRAFT_FULL], stored[1])
  }

  @Test
  fun `process death with the picker open leaves the run without a sheet`() =
    runTest(dispatcher) {
      val killed = RunDraftFlow { advanceUntilIdle() }
      advanceUntilIdle()
      killed.openItem(DRAFT_SQUAT)
      killed.changeDose()
      killed.openPicker()
      assertIs<DraftSheet.Picker>(killed.sheet)

      val restored = RunDraftFlow(killed.store, killed.saved()) { advanceUntilIdle() }
      advanceUntilIdle()
      assertNull(restored.sheet)
      restored.dismiss()

      assertNull(restored.sheet)
      assertEquals(draftPlan, restored.store.plan)
      restored.openItem(DRAFT_SQUAT)
      assertEquals(
        draftPlan.blocks[DRAFT_LIFTS].items[DRAFT_SQUAT],
        restored.editor().draft.toItem(),
      )
    }
}
