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
