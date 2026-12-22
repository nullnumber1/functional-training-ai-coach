package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.component.BlockSummary
import com.nullnumber1.aifit.core.ui.component.ButtonGroupOverflowSlot
import com.nullnumber1.aifit.core.ui.component.FadedOverflow
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val tolerancePx = 1f
private val minimumTouchTarget = 48.dp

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
 * Clickable nodes must also offer a 48x48 dp touch target: every node carrying
 * [SemanticsActions.OnClick] is measured by [SemanticsNode.touchBoundsInRoot], so the minimum
 * interactive size and the extended touch bounds of Material components count. A node that is
 * disabled, carries the [ButtonGroupOverflowSlot] key while it has no layout area, or sits inside a
 * scroll container and is clipped by its viewport is skipped.
 *
 * Every exercise opens from every screen: a text equal to one of [exerciseNames] must sit in a node
 * with [SemanticsActions.OnClick], its own or an ancestor's. Pass the names the screen draws as
 * links to an exercise; leave out the title of the exercise's own technique sheet or detail screen.
 * A node with the [BlockSummary] key stands for a block whose exercises are not listed in place and
 * must carry a click action itself. Both rules read the unmerged tree below [root], so a name
 * merged into its row is still judged on its own; ancestors are followed up to the tree root.
 *
 * The icon of a `ButtonIconLabel` must be 4 to 12 dp from the widest line of its label, also when
 * the label wraps.
 *
 * Accessibility checks run for every case as well: the helper enables the Compose accessibility
 * checks on the rule and runs them on the current screen, so an error reported by the Accessibility
 * Test Framework fails the case.
 *
 * Under Robolectric the framework does not evaluate Compose content, only platform views (#472).
 */
fun ComposeTestRule.assertLayoutInvariants(
  root: SemanticsNodeInteraction,
  sheetBottomPx: Float? = null,
  exerciseNames: Set<String> = emptySet(),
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
  rootNode.clickableNodes().forEach { node ->
    touchTargetViolation(node, rootNode)?.let(findings::add)
  }
  findings += exerciseNameViolations(rootNode, exerciseNames)
  findings += blockSummaryViolations(rootNode)
  findings += iconLabelGapViolations(rootNode)
  val violations = findings.distinct()
  check(violations.isEmpty()) {
    "Layout invariants are violated:\n" + violations.joinToString("\n")
  }
  // No action follows the assertion in most matrix cases, so trigger the accessibility check
  // explicitly instead of waiting for the next interaction.
  root.tryPerformAccessibilityChecks()
}

private fun ComposeTestRule.exerciseNameViolations(
  root: SemanticsNode,
  exerciseNames: Set<String>,
): List<String> {
  if (exerciseNames.isEmpty()) return emptyList()
  return unmergedNodesBelow(root, SemanticsProperties.Text)
    .filter { it.isTextNode() && !it.isInsideClickable() }
    .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }
    .filter { it in exerciseNames }
    .map { "exercise name \"$it\" has no click action and does not open the exercise" }
}

private fun ComposeTestRule.blockSummaryViolations(root: SemanticsNode): List<String> =
  unmergedNodesBelow(root, BlockSummary)
    .filter { it.config.getOrNull(SemanticsActions.OnClick) == null }
    .map { "block summary \"${it.describeSummary()}\" has no click action" }

/** Unmerged nodes with [key] that are [root] or its descendants; ids match across both trees. */
internal fun ComposeTestRule.unmergedNodesBelow(
  root: SemanticsNode,
  key: SemanticsPropertyKey<*>,
): List<SemanticsNode> =
  onAllNodes(SemanticsMatcher.keyIsDefined(key), useUnmergedTree = true)
    .fetchSemanticsNodes()
    .filter { node -> node.selfAndAncestors().any { it.id == root.id } }

private fun SemanticsNode.selfAndAncestors(): Sequence<SemanticsNode> =
  generateSequence(this) { it.parent }

private fun SemanticsNode.isInsideClickable(): Boolean =
  selfAndAncestors().any {
    it.config.getOrNull(SemanticsActions.OnClick) != null
  }

/** A summary row keeps its texts in unmerged children, so its own node may have no label. */
private fun SemanticsNode.describeSummary(): String =
  config.getOrNull(SemanticsProperties.TestTag)?.takeIf { it.isNotBlank() }
    ?: textNodes().joinToString(" ") { it.describeText() }.ifBlank { "<no text>" }

private fun SemanticsNode.textNodes(): List<SemanticsNode> = buildList {
  if (isTextNode()) add(this@textNodes)
  children.forEach { addAll(it.textNodes()) }
}

private fun SemanticsNode.isTextNode(): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true && !isInsideTextField()

private fun SemanticsNode.clickableNodes(): List<SemanticsNode> = buildList {
  if (config.getOrNull(SemanticsActions.OnClick) != null) add(this@clickableNodes)
  children.forEach { addAll(it.clickableNodes()) }
}

private fun touchTargetViolation(node: SemanticsNode, root: SemanticsNode): String? {
  if (node.config.getOrNull(SemanticsProperties.Disabled) != null) return null
  if (node.isUnshownOverflowSlot(root)) return null
  if (node.isClippedByScrollContainer()) return null
  val bounds = node.touchBoundsInRoot
  // An empty rect means the node is fully clipped or not placed; there is no touch area to judge.
  if (!bounds.isValid() || bounds.isEmpty) return null
  val density = node.layoutInfo.density
  val minimumPx = with(density) { minimumTouchTarget.toPx() }
  val wideEnough = bounds.width + tolerancePx >= minimumPx
  val tallEnough = bounds.height + tolerancePx >= minimumPx
  if (wideEnough && tallEnough) return null
  val width = with(density) { bounds.width.toDp() }.value.dpLabel()
  val height = with(density) { bounds.height.toDp() }.value.dpLabel()
  val layoutWidth = with(density) { node.size.width.toDp() }.value.dpLabel()
  val layoutHeight = with(density) { node.size.height.toDp() }.value.dpLabel()
  val target = minimumTouchTarget.value.dpLabel()
  return "${node.describeNode()} has a ${width}x$height dp touch target, smaller than " +
    "${target}x$target dp (layout ${layoutWidth}x$layoutHeight dp)"
}

/**
 * A ButtonGroup keeps every slot composed: the overflow indicator when it is not needed, and each
 * item it moved into the overflow menu. Such a slot has no layout area but still carries a clipped
 * touch rect; the explicit semantics key on the slot tells this check to skip exactly those nodes,
 * and only while they are empty.
 */
private fun SemanticsNode.isUnshownOverflowSlot(root: SemanticsNode): Boolean {
  if (size.width != 0 && size.height != 0) return false
  var current: SemanticsNode? = this
  while (current != null) {
    if (current.config.getOrNull(ButtonGroupOverflowSlot) != null) return true
    if (current.id == root.id) return false
    current = current.parent
  }
  return false
}

/** A scroll child may be partially scrolled out of its viewport, so its touch area is clipped. */
private fun SemanticsNode.isClippedByScrollContainer(): Boolean {
  if (nearestScrollContainer() == null) return false
  val visual = boundsInRoot
  return visual.width < size.width - tolerancePx || visual.height < size.height - tolerancePx
}

private fun Float.dpLabel(): String {
  val rounded = roundToInt()
  return if (abs(this - rounded) < 0.05f) rounded.toString()
  else String.format(Locale.ROOT, "%.1f", this)
}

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
    if (current.isScrollContainer()) return current
    current = current.parent
  }
  return null
}

private fun SemanticsNode.isScrollContainer(): Boolean =
  config.getOrNull(SemanticsActions.ScrollBy) != null ||
    config.getOrNull(SemanticsActions.ScrollByOffset) != null ||
    config.getOrNull(SemanticsActions.ScrollToIndex) != null ||
    config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null ||
    config.getOrNull(SemanticsProperties.HorizontalScrollAxisRange) != null

internal fun SemanticsNode.textLayouts(): List<TextLayoutResult> {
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

private fun SemanticsNode.describeNode(): String =
  config.getOrNull(SemanticsProperties.TestTag)?.takeIf { it.isNotBlank() }
    ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf {
      it.isNotBlank()
    }
    ?: config
      .getOrNull(SemanticsProperties.Text)
      ?.joinToString(" ") { it.text }
      ?.takeIf { it.isNotBlank() }
    ?: "<clickable node>"
