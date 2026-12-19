package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.roundToInt
import org.junit.Assert.assertTrue

/**
 * Renders [content] with a navigation bar of [navBarDp] and the app theme, so a modal sheet test
 * sees the same inset as the device.
 */
fun ComposeContentTestRule.renderSheetWithNavigationBar(
  navBarDp: Int,
  content: @Composable () -> Unit,
) {
  val bottomPx = with(density) { navBarDp.dp.toPx().roundToInt() }
  val insets =
    WindowInsetsCompat.Builder()
      .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottomPx))
      .build()
  setContent {
    DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
      AppTheme { Surface { content() } }
    }
  }
  waitForIdle()
}

/**
 * Scrolls [node] into view, then swipes its scroll container to the end, and asserts that the
 * node's bottom stays above the navigation bar of [navBarDp] (1 dp tolerance). [sheetName] names
 * the sheet in the failure message.
 *
 * Only rendered bounds are measured: the assertion never inspects modifiers, flags or the inset
 * value itself, so it stays honest whatever mechanism the sheet uses.
 */
fun ComposeTestRule.assertLastElementClearsNavigationBar(
  node: SemanticsNodeInteraction,
  navBarDp: Int,
  sheetName: String = "sheet",
) {
  waitForIdle()
  // The form is taller than the short window; bring the last control into the viewport first.
  node.performScrollTo()
  val scrollable = node.fetchSemanticsNode().nearestScrollable()
  requireNotNull(scrollable) { "$sheetName: no scrollable container around the last element" }
  val scrollableId = scrollable.id
  onNode(SemanticsMatcher("scroll container of $sheetName") { it.id == scrollableId })
    .performTouchInput { swipeUp() }
  waitForIdle()
  node.assertIsDisplayed()
  val bottomPx = node.fetchSemanticsNode().boundsInRoot.bottom
  val rootBottomPx = onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
  val limitPx = rootBottomPx - with(density) { navBarDp.dp.toPx() }
  val tolerancePx = with(density) { 1.dp.toPx() }
  assertTrue(
    "$sheetName: last element ends under the navigation bar: bottom $bottomPx, limit $limitPx",
    bottomPx <= limitPx + tolerancePx,
  )
}

private fun SemanticsNode.nearestScrollable(): SemanticsNode? {
  var current = parent
  while (current != null) {
    val scrollsVertically =
      current.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null
    val hasScrollAction = current.config.getOrNull(SemanticsActions.ScrollBy) != null
    if (scrollsVertically || hasScrollAction) return current
    current = current.parent
  }
  return null
}
