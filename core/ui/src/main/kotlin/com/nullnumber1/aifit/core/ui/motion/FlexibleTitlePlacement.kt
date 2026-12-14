package com.nullnumber1.aifit.core.ui.motion

import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.LastBaseline
import androidx.compose.ui.layout.layout

/**
 * Reproduces the baseline-relative bottom padding of `LargeFlexibleTopAppBar` on a two-rows bar,
 * including its clamp to the height of the expanded row. The measured height stays that of the
 * text, so the bar and the screen content keep their previous positions.
 */
fun Modifier.flexibleTitlePlacement(
  bottomPaddingPx: Int,
  rowHeightPx: Int,
): Modifier = layout { measurable, constraints ->
  val placeable = measurable.measure(constraints)
  val baseline = placeable[LastBaseline]
  val fromBaseline =
    if (baseline == AlignmentLine.Unspecified) 0
    else (bottomPaddingPx - (placeable.height - baseline)).coerceAtLeast(0)
  val shift = fromBaseline.coerceAtMost((rowHeightPx - placeable.height).coerceAtLeast(0))
  layout(placeable.width, placeable.height) { placeable.place(0, -shift) }
}

/**
 * `TwoRowsTopAppBar` reserves less space at the end of its title row than the screen's content
 * column. Measure the title in the narrower column so its bounds and its line breaks match the
 * cards below; the bar itself and the collapsed row keep their own padding. Unlike `padding`, this
 * shrinks the measured node, so the title's right edge moves with the content gutter.
 */
fun Modifier.twoRowsTitleEndInset(endInsetPx: Int): Modifier = layout { measurable, constraints ->
  val maxWidth = (constraints.maxWidth - endInsetPx).coerceAtLeast(0)
  val placeable =
    measurable.measure(
      constraints.copy(minWidth = constraints.minWidth.coerceAtMost(maxWidth), maxWidth = maxWidth),
    )
  layout(placeable.width, placeable.height) { placeable.place(0, 0) }
}
