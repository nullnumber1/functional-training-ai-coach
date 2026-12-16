package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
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

/**
 * One measured axis caption: [compact] is the month-only form supplied by the date formatter, used
 * when [text] is unsafe. There is no fallback when the caller supplies no month form.
 */
internal data class WeeklyAxisLabel(
  val text: String,
  val compact: String,
  val width: Float,
  val height: Float,
  val compactWidth: Float,
  val compactHeight: Float,
)

/**
 * One drawn X-axis date caption, measured and anchored to its own slot. [scale] is the font size
 * factor it is drawn with; only the current week's month form at the chart's right edge uses less
 * than 1.
 */
internal data class ChartAxisCaption(
  val index: Int,
  val left: Float,
  val width: Float,
  val height: Float,
  val text: String,
  val scale: Float = 1f,
)

/** Smallest font size factor for the current week's month form before it may cover a bar. */
internal const val MIN_EDGE_CAPTION_SCALE = 0.85f

private const val EDGE_SCALE_STEP = 0.01f
private const val PERCENT = 100f

/** Measures both forms of every week caption with the same style and no wrapping. */
internal fun weeklyAxisLabels(
  bars: List<ChartPoint>,
  measurer: TextMeasurer,
  style: TextStyle,
): List<WeeklyAxisLabel> {
  val compact = bars.map { it.compactLabel ?: it.label }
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

/** Width and height of [text] drawn at [scale] times the caption font size. */
internal fun interface ScaledCaptionMeasure {
  fun measure(text: String, scale: Float): Pair<Float, Float>
}

/** [ScaledCaptionMeasure] for [style], single line and no wrapping. */
internal fun scaledCaptionMeasure(measurer: TextMeasurer, style: TextStyle) =
  ScaledCaptionMeasure { text, scale ->
    val size =
      measurer.measure(text, scaledCaptionStyle(style, scale), softWrap = false, maxLines = 1).size
    size.width.toFloat() to size.height.toFloat()
  }

private fun scaledCaptionStyle(style: TextStyle, scale: Float): TextStyle =
  if (scale == 1f) style else style.copy(fontSize = style.fontSize * scale)

/**
 * X-axis captions for [visibleWeeklyLabelIndices], each box anchored to its own week. A full date
 * is used only when its box contains its slot center and no other slot with a bar; the clamped edge
 * caption at double font scale fails that rule, so it falls back to [WeeklyAxisLabel.compact], the
 * month form from the date formatter. Only the box position is clamped to the canvas, never its
 * width, so the box always matches the text drawn inside it. Both forms keep [minGap] from the
 * caption to their right; an earlier caption that cannot be placed safely is dropped rather than
 * showing a number without its month.
 *
 * The current (last) week is always labeled. When neither form fits by that rule, its month form is
 * end-aligned to the chart's right edge and shrunk, down to [MIN_EDGE_CAPTION_SCALE], until it
 * clears the center of the nearest bar to its left. When even that does not fit, the month form is
 * drawn at full size against the right edge (font scale is an accessibility setting); captions it
 * would touch are dropped and [coveredBarIndices] marks the bars it covers with a tick.
 */
internal fun visibleWeeklyLabelBoxes(
  labels: List<WeeklyAxisLabel>,
  barValues: List<Float>,
  slotWidth: Float,
  minGap: Float,
  canvasWidth: Float,
  measureScaled: ScaledCaptionMeasure,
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
          weeklyLabelX(index, label.compactWidth, slotWidth, canvasWidth),
          label.compactWidth,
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
      }
        ?: if (index == labels.lastIndex) {
          edgeMonthCaption(label, index, ownCenter, barCenters, canvasWidth, measureScaled)
        } else {
          continue
        }
    kept.add(caption)
    nextLeft = caption.left
  }
  return kept.asReversed()
}

/**
 * The current week's month form end-aligned to the right edge: the largest font size factor from 1
 * down to [MIN_EDGE_CAPTION_SCALE] whose box stays clear of the nearest bar center to the left, or
 * full size when none does.
 */
private fun edgeMonthCaption(
  label: WeeklyAxisLabel,
  index: Int,
  ownCenter: Float,
  barCenters: List<Float>,
  canvasWidth: Float,
  measureScaled: ScaledCaptionMeasure,
): ChartAxisCaption {
  val leftLimit = barCenters.filter { it < ownCenter }.maxOrNull() ?: Float.NEGATIVE_INFINITY
  var percent = (PERCENT * minOf(1f, (canvasWidth - leftLimit) / label.compactWidth)).toInt()
  while (percent >= (MIN_EDGE_CAPTION_SCALE * PERCENT).toInt()) {
    val scale = percent / PERCENT
    val (width, height) = measureScaled.measure(label.compact, scale)
    val left = (canvasWidth - width).coerceAtLeast(0f)
    if (left > leftLimit && ownCenter >= left) {
      return ChartAxisCaption(index, left, width, height, label.compact, scale)
    }
    percent -= (EDGE_SCALE_STEP * PERCENT).toInt()
  }
  return ChartAxisCaption(
    index,
    (canvasWidth - label.compactWidth).coerceAtLeast(0f),
    label.compactWidth,
    label.compactHeight,
    label.compact,
  )
}

/** Bars with a value whose center lies under a caption of another week; they get a tick. */
internal fun coveredBarIndices(
  captions: List<ChartAxisCaption>,
  barValues: List<Float>,
  slotWidth: Float,
): List<Int> =
  barValues.indices.filter { bar ->
    val center = bar * slotWidth + slotWidth * HALF
    barValues[bar] > 0f &&
      captions.any { it.index != bar && center in it.left..(it.left + it.width) }
  }

/** Ticks of [length] pixels below the bottom of the bars at [top], one per covered bar. */
internal data class CoveredBarTicks(
  val bars: List<Int>,
  val slotWidth: Float,
  val top: Float,
  val length: Float,
  val strokeWidth: Float,
)

/** Marks each bar from [coveredBarIndices] with a short tick between the bar and the captions. */
internal fun DrawScope.drawCoveredBarTicks(ticks: CoveredBarTicks, color: Color) {
  ticks.bars.forEach { bar ->
    val x = bar * ticks.slotWidth + ticks.slotWidth * HALF
    drawLine(
      color = color,
      start = Offset(x, ticks.top),
      end = Offset(x, ticks.top + ticks.length),
      strokeWidth = ticks.strokeWidth,
    )
  }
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
      style = scaledCaptionStyle(style, caption.scale),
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
