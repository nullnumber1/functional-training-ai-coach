package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The dialog must not clip or reshuffle its slots at the largest supported font scale in ru. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
class SpeechModelDownloadDialogTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `russian double font keeps title text and both buttons in their dialog slots`() {
    compose.setContent { AppTheme { SpeechModelDownloadDialog(ARCHIVE_BYTES, {}, {}) } }
    compose.waitForIdle()

    val dialog = node(SpeechModelDownloadTags.DIALOG).boundsInRoot
    val parts =
      listOf(
        "title" to node(SpeechModelDownloadTags.TITLE),
        "text" to node(SpeechModelDownloadTags.TEXT),
        "confirm" to node(SpeechModelDownloadTags.CONFIRM),
        "dismiss" to node(SpeechModelDownloadTags.DISMISS),
      )
    parts.forEach { (name, part) ->
      val layout = textLayout(part)
      assertNotNull("$name has no text layout", layout)
      val measured = checkNotNull(layout)
      assertFalse("$name overflows vertically", measured.didOverflowHeight)
      val bounds = part.boundsInRoot
      assertTrue("$name is clipped horizontally: $bounds", bounds.left >= dialog.left)
      assertTrue("$name is clipped horizontally: $bounds", bounds.right <= dialog.right)
      assertTrue("$name is clipped vertically: $bounds", bounds.top >= dialog.top)
      assertTrue("$name is clipped vertically: $bounds", bounds.bottom <= dialog.bottom)
      if (name in setOf("title", "text")) {
        assertFalse("$name has visual overflow", measured.hasVisualOverflow)
      } else {
        // A TextButton measures its one-line label at the intrinsic width, so hasVisualOverflow
        // is set even when nothing is clipped (EditSheetsScreenshotTest, #473). The intrinsic
        // width against the laid-out width is the reliable clipping check for slot buttons.
        assertEquals("$name wraps", 1, measured.lineCount)
        assertTrue(
          "$name is wider than its layout: " +
            "${measured.multiParagraph.intrinsics.maxIntrinsicWidth} in ${measured.size}",
          measured.multiParagraph.intrinsics.maxIntrinsicWidth <= measured.size.width + 0.5f,
        )
      }
    }
    val confirm = parts.first { it.first == "confirm" }.second
    val dismiss = parts.first { it.first == "dismiss" }.second
    assertEquals(
      "the buttons are not in the same AlertDialog slot",
      confirm.parent?.id,
      dismiss.parent?.id,
    )
    val confirmBounds = confirm.boundsInRoot
    val dismissBounds = dismiss.boundsInRoot
    assertTrue(
      "the buttons overlap: $confirmBounds and $dismissBounds",
      confirmBounds.right <= dismissBounds.left || dismissBounds.right <= confirmBounds.left,
    )
    assertEquals("the confirm button shows the wrong label", "Скачать", confirm.children.text())
    assertEquals("the dismiss button shows the wrong label", "Отмена", dismiss.children.text())
  }

  private fun node(tag: String): SemanticsNode =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

  private fun textLayout(node: SemanticsNode): TextLayoutResult? =
    (listOf(node) + node.children).firstNotNullOfOrNull { part ->
      if (SemanticsActions.GetTextLayoutResult !in part.config) return@firstNotNullOfOrNull null
      val action = part.config[SemanticsActions.GetTextLayoutResult]
      val results = mutableListOf<TextLayoutResult>()
      if (checkNotNull(action.action)(results)) results.singleOrNull() else null
    }

  private fun Iterable<SemanticsNode>.text(): String? = mapNotNull { part ->
    if (SemanticsProperties.Text !in part.config) null
    else part.config[SemanticsProperties.Text].joinToString("") { it.text }
  }
    .firstOrNull()

  private companion object {
    const val ARCHIVE_BYTES = 247_400_177L
  }
}
