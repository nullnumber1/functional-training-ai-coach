package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.ReviewEditorBody
import com.nullnumber1.aifit.features.summary.ReviewEditorSheet
import com.nullnumber1.aifit.features.summary.ReviewEditors
import com.nullnumber1.aifit.features.summary.ReviewRow
import com.nullnumber1.aifit.features.summary.ReviewTitle
import com.nullnumber1.aifit.features.summary.ReviewValues
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * Acceptance tests of #697, part 1: Save of the review editor looks like the other primary actions
 * and stays above the keyboard. The shape of the icon is checked by the goldens.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi")
class ReviewEditorSaveAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val screen by lazy { ReviewOnScreen(compose) }

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `enabled Save is as high as a primary action`() {
    showBody(filled)

    assertPrimaryHeight(save().assertIsEnabled())
  }

  @Test
  fun `disabled Save is as high as a primary action`() {
    showBody(empty)

    assertPrimaryHeight(save().assertIsNotEnabled())
  }

  @Test
  fun `enabled Save has an icon before its label`() {
    showBody(filled)

    assertIconBeforeLabel(save().assertIsEnabled(), "Save")
  }

  @Test
  fun `disabled Save has an icon before its label`() {
    showBody(empty)

    assertIconBeforeLabel(save().assertIsNotEnabled(), "Save")
  }

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `Russian Save at double font size has the height and the icon`() {
    showBody(filled)

    assertPrimaryHeight(save().assertIsEnabled())
    assertIconBeforeLabel(save(), "Сохранить")
  }

  @Test
  fun `the first field and Save stay above the keyboard`() = assertAboveKeyboard(ReviewEditors.KG)

  @Test
  fun `the last field and Save stay above the keyboard`() = assertAboveKeyboard(ReviewEditors.TIME)

  @Test
  @Config(qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `the last field and Save stay above the keyboard at double font size`() =
    assertAboveKeyboard(ReviewEditors.TIME)

  @Test
  fun `Back from a changed value leaves the stored one`() {
    val debrief = EditorDebrief(appScope).also(screen::open)
    screen.openEditor(PLANNED_RUN_ROW)
    screen.type(ReviewEditors.DISTANCE, "2500")

    screen.leaveEditor()

    val run = screen.save(debrief).setLogs.single { it.blockIndex == 1 }
    assertEquals(2_000.0, run.distanceM)
  }

  @Test
  fun `two taps on Save close the editor and store one edit`() {
    val debrief = EditorDebrief(appScope).also(screen::open)
    screen.openEditor(PLANNED_RUN_ROW)
    screen.type(ReviewEditors.DISTANCE, "2500")

    screen.tapTwice(ReviewEditors.SAVE)

    screen.assertEditors(0)
    val runs = screen.save(debrief).setLogs.filter { it.blockIndex == 1 }
    assertEquals(listOf<Double?>(2_500.0), runs.map { it.distanceM })
  }

  private fun showBody(row: ReviewRow) {
    compose.setContent { AppTheme { Surface { ReviewEditorBody(row, onSave = {}) } } }
    compose.waitForIdle()
  }

  private fun save(): SemanticsNodeInteraction = compose.onNodeWithTag(ReviewEditors.SAVE)

  private fun assertPrimaryHeight(button: SemanticsNodeInteraction) {
    val height = with(compose.density) { button.fetchSemanticsNode().size.height.toDp() }
    // Half a dp covers the rounding to whole pixels.
    assertTrue(height >= PRIMARY_ACTION - 0.5.dp, "Save is $height high")
  }

  /**
   * The content of the button is centered, so a label alone sits in the middle and an icon before
   * it moves it by half of the icon and the gap.
   */
  private fun assertIconBeforeLabel(button: SemanticsNodeInteraction, label: String) {
    val middle = button.fetchSemanticsNode().boundsInRoot.center.x
    val text =
      compose
        .onNode(
          hasText(label) and hasAnyAncestor(hasTestTag(ReviewEditors.SAVE)),
          useUnmergedTree = true,
        )
        .fetchSemanticsNode()
    val shift = with(compose.density) { (text.boundsInRoot.center.x - middle).toDp() }
    assertTrue(shift >= MIN_SHIFT, "the label is $shift right of the middle: no icon before it")
  }

  private fun assertAboveKeyboard(field: String) {
    openSheet()
    compose.onNodeWithTag(field).performClick()
    settle()
    compose.onNodeWithTag(field).assertIsFocused()
    val imePx = with(compose.density) { IME_HEIGHT.roundToPx() }
    val windowBottom =
      compose.onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
    val keyboardTop = windowBottom - imePx
    val before = save().fetchSemanticsNode().boundsInRoot
    assertTrue(before.bottom > keyboardTop, "setup: Save is not under the keyboard: $before")

    showKeyboard(imePx)

    assertClear(field, keyboardTop)
    assertClear(ReviewEditors.SAVE, keyboardTop)
  }

  /** The whole node is in the viewport and ends above the keyboard. */
  private fun assertClear(tag: String, keyboardTop: Float) {
    val node: SemanticsNode = compose.onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode()
    val bounds = node.boundsInRoot
    assertTrue(bounds.bottom <= keyboardTop, "$tag is under the keyboard: $bounds, $keyboardTop")
    assertTrue(bounds.height >= node.size.height - 1f, "$tag is cut: $bounds of ${node.size}")
  }

  private fun openSheet() {
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme { Surface { ReviewEditorSheet(filled, onSave = {}, onDismiss = {}) } }
    }
    settle()
  }

  /** Robolectric has no keyboard of its own, so it is an inset of the sheet window. */
  private fun showKeyboard(imePx: Int) {
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, imePx))
        .setVisible(WindowInsetsCompat.Type.ime(), true)
        .build()
    compose.runOnIdle {
      val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "setup: no sheet is shown" }
      val window = checkNotNull(dialog.window) { "setup: the sheet has no window" }
      ViewCompat.dispatchApplyWindowInsets(window.decorView, insets)
    }
    settle()
  }

  private fun settle() {
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(SETTLE_MS)
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
  }

  private companion object {
    val PRIMARY_ACTION = 64.dp

    /** Less than half of the smallest button icon with its gap. */
    val MIN_SHIFT = 8.dp

    val IME_HEIGHT = 320.dp
    const val SETTLE_MS = 2_000L

    /** Three fields, the tallest form of the editor. */
    val filled =
      ReviewRow(
        key = "s:0:0:0",
        title = ReviewTitle.Text("Back squat"),
        plan = ReviewValues(kg = 60.0, reps = 8, timeSec = 45),
        actual = ReviewValues(kg = 62.5, reps = 6, timeSec = 40),
      )

    val empty = filled.copy(actual = null)
  }
}
