package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeBottom
import com.nullnumber1.aifit.core.ui.component.ScrollEdgeFadeTop
import com.nullnumber1.aifit.core.ui.theme.AppTheme

private val rounding = 1.dp

/**
 * Fails unless the whole line with the cursor of [field] is visible in [viewport] and clear of the
 * scroll-edge fades that are drawn right now. [textTop] is the distance from the top of the field
 * to its text.
 */
fun ComposeTestRule.assertCursorLineClearOfFades(
  field: SemanticsNodeInteraction,
  viewport: SemanticsNodeInteraction,
  textTop: Dp = 0.dp,
) {
  waitForIdle()
  val node = field.fetchSemanticsNode()
  val layouts = mutableListOf<TextLayoutResult>()
  val laidOut = node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
  check(laidOut == true) { "The text of the field is not laid out" }
  val offset = node.config[SemanticsProperties.TextSelectionRange].start
  val cursor = layouts.single().getCursorRect(offset)
  val scroll = viewport.fetchSemanticsNode()
  with(density) {
    val top = node.positionInRoot.y + textTop.toPx() + cursor.top
    val bottom = top + cursor.height
    val fade = AppTheme.spacing.xl.toPx()
    val topFade = if (scroll.config.getOrNull(ScrollEdgeFadeTop) == true) fade else 0f
    val bottomFade = if (scroll.config.getOrNull(ScrollEdgeFadeBottom) == true) fade else 0f
    val clearTop = scroll.boundsInRoot.top + topFade - rounding.toPx()
    val clearBottom = scroll.boundsInRoot.bottom - bottomFade + rounding.toPx()
    check(top >= clearTop && bottom <= clearBottom) {
      "The line with the cursor at $offset is at $top..$bottom, not inside $clearTop..$clearBottom"
    }
  }
}
