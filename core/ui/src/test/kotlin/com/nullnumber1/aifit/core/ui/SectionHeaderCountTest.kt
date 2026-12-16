package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.SectionHeader
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The count of a section title stays with the end of its last line at accessibility font sizes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
class SectionHeaderCountTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `wrapped title keeps the count beside the last line`() {
    assertCountBesideLastLine("Изображения техники", 1, wrapped = true)
  }

  @Test
  fun `long last line keeps the count inside the header`() {
    assertCountBesideLastLine("Сила Блоки Все упражнения техники", 12, wrapped = true)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 1f)
  fun `one line title keeps the count right after the text`() {
    assertCountBesideLastLine("Blocks", 1, wrapped = false)
  }

  /** The gap and the vertical centre are measured against the last line of the title itself. */
  private fun assertCountBesideLastLine(title: String, count: Int, wrapped: Boolean) {
    setHeader(title, count)
    val layout = textLayout(title)
    val lastLine = layout.lineCount - 1
    assertEquals(
      "title wrap: expected wrapped=$wrapped, got ${layout.lineCount} line(s)",
      wrapped,
      lastLine > 0,
    )

    val titleNode = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
    val badge = badgeBounds(count.toString())
    val lastLineRight = titleNode.boundsInRoot.left + layout.getLineRight(lastLine)
    val gapPx = badge.left - lastLineRight
    val gapTarget = with(compose.density) { AppTheme.spacing.s.toPx() }
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      "count is $gapPx px from the last line, expected $gapTarget: badge=$badge, line right=$lastLineRight",
      gapPx >= gapTarget - tolerance && gapPx <= gapTarget + tolerance,
    )

    val lineTop = titleNode.boundsInRoot.top + layout.getLineTop(lastLine)
    val lineBottom = titleNode.boundsInRoot.top + layout.getLineBottom(lastLine)
    val badgeCenterY = (badge.top + badge.bottom) / 2f
    assertTrue(
      "count is not on the last line: badge=$badge, line=$lineTop..$lineBottom",
      badgeCenterY >= lineTop - tolerance && badgeCenterY <= lineBottom + tolerance,
    )

    val headerRight =
      compose.onRoot().fetchSemanticsNode().size.width -
        with(compose.density) { AppTheme.spacing.l.toPx() }
    assertTrue(
      "count reaches past the header: badge=$badge, header right=$headerRight",
      badge.right <= headerRight + tolerance,
    )

    for (line in 0 until lastLine) {
      val breakIndex = layout.getLineEnd(line, visibleEnd = true)
      assertEquals("title breaks inside a word on line $line", ' ', title[breakIndex])
    }
  }

  private fun setHeader(title: String, count: Int) {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxWidth().padding(horizontal = AppTheme.spacing.l)) {
          SectionHeader(title, count = count)
        }
      }
    }
    compose.waitForIdle()
  }

  /**
   * CountBadge pads its text by `spacing.s` horizontally and `spacing.xxs` vertically. Mirror that
   * padding to recover the chip's own bounds; keep these in sync with CountBadge.
   */
  private fun badgeBounds(countText: String): Rect {
    val text =
      compose.onNodeWithText(countText, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val horizontal = with(compose.density) { AppTheme.spacing.s.toPx() }
    val vertical = with(compose.density) { AppTheme.spacing.xxs.toPx() }
    return Rect(
      left = text.left - horizontal,
      top = text.top - vertical,
      right = text.right + horizontal,
      bottom = text.bottom + vertical,
    )
  }

  private fun textLayout(label: String): TextLayoutResult {
    val node = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val action = checkNotNull(node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action)
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue("no layout for $label", action(layouts))
    return layouts.first()
  }
}
