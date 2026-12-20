package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.text.TextLayoutResult
import com.nullnumber1.aifit.core.ui.component.FadedOverflow

private const val tolerancePx = 1f

/**
 * Fails on layout defects that a golden records only as a change: visually clipped text, a wrap
 * inside a word, text drawn outside [root], and content hidden below a sheet's navigation-bar
 * inset. Pass [sheetBottomPx] (the safe-area bottom in root coordinates) when [root] is a sheet.
 * `hasVisualOverflow` alone reports healthy text in a full-width column, so a clip is confirmed by
 * the intrinsic width against the measured width.
 *
 * A node opts out of the overflow check by carrying the [FadedOverflow] semantics key. The key is
 * set by `Modifier.fadeOverflow`; callers with text designed to truncate (`maxLines` and an
 * ellipsis) set it explicitly on that text. Text fields, including their own editable node, and
 * children of scroll containers are not checked against the root edges: a field renders its own
 * label and editor-driven value, and scrollable content may legitimately sit outside the viewport
 * while it is not at its end. The sheet inset is checked only once the scroll container has reached
 * its end, which is when the last element must be fully visible. The tree walked is the one
 * selected by [root]'s finder; pass an unmerged interaction when text is merged into its parent.
 *
 * Accessibility checks run for every case as well: the helper enables the Compose accessibility
 * checks on the rule and runs them on the current screen, so an error reported by the Accessibility
 * Test Framework fails the case.
 *
 * Under Robolectric the framework does not evaluate Compose content: it reports NOT_RUN for
 * `AndroidComposeView` ("Composable content is not evaluated in this environment"), so the touch
 * target size, speakable text and contrast of composables are not checked there. Only platform
 * views, such as those hosted by `AndroidView`, are evaluated in JVM tests.
 */
fun ComposeTestRule.assertLayoutInvariants(
  root: SemanticsNodeInteraction,
  sheetBottomPx: Float? = null,
) {
  enableAccessibilityChecks()
  waitForIdle()
  val rootNode = root.fetchSemanticsNode()
  val rootBounds = rootNode.boundsInRoot
  val findings = mutableListOf<String>()
  rootNode.textNodes().forEach { node ->
    overflowViolation(node, rootNode)?.let(findings::add)
    findings += midWordViolations(node)
    outsideRootViolation(node, rootBounds)?.let(findings::add)
    belowSheetViolation(node, sheetBottomPx, rootBounds)?.let(findings::add)
  }
  val violations = findings.distinct()
  check(violations.isEmpty()) {
    "Layout invariants are violated:\n" + violations.joinToString("\n")
  }
  // No action follows the assertion in most matrix cases, so trigger the accessibility check
  // explicitly instead of waiting for the next interaction.
  root.tryPerformAccessibilityChecks()
}

private fun SemanticsNode.textNodes(): List<SemanticsNode> = buildList {
  if (isTextNode()) add(this@textNodes)
  children.forEach { addAll(it.textNodes()) }
}

private fun SemanticsNode.isTextNode(): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true && !isInsideTextField()

private fun SemanticsNode.allowsTruncation(root: SemanticsNode): Boolean {
  var current: SemanticsNode? = this
  while (current != null) {
    if (current.config.getOrNull(FadedOverflow) == true) return true
    if (current.id == root.id) return false
    current = current.parent
  }
  return false
}

private fun overflowViolation(node: SemanticsNode, root: SemanticsNode): String? {
  if (node.allowsTruncation(root)) return null
  val layouts = node.textLayouts()
  if (layouts.any { it.hasVisualOverflow && it.isActuallyClipped() }) {
    return "${node.describeText()} has visual overflow"
  }
  return null
}

private fun outsideRootViolation(node: SemanticsNode, rootBounds: Rect): String? {
  val bounds = node.boundsInRoot
  if (!bounds.isValid() || node.isInsideScrollContainer()) return null
  if (
    bounds.left < rootBounds.left - tolerancePx ||
      bounds.right > rootBounds.right + tolerancePx ||
      bounds.top < rootBounds.top - tolerancePx ||
      bounds.bottom > rootBounds.bottom + tolerancePx
  ) {
    return "${node.describeText()} lies outside the root bounds $rootBounds"
  }
  return null
}

private fun belowSheetViolation(
  node: SemanticsNode,
  sheetBottomPx: Float?,
  rootBounds: Rect,
): String? {
  if (sheetBottomPx == null || !node.boundsInRoot.isValid()) return null
  if (node.isInScrollContainerThatHasNotReachedEnd()) return null
  val bounds = node.boundsInRoot
  if (
    bounds.left < rootBounds.right &&
      bounds.right > rootBounds.left &&
      bounds.bottom > sheetBottomPx + tolerancePx
  ) {
    return "${node.describeText()} ends below the sheet bottom at ${sheetBottomPx.toInt()}px"
  }
  return null
}

private fun SemanticsNode.isInsideScrollContainer(): Boolean = nearestScrollContainer() != null

private fun SemanticsNode.isInScrollContainerThatHasNotReachedEnd(): Boolean {
  val scroll = nearestScrollContainer() ?: return false
  val range = scroll.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) ?: return false
  val max = range.maxValue()
  return max.isFinite() && range.value() < max - tolerancePx
}

private fun SemanticsNode.nearestScrollContainer(): SemanticsNode? {
  var current = parent
  while (current != null) {
    if (
      current.config.getOrNull(SemanticsActions.ScrollBy) != null ||
        current.config.getOrNull(SemanticsActions.ScrollByOffset) != null ||
        current.config.getOrNull(SemanticsActions.ScrollToIndex) != null ||
        current.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null ||
        current.config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null
    ) {
      return current
    }
    current = current.parent
  }
  return null
}

private fun SemanticsNode.textLayouts(): List<TextLayoutResult> {
  val action = config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return emptyList()
  val layouts = mutableListOf<TextLayoutResult>()
  if (!action(layouts)) return emptyList()
  return layouts
}

private fun SemanticsNode.describeText(): String =
  config
    .getOrNull(SemanticsProperties.Text)
    ?.joinToString(" ") { it.text }
    ?.takeIf { it.isNotBlank() }
    ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf {
      it.isNotBlank()
    }
    ?: "<text>"
