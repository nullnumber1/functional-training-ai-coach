package com.nullnumber1.aifit.features.workout.acceptance

import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.text.AnnotatedString
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

private const val DRAFT_NAME_TAG = "item_exercise_name"
private const val DRAFT_PICKER_TITLE = "Choose exercise"
private const val DRAFT_KG_LABEL = "Weight (kg)"

/**
 * Acceptance tests of #698, part 1, on the shown screen: the ways to dismiss the picker are used as
 * the user does it. Both screens run all the tests of this class.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
abstract class ExerciseDraftPickerScreenRules {
  @get:Rule val compose = createComposeRule()

  protected var leftScreen = 0

  internal abstract val flow: DraftFlow

  /** Shows the connected screen of [flow]; its Back is counted in [leftScreen]. */
  internal abstract fun show()

  @Test
  fun `the Back button returns from the picker to the changed editor`() = assertReturnsAfter {
    pressBack()
  }

  @Test
  fun `the back gesture returns from the picker to the changed editor`() = assertReturnsAfter {
    compose.runOnUiThread {
      with(backDispatcher()) {
        dispatchOnBackStarted(backEvent(0f))
        dispatchOnBackProgressed(backEvent(0.5f))
        onBackPressed()
      }
    }
  }

  @Test
  fun `a swipe down returns from the picker to the changed editor`() = assertReturnsAfter {
    compose.onNodeWithText(DRAFT_PICKER_TITLE).performTouchInput {
      swipe(start = center, end = center + Offset(0f, 2_000f), durationMillis = 200)
    }
  }

  @Test
  fun `a tap outside returns from the picker to the changed editor`() = assertReturnsAfter {
    compose.onNode(isRoot() and hasAnyDescendant(hasText(DRAFT_PICKER_TITLE))).performTouchInput {
      click(Offset(centerX, 20f))
    }
  }

  @Test
  fun `two Back presses close the picker and the editor and leave the screen`() {
    openChangedPicker()

    pressBack()
    compose.onNodeWithTag(DRAFT_NAME_TAG, useUnmergedTree = true).assertIsDisplayed()
    pressBack()

    assertPlanIsShown()
  }

  @Test
  fun `two Back presses in one frame do not leave the screen`() {
    openChangedPicker()

    compose.runOnUiThread {
      with(backDispatcher()) {
        onBackPressed()
        onBackPressed()
      }
    }
    compose.waitForIdle()
    assertPickers(0)
    if (flow.sheet != null) pressBack()

    assertPlanIsShown()
  }

  @Test
  fun `Back in the picker of Add exercise returns to the plan`() {
    show()
    flow.openAdd(DRAFT_LIFTS)
    compose.waitForIdle()
    assertPickers(1)

    pressBack()

    assertPlanIsShown()
  }

  private fun assertReturnsAfter(dismissPicker: () -> Unit) {
    val changed = openChangedPicker()

    dismissPicker()
    compose.waitForIdle()

    assertPickers(0)
    assertEquals(changed, flow.sheet)
    compose
      .onNodeWithTag(DRAFT_NAME_TAG, useUnmergedTree = true)
      .assertIsDisplayed()
      .assertTextEquals(PickerExercise.BackSquat.english)
    compose
      .onNode(hasText(DRAFT_KG_LABEL) and hasSetTextAction())
      .assert(
        SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("62.5")),
      )
    assertEquals(0, leftScreen, "Back of the screen itself")
  }

  private fun openChangedPicker(): DraftSheet.Editor {
    show()
    flow.openItem(DRAFT_SQUAT)
    val changed = flow.changeDose()
    flow.openPicker()
    compose.waitForIdle()
    assertPickers(1)
    return changed
  }

  private fun assertPlanIsShown() {
    assertPickers(0)
    compose.onAllNodesWithTag(DRAFT_NAME_TAG, useUnmergedTree = true).assertCountEquals(0)
    assertNull(flow.sheet)
    assertTrue(flow.planIsShown, "the plan or the Adjust sheet is shown")
    assertEquals(0, leftScreen, "Back of the screen itself")
    assertEquals(0, flow.store.workouts.edits.size, "stored edits")
  }

  private fun assertPickers(count: Int) {
    compose.onAllNodesWithText(DRAFT_PICKER_TITLE).assertCountEquals(count)
  }

  private fun pressBack() {
    compose.runOnUiThread { backDispatcher().onBackPressed() }
    compose.waitForIdle()
  }

  /** The dialog window of a sheet owns its back dispatcher. */
  private fun backDispatcher(): OnBackPressedDispatcher {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "setup: no sheet is shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "setup: the sheet has no back dispatcher"
      }
    return owner.onBackPressedDispatcher
  }

  private fun backEvent(progress: Float): BackEventCompat =
    BackEventCompat(
      touchX = 0f,
      touchY = 0f,
      progress = progress,
      swipeEdge = BackEventCompat.EDGE_LEFT,
    )

  protected fun setScreen(content: @Composable () -> Unit) {
    compose.setContent { AppTheme { Surface { content() } } }
    compose.waitForIdle()
  }
}

class ExerciseDraftPreviewPickerScreenAcceptanceTest : ExerciseDraftPickerScreenRules() {
  private val preview by lazy { PreviewDraftFlow { compose.waitForIdle() } }

  override val flow: DraftFlow
    get() = preview

  override fun show() = setScreen {
    WorkoutPreviewRoute(preview.viewModel, onBack = { leftScreen++ }, onOpenRun = {})
  }

  /** #698, part 2, criterion 4, as the user sees it after process death. */
  @Test
  fun `a cleared weight is shown as an empty field after process death`() {
    val killed = PreviewDraftFlow { compose.waitForIdle() }
    compose.waitForIdle()
    killed.openItem(DRAFT_SQUAT)
    killed.change(ItemEditEvent.KgText(""))
    assertNull(killed.editor().draft.kg, "setup: the weight is cleared")

    val restored = PreviewDraftFlow(killed.store, killed.saved()) { compose.waitForIdle() }
    setScreen {
      WorkoutPreviewRoute(restored.viewModel, onBack = { leftScreen++ }, onOpenRun = {})
    }

    compose
      .onNode(hasText(DRAFT_KG_LABEL) and hasSetTextAction())
      .assert(SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString("")))
  }
}

class ExerciseDraftRunPickerScreenAcceptanceTest : ExerciseDraftPickerScreenRules() {
  private val run by lazy { RunDraftFlow { compose.waitForIdle() } }

  override val flow: DraftFlow
    get() = run

  override fun show() = setScreen {
    WorkoutRunRoute(run.viewModel, onOpenSummary = {}, onBack = { leftScreen++ })
  }
}
