package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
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
 * A node opts out of the overflow check by carrying the [FadedOverflow] semantics key. The same key
 * is set by `Modifier.fadeOverflow` and by text that is deliberately truncated with `maxLines` and
 * an ellipsis: both are designed to cut text, so visual overflow is not a defect there. Text fields
 * and children of scroll containers are not checked against the root edges: a field renders its own
 * label, and scrollable content may legitimately sit outside the viewport while it is not at its
 * end. The sheet inset is checked only once the scroll container has reached its end, which is when
 * the last element must be fully visible. The tree walked is the one selected by [root]'s finder;
 * pass an unmerged interaction when text is merged into its parent.
 *
 * Compose UI Test 1.13.1 does not expose `enableAccessibilityChecks()` on the test classpath: the
 * API moved to the separate `ui-test-junit4-accessibility` artifact. TODO(#426): file a new task
 * under this map to enable the Compose accessibility checks once that artifact may be added to the
 * test dependencies.
 */
fun ComposeTestRule.assertLayoutInvariants(
  root: SemanticsNodeInteraction,
  sheetBottomPx: Float? = null,
) {
  waitForIdle()
  val rootNode = root.fetchSemanticsNode()
  val rootBounds = rootNode.boundsInRoot
  val findings = mutableListOf<String?>()
  rootNode.textNodes().forEach { node ->
    findings += overflowViolation(node)
    findings += midWordViolation(node)
    findings += outsideRootViolation(node, rootBounds)
    findings += belowSheetViolation(node, sheetBottomPx, rootBounds)
  }
  val violations = findings.filterNotNull().distinct()
  check(violations.isEmpty()) {
    "Layout invariants are violated:\n" + violations.joinToString("\n")
  }
}

private fun SemanticsNode.textNodes(): List<SemanticsNode> = buildList {
  if (isTextNode()) add(this@textNodes)
  children.forEach { addAll(it.textNodes()) }
}

private fun SemanticsNode.isTextNode(): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true && !isInsideTextField()

private fun SemanticsNode.allowsTruncation(): Boolean {
  var current: SemanticsNode? = this
  while (current != null) {
    if (current.config.getOrNull(FadedOverflow) == true) return true
    current = current.parent
  }
  return false
}

private fun overflowViolation(node: SemanticsNode): String? {
  if (node.allowsTruncation()) return null
  val layouts = node.textLayouts()
  if (layouts.any { it.hasVisualOverflow && it.isActuallyClipped() }) {
    return "${node.describeText()} has visual overflow"
  }
  return null
}

/**
 * `TextLayoutResult.hasVisualOverflow` is also true for a normal text in a full-width column: its
 * paragraph is as wide as the available space, while the glyphs are much narrower. The intrinsic
 * width against the measured width tells a real clip from that false positive; the same comparison
 * is used by `assertNoClippedSingleLineText()`.
 */
private fun TextLayoutResult.isActuallyClipped(): Boolean =
  multiParagraph.intrinsics.maxIntrinsicWidth > size.width + tolerancePx ||
    (layoutInput.maxLines != Int.MAX_VALUE && lineCount > layoutInput.maxLines)

/**
 * Hyphenation is not used in the app, so a line ending in a letter and a following line starting
 * with a letter can only be a break inside one word. Whitespace, a hyphen at either edge, and a
 * break after a hard hyphen in a compound name are legal; text fields are excluded because their
 * own layout is editor-driven.
 */
private fun midWordViolation(node: SemanticsNode): String? {
  return node.textLayouts().firstNotNullOfOrNull { layout ->
    val text = layout.layoutInput.text.text
    (0 until layout.lineCount - 1).firstNotNullOfOrNull { line ->
      val end = layout.getLineEnd(line, visibleEnd = true)
      if (end <= 0 || end >= text.length) return@firstNotNullOfOrNull null
      val previous = text[end - 1]
      val next = text[end]
      val start = wordStart(text, end)
      if (previous.isLetter() && next.isLetter() && (start == 0 || text[start - 1] != '-')) {
        "${node.describeText()} wraps inside '${text.substring(start, wordEnd(text, end))}' at $end"
      } else null
    }
  }
}

private fun wordStart(text: String, end: Int): Int {
  var start = end
  while (start > 0 && text[start - 1].isLetter()) start--
  return start
}

private fun wordEnd(text: String, end: Int): Int {
  var stop = end
  while (stop < text.length && text[stop].isLetter()) stop++
  return stop
}

private fun outsideRootViolation(node: SemanticsNode, rootBounds: Rect): String? {
  val bounds = node.boundsInRoot
  if (!bounds.isValid() || !bounds.intersects(rootBounds) || node.isInsideScrollContainer()) {
    return null
  }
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

private fun SemanticsNode.isInsideTextField(): Boolean {
  var current = parent
  while (current != null) {
    if (
      current.config.getOrNull(SemanticsProperties.EditableText) != null ||
        current.config.getOrNull(SemanticsActions.SetText) != null ||
        current.config.getOrNull(SemanticsProperties.Password) != null
    ) {
      return true
    }
    current = current.parent
  }
  return false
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

private fun Rect.isValid(): Boolean =
  width > 0f &&
    height > 0f &&
    left.isFinite() &&
    top.isFinite() &&
    right.isFinite() &&
    bottom.isFinite()

private fun Rect.intersects(other: Rect): Boolean =
  left < other.right && right > other.left && top < other.bottom && bottom > other.top
