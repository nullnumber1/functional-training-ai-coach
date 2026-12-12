package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.hypot

private val interactiveRoles =
  setOf(Role.Button, Role.Checkbox, Role.RadioButton, Role.Switch, Role.Tab)
private const val tolerancePx = 1f
private const val widthTolerancePx = 0.5f

/**
 * Fails when two sibling interactive nodes, or a text node and an interactive sibling, overlap or
 * come closer than [minGap]. The failure message lists the texts and bounds of every pair.
 */
fun ComposeTestRule.assertNoTouchingSiblings(minGap: Dp = AppTheme.spacing.xs) {
  val required = with(density) { minGap.toPx() }
  val violations =
    allRootNodes()
      .flatMap { nodes -> nodes.groupBy { it.parent?.id }.values }
      .flatMap { siblings -> violationsWithin(siblings, required) }
  check(violations.isEmpty()) {
    "Sibling elements are closer than ${minGap.value}dp:\n" + violations.joinToString("\n")
  }
}

/** Fails when a text node limited to one line reports a visual overflow. */
fun ComposeTestRule.assertNoClippedSingleLineText() {
  val violations = allRootNodes().flatten().flatMap { node -> clippingViolation(node) }
  check(violations.isEmpty()) {
    "Single-line text is clipped:\n" + violations.joinToString("\n")
  }
}

/** Runs both layout guards with the shared spacing token. */
fun ComposeTestRule.assertScreenLayout(minGap: Dp = AppTheme.spacing.xs) {
  assertNoTouchingSiblings(minGap)
  assertNoClippedSingleLineText()
}

private fun ComposeTestRule.allRootNodes(): List<List<SemanticsNode>> =
  onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().map { root -> root.allNodes() }

private fun SemanticsNode.allNodes(): List<SemanticsNode> =
  listOf(this) + children.flatMap { it.allNodes() }

private fun violationsWithin(siblings: List<SemanticsNode>, required: Float): List<String> {
  // Members of a selectable group are parts of one composite control. Their connected spacing is
  // a Material 3 design decision, not a gap between independent screen elements.
  if (
    siblings.firstOrNull()?.parent?.config?.getOrNull(SemanticsProperties.SelectableGroup) != null
  ) {
    return emptyList()
  }
  val candidates =
    siblings.filter { it.isInteractive() || it.isText() }.filter { it.boundsInRoot.isValid() }
  val violations = mutableListOf<String>()
  for (first in candidates.indices) {
    for (second in first + 1 until candidates.size) {
      val a = candidates[first]
      val b = candidates[second]
      if (!a.isInteractive() && !b.isInteractive()) continue
      val gap = gapBetween(a.boundsInRoot, b.boundsInRoot)
      if (gap < required - tolerancePx) {
        violations += "${a.describe()} and ${b.describe()}: gap ${gap.toInt()}px"
      }
    }
  }
  return violations
}

private fun SemanticsNode.isInteractive(): Boolean =
  config.getOrNull(SemanticsProperties.Role) in interactiveRoles ||
    config.getOrNull(SemanticsActions.OnClick) != null

private fun SemanticsNode.isText(): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true

private fun Rect.isValid(): Boolean =
  width > 0f &&
    height > 0f &&
    left.isFinite() &&
    top.isFinite() &&
    right.isFinite() &&
    bottom.isFinite()

private fun gapBetween(a: Rect, b: Rect): Float {
  val horizontal =
    when {
      a.right <= b.left -> b.left - a.right
      b.right <= a.left -> a.left - b.right
      else -> 0f
    }
  val vertical =
    when {
      a.bottom <= b.top -> b.top - a.bottom
      b.bottom <= a.top -> a.top - b.bottom
      else -> 0f
    }
  return hypot(horizontal, vertical)
}

private fun clippingViolation(node: SemanticsNode): List<String> {
  val action =
    node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return emptyList()
  val layouts = mutableListOf<TextLayoutResult>()
  if (!action(layouts)) return emptyList()
  // A label measured to its natural width reports hasVisualOverflow even when nothing is cut off,
  // so require the intrinsic width to exceed the layout width as the screen tests already do.
  return layouts
    .filter {
      it.layoutInput.maxLines == 1 &&
        it.hasVisualOverflow &&
        it.multiParagraph.intrinsics.minIntrinsicWidth > it.size.width + widthTolerancePx
    }
    .map { "${node.describe()} clips in ${it.size}" }
}

private fun SemanticsNode.describe(): String {
  val text =
    config
      .getOrNull(SemanticsProperties.Text)
      ?.joinToString(" ") { it.text }
      ?.takeIf { it.isNotBlank() }
      ?: config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf {
        it.isNotBlank()
      }
      ?: allNodes()
        .mapNotNull {
          it.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { t -> t.text }
        }
        .filter { it.isNotBlank() }
        .joinToString(" ")
        .takeIf { it.isNotBlank() }
      ?: "<no text>"
  return "$text at ${boundsInRoot}"
}
