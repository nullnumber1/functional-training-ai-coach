package com.nullnumber1.aifit.features.settings.acceptance

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.TextAlign
import kotlin.math.abs
import kotlin.test.assertTrue

private const val MIN_GAP_DP = 8f
private const val MAX_GAP_DP = 12f

/** Rounding to whole pixels moves an edge by a part of a dp. */
private const val GAP_ROUNDING_DP = 0.1f

/**
 * The icon and the drawn lines of the label of one button, as #714 describes them: the lines count,
 * not the box of the text, because a wrapped text takes all the width it can get.
 */
internal class IconLabelGroup(
  private val button: Rect,
  private val icon: Rect,
  private val lines: List<Rect>,
  private val density: Float,
) {
  val lineCount: Int
    get() = lines.size

  private val start = lines.minOf { it.left }
  private val end = lines.maxOf { it.right }

  fun assertGap(case: String) {
    val gap = (start - icon.right) / density
    assertTrue(
      gap >= MIN_GAP_DP - GAP_ROUNDING_DP && gap <= MAX_GAP_DP + GAP_ROUNDING_DP,
      "the icon is $gap dp from the widest line, $case",
    )
  }

  fun assertCentered(case: String) {
    val shift = ((icon.left + end) / 2f - button.center.x) / density
    assertTrue(abs(shift) <= 1f, "the group is $shift dp off the center, $case")
  }

  fun assertIconOnFirstLine(case: String) {
    val shift = (icon.center.y - lines.first().center.y) / density
    assertTrue(abs(shift) <= 1f, "the icon is $shift dp below the first line, $case")
  }

  fun assertAll(case: String) {
    assertGap(case)
    assertCentered(case)
    assertIconOnFirstLine(case)
  }
}

private val placedNode = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

internal fun ComposeTestRule.iconLabelGroup(buttonTag: String, iconTag: String): IconLabelGroup {
  waitForIdle()
  val button = onNode(hasTestTag(buttonTag) and placedNode, true).fetchSemanticsNode()
  val icon = onNode(hasTestTag(iconTag) and placedNode, true).fetchSemanticsNode()
  val label = checkNotNull(button.labelNode()) { "setup: the button has no label" }
  return IconLabelGroup(
    button = button.boundsInRoot,
    icon = icon.boundsInRoot,
    lines = label.drawnLines(),
    density = button.layoutInfo.density.density,
  )
}

private fun SemanticsNode.labelNode(): SemanticsNode? =
  if (config.getOrNull(SemanticsActions.GetTextLayoutResult) != null) this
  else children.firstNotNullOfOrNull { it.labelNode() }

private fun SemanticsNode.drawnLines(): List<Rect> {
  val layouts = mutableListOf<TextLayoutResult>()
  val action = config[SemanticsActions.GetTextLayoutResult].action
  assertTrue(action?.invoke(layouts) == true, "setup: the text is laid out")
  val layout = layouts.single()
  // The reported paragraph can be wider than the text on the screen, which moves centered lines.
  val centered = layout.layoutInput.style.textAlign == TextAlign.Center
  return (0 until layout.lineCount).map { line ->
    val width = layout.getLineRight(line) - layout.getLineLeft(line)
    val left = if (centered) (size.width - width) / 2f else layout.getLineLeft(line)
    Rect(left, layout.getLineTop(line), left + width, layout.getLineBottom(line))
      .translate(positionInRoot)
  }
}
