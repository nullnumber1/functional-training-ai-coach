package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabelPart
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabelPartKey
import java.util.Locale
import kotlin.math.abs

private val allowedGap = 4.dp..12.dp
private val primaryGap = 8.dp..12.dp
private val rounding = 0.5.dp

/** The icon and the label of one button, measured by the drawn lines and not by the text box. */
private class IconLabelPair(icon: SemanticsNode, private val label: SemanticsNode) {
  private val density = label.layoutInfo.density
  private val lines = label.textLayouts().single()
  private val textOrigin = label.positionInRoot
  private val rightToLeft = label.layoutInfo.layoutDirection == LayoutDirection.Rtl

  // Positions are not clipped, so a button cut by its viewport is measured like any other.
  private val iconBounds = Rect(icon.positionInRoot, icon.size.toSize())
  private val left = textOrigin.x + (0 until lines.lineCount).minOf(lines::getLineLeft)
  private val right = textOrigin.x + (0 until lines.lineCount).maxOf(lines::getLineRight)

  val name: String = label.config[SemanticsProperties.Text].joinToString(" ") { it.text }

  val gap: Dp =
    with(density) { (if (rightToLeft) iconBounds.left - right else left - iconBounds.right).toDp() }

  val centerX: Float = (minOf(iconBounds.left, left) + maxOf(iconBounds.right, right)) / 2f

  /** Distance between the middle of the icon and the middle of the first line. */
  val firstLineShift: Float =
    iconBounds.center.y - textOrigin.y - (lines.getLineTop(0) + lines.getLineBottom(0)) / 2f
}

/**
 * Pairs of marked nodes below [root]. A copy that is measured but never placed is not on screen.
 */
private fun ComposeTestRule.iconLabelPairs(root: SemanticsNode): List<IconLabelPair> =
  unmergedNodesBelow(root, ButtonIconLabelPartKey)
    .filter { it.layoutInfo.isPlaced && it.part() == ButtonIconLabelPart.Icon }
    .map { icon ->
      val siblings = checkNotNull(icon.parent) { "A marked icon has no parent" }.children
      val label =
        siblings.drop(siblings.indexOfFirst { it.id == icon.id } + 1).firstOrNull {
          it.part() == ButtonIconLabelPart.Label
        }
      IconLabelPair(icon, checkNotNull(label) { "A marked icon has no marked label" })
    }

private fun SemanticsNode.part(): ButtonIconLabelPart? = config.getOrNull(ButtonIconLabelPartKey)

internal fun ComposeTestRule.iconLabelGapViolations(root: SemanticsNode): List<String> =
  iconLabelPairs(root)
    .filterNot { it.gap in (allowedGap.start - rounding)..(allowedGap.endInclusive + rounding) }
    .map { pair ->
      val gap = String.format(Locale.ROOT, "%.1f", pair.gap.value)
      "the icon of \"${pair.name}\" is $gap dp from its label, not " +
        "${allowedGap.start.value.toInt()} to ${allowedGap.endInclusive.value.toInt()} dp"
    }

/**
 * Fails unless [button] holds one icon and label drawn as a centered group: the icon is 8 to 12 dp
 * from the start of the widest line and stands on the first line.
 */
fun ComposeTestRule.assertCenteredIconLabel(button: SemanticsNodeInteraction) {
  val node = button.fetchSemanticsNode()
  val pair = iconLabelPairs(node).single()
  check(pair.gap in (primaryGap.start - rounding)..(primaryGap.endInclusive + rounding)) {
    "The icon of \"${pair.name}\" is ${pair.gap} from its label"
  }
  val tolerance = with(density) { 1.dp.toPx() }
  val shift = pair.centerX - (node.positionInRoot.x + node.size.width / 2f)
  check(abs(shift) <= tolerance) { "\"${pair.name}\" is $shift px off the center of its button" }
  check(abs(pair.firstLineShift) <= tolerance) {
    "The icon of \"${pair.name}\" is ${pair.firstLineShift} px off the first line"
  }
}
