package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.ui.geometry.Offset

private const val MID_LINE_RATIO = 0.5f

/**
 * Evenly spaced X positions with Y normalized into the [min, max] of [values]; the origin is the
 * top-left corner of the plot. A flat series sits in the vertical middle, and a single point sits
 * in the center of the box. Every value must be finite.
 */
fun linePositions(values: List<Float>, width: Float, height: Float): List<Offset> {
  require(values.all { it.isFinite() }) { "Chart values must be finite" }
  return when {
    values.isEmpty() -> emptyList()
    values.size == 1 -> listOf(Offset(width * MID_LINE_RATIO, height * MID_LINE_RATIO))
    else -> {
      val min = values.min()
      val range = values.max() - min
      val step = width / (values.size - 1)
      values.mapIndexed { index, value ->
        val ratio = if (range == 0f) MID_LINE_RATIO else (value - min) / range
        Offset(index * step, height * (1f - ratio))
      }
    }
  }
}

/**
 * Whether both end captions fit side by side below a line. With long metric labels and a large font
 * scale the value axis can leave too little plot width; then only the last caption is drawn, so no
 * point caption runs outside the Canvas.
 */
internal fun fitsBothCaptions(
  plotWidth: Float,
  firstWidth: Float,
  lastWidth: Float,
  gap: Float,
): Boolean = firstWidth + lastWidth + gap <= plotWidth

/**
 * Bar heights normalized so the largest value fills [height]. Non-positive values have no bar; if
 * all values are zero, every height is zero. A positive bar is at least [minHeight] tall, so a
 * small value next to a much larger one stays visible. Every value must be finite.
 */
fun barHeights(values: List<Float>, height: Float, minHeight: Float = 0f): List<Float> {
  require(values.all { it.isFinite() }) { "Chart values must be finite" }
  val floor = minHeight.coerceAtLeast(0f)
  return when {
    values.isEmpty() -> emptyList()
    else -> {
      val max = values.max()
      if (max <= 0f) {
        values.map { 0f }
      } else {
        values.map { value ->
          if (value <= 0f) 0f else maxOf((value / max).coerceIn(0f, 1f) * height, floor)
        }
      }
    }
  }
}
