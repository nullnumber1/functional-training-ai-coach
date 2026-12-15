package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.Density

private const val HALF = 0.5f

/** Bounds of the chart and of its X-axis captions, for placement assertions in tests. */
object WeeklyBarChartTags {
  const val CHART = "weekly_bar_chart"

  fun axisCaption(index: Int): String = "weekly_axis_caption_$index"
}

/** Whole-word shorter date form: the shortest word of [label], e.g. "14" for "14 Dec". */
internal fun compactWeekLabel(label: String): String =
  label.split(Regex("\\s+")).filter { it.isNotEmpty() }.minByOrNull { it.length } ?: label

/**
 * One measured axis caption: [compact] is the shorter whole-word form used when [text] is unsafe.
 */
internal data class WeeklyAxisLabel(
  val text: String,
  val compact: String,
  val width: Float,
  val height: Float,
  val compactWidth: Float,
  val compactHeight: Float,
)

/** One drawn X-axis date caption, measured and anchored to its own slot. */
internal data class ChartAxisCaption(
  val index: Int,
  val left: Float,
  val width: Float,
  val height: Float,
  val text: String,
)

/** Measures both forms of every week caption with the same style and no wrapping. */
internal fun weeklyAxisLabels(
  bars: List<ChartPoint>,
  measurer: TextMeasurer,
  style: TextStyle,
): List<WeeklyAxisLabel> {
  val compact = bars.map { compactWeekLabel(it.label) }
  return bars.indices.map { index ->
    val full = measurer.measure(bars[index].label, style, softWrap = false, maxLines = 1)
    val short = measurer.measure(compact[index], style, softWrap = false, maxLines = 1)
    WeeklyAxisLabel(
      text = bars[index].label,
      compact = compact[index],
      width = full.size.width.toFloat(),
      height = full.size.height.toFloat(),
      compactWidth = short.size.width.toFloat(),
      compactHeight = short.size.height.toFloat(),
    )
  }
}

/**
 * X-axis captions for [visibleWeeklyLabelIndices], each box anchored to its own week. A full date
 * is used only when its box contains its slot center and no other slot with a bar; the clamped edge
 * caption at double font scale fails that rule, so it falls back to [WeeklyAxisLabel.compact], a
 * shorter form taken from the same date without breaking a word. Both forms keep [minGap] from the
 * caption to their right, so no caption claims a neighbour's bar.
 */
internal fun visibleWeeklyLabelBoxes(
  labels: List<WeeklyAxisLabel>,
  barValues: List<Float>,
  slotWidth: Float,
  minGap: Float,
  canvasWidth: Float,
): List<ChartAxisCaption> {
  if (labels.isEmpty()) return emptyList()
  val barCenters =
    barValues.indices.filter { barValues[it] > 0f }.map { it * slotWidth + slotWidth * HALF }
  val kept = mutableListOf<ChartAxisCaption>()
  var nextLeft = Float.POSITIVE_INFINITY
  for (index in
    visibleWeeklyLabelIndices(labels.map { it.width }, slotWidth, minGap, canvasWidth)
      .sortedDescending()) {
    val label = labels[index]
    val ownCenter = index * slotWidth + slotWidth * HALF
    val compactWidth = label.compactWidth.coerceAtMost(slotWidth)
    val candidates =
      listOf(
        ChartAxisCaption(
          index,
          weeklyLabelX(index, label.width, slotWidth, canvasWidth),
          label.width,
          label.height,
          label.text,
        ),
        ChartAxisCaption(
          index,
          weeklyLabelX(index, compactWidth, slotWidth, canvasWidth),
          compactWidth,
          label.compactHeight,
          label.compact,
        ),
      )
    val caption =
      candidates.firstOrNull { box ->
        val right = box.left + box.width
        ownCenter in box.left..right &&
          barCenters.none { center -> center != ownCenter && center in box.left..right } &&
          right + minGap <= nextLeft
      } ?: continue
    kept.add(caption)
    nextLeft = caption.left
  }
  return kept.asReversed()
}

/** Draws the measured captions as single lines at the bottom of the chart. */
internal fun DrawScope.drawWeeklyAxisCaptions(
  captions: List<ChartAxisCaption>,
  measurer: TextMeasurer,
  style: TextStyle,
  canvasHeight: Float,
) {
  captions.forEach { caption ->
    drawText(
      measurer,
      caption.text,
      topLeft = Offset(caption.left, canvasHeight - caption.height),
      style = style,
      softWrap = false,
    )
  }
}

/** Transparent boxes expose the drawn caption bounds; they do not change the golden. */
@Composable
internal fun WeeklyCaptionBounds(
  captions: List<ChartAxisCaption>,
  density: Density,
  canvasHeight: Float,
) {
  captions.forEach { caption ->
    Box(
      Modifier.offset(
          x = with(density) { caption.left.toDp() },
          y = with(density) { (canvasHeight - caption.height).toDp() },
        )
        .size(
          with(density) { caption.width.toDp() },
          with(density) { caption.height.toDp() },
        )
        .testTag(WeeklyBarChartTags.axisCaption(caption.index)),
    )
  }
}
