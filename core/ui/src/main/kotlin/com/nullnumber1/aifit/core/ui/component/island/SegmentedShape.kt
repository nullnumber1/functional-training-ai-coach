package com.nullnumber1.aifit.core.ui.component.island

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Shape

/**
 * Outer corners of the first/last row follow the theme's `large` shape, inner corners `extraSmall`;
 * a single row is large everywhere.
 */
@Composable
fun segmentedShape(index: Int, count: Int): Shape =
  segmentedCornerShape(index, count, MaterialTheme.shapes.large, MaterialTheme.shapes.extraSmall)

/** Pure core of [segmentedShape]; the two theme shapes are passed in so the order is testable. */
internal fun segmentedCornerShape(index: Int, count: Int, large: Shape, small: Shape): Shape {
  require(count > 0) { "A segmented group must have at least one row" }
  require(index in 0 until count) { "Row index $index is outside 0 until $count" }

  val top = (if (index == 0) large else small).corners()
  val bottom = (if (index == count - 1) large else small).corners()
  return RoundedCornerShape(
    topStart = top.topStart,
    topEnd = top.topEnd,
    bottomEnd = bottom.bottomEnd,
    bottomStart = bottom.bottomStart,
  )
}

private data class Corners(
  val topStart: CornerSize,
  val topEnd: CornerSize,
  val bottomEnd: CornerSize,
  val bottomStart: CornerSize,
)

/** Theme shapes are rounded; a non-rounded override keeps sharp corners rather than crashing. */
private fun Shape.corners(): Corners =
  (this as? RoundedCornerShape)?.let {
    Corners(it.topStart, it.topEnd, it.bottomEnd, it.bottomStart)
  } ?: Corners(CornerSize(0f), CornerSize(0f), CornerSize(0f), CornerSize(0f))
