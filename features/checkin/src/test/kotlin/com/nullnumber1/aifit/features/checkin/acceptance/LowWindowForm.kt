package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.features.checkin.R
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val FRAMES_AFTER_KEYBOARD = 30

/** Finds the note and Generate of the check-in and judges what of them is on the screen. */
internal class LowWindowForm(private val compose: ComposeContentTestRule) {
  private var keyboardPx by mutableStateOf(0)

  val note: SemanticsNodeInteraction
    get() = compose.onNode(hasSetTextAction())

  val generate: SemanticsNodeInteraction
    get() = compose.onNode(hasText(text(R.string.checkin_generate)) and hasClickAction())

  val noteText: String
    get() = noteNode().config[SemanticsProperties.EditableText].text

  val cursor: TextRange?
    get() = noteNode().config.getOrNull(SemanticsProperties.TextSelectionRange)

  /** The keyboard is an inset of the window, as the edge-to-edge app receives it. */
  fun setContent(content: @Composable () -> Unit) {
    compose.setContent {
      val insets =
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, keyboardPx))
          .setVisible(WindowInsetsCompat.Type.ime(), keyboardPx > 0)
          .build()
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) { content() }
    }
  }

  fun showKeyboard(heightDp: Int) {
    compose.runOnIdle { keyboardPx = px(heightDp) }
    repeat(FRAMES_AFTER_KEYBOARD) { compose.mainClock.advanceTimeByFrame() }
    compose.waitForIdle()
  }

  fun hideKeyboard() = showKeyboard(0)

  /** A tap on the note opens the keyboard. */
  fun tapNote(keyboardDp: Int) {
    note.performScrollTo().performClick()
    compose.waitForIdle()
    showKeyboard(keyboardDp)
    note.assertIsFocused()
  }

  fun assertNoteFullyVisible() {
    val node = noteNode()
    assertWhole(node, "the note field")
    assertClearOfButton(node.boundsInRoot)
  }

  /**
   * The line with the cursor, for a field that is higher than the space left by the keyboard. The
   * padding of the field is 16 dp, and half of the label, up to 16 dp, is above it.
   */
  fun assertCursorLineVisible() {
    val node = noteNode()
    val layouts = mutableListOf<TextLayoutResult>()
    val laidOut = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
    assertEquals(true, laidOut, "setup: the text of the note is laid out")
    val offset = checkNotNull(cursor) { "setup: the note has no cursor" }.end
    val line = layouts.single().getCursorRect(offset)
    val top = node.positionInRoot.y + line.top + px(16)
    val bottom = node.positionInRoot.y + line.bottom + px(32)
    val visible = node.boundsInRoot
    assertTrue(
      top >= visible.top && bottom <= visible.bottom && bottom <= keyboardTop(),
      "the cursor line $top..$bottom is cut: $visible, the keyboard is at ${keyboardTop()}",
    )
    assertClearOfButton(visible)
  }

  /** At the start of the form Generate is not on the screen; it follows the note. */
  fun assertGenerateScrolls() {
    compose.onNodeWithText(text(R.string.checkin_title)).performScrollTo().assertIsDisplayed()
    compose.waitForIdle()
    generate.assertIsNotDisplayed()
    generate.performScrollTo()
    compose.waitForIdle()
    val button = generate.fetchSemanticsNode()
    assertWhole(button, "Generate")
    assertTrue(
      noteNode().positionInRoot.y + noteNode().size.height <= button.positionInRoot.y,
      "Generate is not below the note",
    )
  }

  /** Generate does not move when the form is scrolled from its start to its end. */
  fun assertGeneratePinned() {
    compose.onNodeWithText(text(R.string.checkin_title)).performScrollTo()
    compose.waitForIdle()
    val before = generate.assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    note.performScrollTo()
    compose.waitForIdle()
    assertEquals(before, generate.assertIsDisplayed().fetchSemanticsNode().boundsInRoot)
  }

  fun assertWhole(node: SemanticsNode, what: String) {
    val bounds = node.boundsInRoot
    assertTrue(
      bounds.height >= node.size.height - 1f && bounds.width >= node.size.width - 1f,
      "$what is cut: $bounds of ${node.size}",
    )
    assertTrue(bounds.bottom <= keyboardTop() + 1f, "$what is under the keyboard: $bounds")
  }

  fun text(id: Int): String = ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun assertClearOfButton(field: Rect) {
    val button = generate.fetchSemanticsNode().boundsInRoot
    val covered = !button.isEmpty && button.overlaps(field)
    assertTrue(!covered, "Generate $button covers the note $field")
  }

  private fun noteNode(): SemanticsNode = note.fetchSemanticsNode()

  private fun keyboardTop(): Float =
    compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().size.height.toFloat() - keyboardPx

  private fun px(dp: Int): Int = with(compose.density) { dp.dp.roundToPx() }
}
