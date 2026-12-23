package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import com.nullnumber1.aifit.core.ui.component.EmptyStateTags
import org.junit.Assert.assertTrue

/** Asserts that the empty state on screen shows its icon and keeps every word on one line. */
fun ComposeTestRule.assertEmptyStateIcon() {
  waitForIdle()
  onNodeWithTag(EmptyStateTags.ROOT).assertIsDisplayed()
  onNodeWithTag(EmptyStateTags.ICON, useUnmergedTree = true).assertIsDisplayed()
  assertNoMidWordLineBreaks()
}

/**
 * Scrolls the empty state to its end and asserts that the last line of [body] is inside its
 * viewport (1 px tolerance). Leaves the state scrolled, so take a golden before the call.
 */
fun ComposeTestRule.assertEmptyStateScrollsToEnd(body: String) {
  waitForIdle()
  val state = onNodeWithTag(EmptyStateTags.ROOT)
  val range =
    state.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].maxValue()
  if (range > 0f) {
    state.performSemanticsAction(SemanticsActions.ScrollBy) { check(it(0f, range)) }
    waitForIdle()
  }
  val viewport = state.fetchSemanticsNode().boundsInRoot
  val text = onNodeWithText(body, useUnmergedTree = true).fetchSemanticsNode()
  val bottom = text.positionInRoot.y + text.size.height
  assertTrue(
    "the text ends at $bottom px, below the viewport that ends at ${viewport.bottom} px",
    bottom <= viewport.bottom + 1f,
  )
}
