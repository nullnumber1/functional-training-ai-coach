package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.formatValueWithUnit
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.abs
import kotlin.math.roundToInt

private const val ASPECT_RATIO = 16f / 9f
private const val HALF = 0.5f
private const val BAR_WIDTH_FRACTION = 0.6f

/** Stroke of the tick under a bar whose center lies under another week's caption. */
private val CAPTION_TICK_WIDTH: Dp = 1.dp
private val PREVIEW_WEEKLY_VALUES = listOf(3f, 4f, 0f, 5f, 2f, 4f, 3f, 0f, 6f, 5f, 4f, 3f)

/**
 * Clear space kept between neighbouring chart captions, both X-axis dates and bar values. At
 * fontScale 2 `spacing.xs` is about one word space: two captions such as "Nov 16" and "Dec 7", or
 * "5" and "3 workouts", then read as one string. Captions use `spacing.s` and are dropped when they
 * cannot keep it.
 */
internal val AXIS_LABEL_GAP: Dp = AppTheme.spacing.s

/** [AXIS_LABEL_GAP] in pixels at the current density. */
internal fun axisLabelGapPx(density: Density): Float = with(density) { AXIS_LABEL_GAP.toPx() }

/**
 * Weekly attendance as bars: the current (last) week uses `primary`, earlier weeks use
 * `primaryContainer`. Positive bars carry a whole-number value label above them: only the current
 * (last) week shows the unit from [valueLabel], and only when it fits its slot and keeps every
 * neighbour's number; earlier weeks show the number alone and drop it when it cannot keep
 * [AXIS_LABEL_GAP] from its neighbours. Value and axis captions are thinned out by
 * [visibleWeeklyValueLabels] and [visibleWeeklyLabelIndices] so they never read as one string; the
 * current week is always labeled. Every date box contains its own slot center and no other bar's
 * center; a date too wide for that rule falls back to the month form from the same caption, so it
 * cannot claim a neighbour's bar. Only the current week's month form may break that rule, as
 * described in [visibleWeeklyLabelBoxes]; a bar it covers gets a tick. The whole chart is announced
 * as one semantics node with [contentDescription]; pass a screen-specific summary, or use the
 * overload without it to announce every value with its unit and week caption. Canvas has no text
 * semantics. Non-finite values are ignored; an empty result draws nothing. [minBarHeight] (in
 * pixels) lifts a positive bar that a much larger neighbour would otherwise flatten; [captionValue]
 * keeps whole-number captions for counts, while fractional data passes it through unchanged.
 *
 * When [segmentsByBar] carries more than one distinct color, every bar is drawn from its segments
 * in the given order and the value caption stays the total. This covers both several places in one
 * week and places that occur in different weeks. With one distinct color the chart is drawn as
 * before.
 */
@Composable
fun WeeklyBarChart(
  bars: List<ChartPoint>,
  contentDescription: String,
  modifier: Modifier = Modifier,
  valueLabel: ((Float) -> String)? = null,
  segmentsByBar: List<List<ChartSegment>> = emptyList(),
  minBarHeight: Float = 0f,
  captionValue: (Float) -> Float = { it.roundToInt().toFloat() },
) {
  WeeklyBarChartContent(
    bars,
    contentDescription,
    valueLabel ?: rememberChartValueLabel(),
    modifier,
    segmentsByBar,
    minBarHeight,
    captionValue,
  )
}

/** Bar chart whose TalkBack description is built from [bars], [valueLabel] and their captions. */
@Composable
fun WeeklyBarChart(
  bars: List<ChartPoint>,
  modifier: Modifier = Modifier,
  valueLabel: ((Float) -> String)? = null,
  segmentsByBar: List<List<ChartSegment>> = emptyList(),
  minBarHeight: Float = 0f,
  captionValue: (Float) -> Float = { it.roundToInt().toFloat() },
) {
  val label = valueLabel ?: rememberChartValueLabel()
  val description = chartSpokenDescription(bars, label, stringResource(R.string.chart_point_spoken))
  WeeklyBarChartContent(
    bars,
    description,
    label,
    modifier,
    segmentsByBar,
    minBarHeight,
    captionValue,
  )
}

/** One colored part of a stacked bar; the caller supplies a theme color and a positive value. */
data class ChartSegment(val value: Float, val color: Color)

/** Tolerance when comparing a stack's total with the value of its bar. */
private const val STACK_EPSILON = 0.0001f

/** Rounding allowance when a caption box touches the unit's exclusion zone. */
private const val CROWD_EPSILON = 0.01f

/**
 * Segments aligned with [bars] by index, or null when the caller's data is inconsistent: every
 * stack must sum to its bar value. Non-finite bars get no segments and are skipped by the chart. A
 * single segment per bar keeps the original one-color bars.
 */
internal fun alignedStacks(
  bars: List<ChartPoint>,
  segmentsByBar: List<List<ChartSegment>>,
): List<List<ChartSegment>>? =
  if (segmentsByBar.size != bars.size) null
  else
    bars.indices
      .map { index -> stackFor(bars[index], segmentsByBar[index]) }
      .takeIf { stacks -> stacks.all { it != null } }
      ?.map { stack -> stack!! }

/** Whether the bars carry at least two distinct place colors across the whole window. */
internal fun usesPlaceColors(stacks: List<List<ChartSegment>>): Boolean =
  stacks.flatten().map { it.color }.distinct().size > 1

private fun stackFor(bar: ChartPoint, segments: List<ChartSegment>): List<ChartSegment>? =
  if (!bar.value.isFinite()) {
    emptyList()
  } else {
    segments
      .takeIf { parts -> parts.all { it.value.isFinite() && it.value >= 0f } }
      ?.filter { it.value > 0f }
      ?.takeIf { parts -> abs(parts.sumOf { it.value.toDouble() } - bar.value) <= STACK_EPSILON }
  }

@Composable
private fun WeeklyBarChartContent(
  bars: List<ChartPoint>,
  description: String,
  valueLabel: (Float) -> String,
  modifier: Modifier = Modifier,
  segmentsByBar: List<List<ChartSegment>> = emptyList(),
  minBarHeight: Float = 0f,
  captionValue: (Float) -> Float = { it.roundToInt().toFloat() },
) {
  val aligned = alignedStacks(bars, segmentsByBar)
  val indexedBars = bars.withIndex().filter { it.value.value.isFinite() }.toList()
  val finiteBars = indexedBars.map { it.value }
  if (finiteBars.isEmpty()) return
  val finiteStacks =
    aligned?.let { stacks -> indexedBars.map { stacks[it.index] } }
      ?: List(finiteBars.size) { emptyList() }
  val coloredByPlace = usesPlaceColors(finiteStacks)
  val colors = MaterialTheme.colorScheme
  val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val gap = with(density) { AppTheme.spacing.xs.toPx() }
  val axisGap = axisLabelGapPx(density)
  val valueCaptions = finiteBars.map { bar ->
    val number = formatChartValue(captionValue(bar.value), LocalConfiguration.current.locales[0])
    val withUnit = formatBarValue(bar.value, valueLabel, captionValue)
    val numberSize = measurer.measure(number, labelStyle, softWrap = false, maxLines = 1).size
    val withUnitSize = measurer.measure(withUnit, labelStyle, softWrap = false, maxLines = 1).size
    WeeklyValueCaption(
      number = number,
      withUnit = withUnit,
      numberWidth = numberSize.width.toFloat(),
      withUnitWidth = withUnitSize.width.toFloat(),
      height = withUnitSize.height.toFloat(),
    )
  }
  val valueHeight = valueCaptions.maxOf { it.height }
  val axisLabels = weeklyAxisLabels(finiteBars, measurer, labelStyle)
  val bottomInset = axisLabels.maxOf { it.height } + gap
  val topInset = valueHeight + gap

  BoxWithConstraints(modifier.aspectRatio(ASPECT_RATIO).testTag(WeeklyBarChartTags.CHART)) {
    // aspectRatio is bounded by both parent constraints and rounds to whole pixels; match the
    // measured box so bars and captions never land outside the canvas.
    val canvasWidth = with(density) { minOf(maxWidth.toPx(), maxHeight.toPx() * ASPECT_RATIO) }
    val canvasHeight =
      with(density) { minOf(canvasWidth / ASPECT_RATIO, maxHeight.toPx()) }.roundToInt().toFloat()
    val slotWidth = canvasWidth / finiteBars.size
    val barWidth = slotWidth * BAR_WIDTH_FRACTION
    val plotHeight = (canvasHeight - topInset - bottomInset).coerceAtLeast(0f)
    val heights = barHeights(finiteBars.map { it.value }, plotHeight, minBarHeight)
    // A caption whose box comes within the gap of the unit row shares that row horizontally.
    val topRowIndices =
      finiteBars.indices.filter { plotHeight - heights[it] < valueHeight + gap }.toSet()
    val valueLabels =
      weeklyValueLabels(valueCaptions, slotWidth, axisGap, canvasWidth, topRowIndices).associateBy {
        it.index
      }
    val captionBoxes =
      visibleWeeklyLabelBoxes(
        axisLabels,
        finiteBars.map { it.value },
        slotWidth,
        axisGap,
        canvasWidth,
        scaledCaptionMeasure(measurer, labelStyle),
      )
    val coveredBars = coveredBarIndices(captionBoxes, finiteBars.map { it.value }, slotWidth)
    val tickWidth = with(density) { CAPTION_TICK_WIDTH.toPx() }

    Canvas(
      Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = description },
    ) {
      finiteBars.forEachIndexed { index, bar ->
        val height = heights[index]
        val left = index * slotWidth + (slotWidth - barWidth) * HALF
        val top = topInset + plotHeight - height
        if (coloredByPlace) {
          val parts = finiteStacks[index]
          var bottom = top + height
          parts.forEach { part ->
            val partHeight = height * (part.value / bar.value)
            drawRect(
              color = part.color,
              topLeft = Offset(left, bottom - partHeight),
              size = Size(barWidth, partHeight),
            )
            bottom -= partHeight
          }
        } else {
          drawRect(
            color = if (index == finiteBars.lastIndex) colors.primary else colors.primaryContainer,
            topLeft = Offset(left, top),
            size = Size(barWidth, height),
          )
        }
        val valueLabelToDraw = valueLabels[index]
        if (bar.value > 0f && valueLabelToDraw != null) {
          val labelHeight = valueCaptions[index].height
          val y = (if (valueLabelToDraw.topRow) topInset else top) - labelHeight - gap * HALF
          drawText(
            measurer,
            valueLabelToDraw.text,
            topLeft = Offset(valueLabelToDraw.left, y),
            style = labelStyle,
            softWrap = false,
          )
        }
      }
      drawCoveredBarTicks(
        CoveredBarTicks(coveredBars, slotWidth, topInset + plotHeight, gap, tickWidth),
        colors.onSurfaceVariant,
      )
      drawWeeklyAxisCaptions(captionBoxes, measurer, labelStyle, canvasHeight)
    }

    WeeklyCaptionBounds(captionBoxes, density, canvasHeight)
  }
}

/** Measured candidates for one value caption above a weekly bar. */
internal data class WeeklyValueCaption(
  val number: String,
  val withUnit: String,
  val numberWidth: Float,
  val withUnitWidth: Float,
  val height: Float = 0f,
)

/** A value caption ready to draw; [topRow] lifts it above every bar when its unit is too wide. */
internal data class PlacedWeeklyValueLabel(
  val index: Int,
  val text: String,
  val width: Float,
  val left: Float,
  val topRow: Boolean,
)

/**
 * Value captions to draw: the [visibleWeeklyValueLabels] layout, except that the current (last)
 * week drops its unit when keeping it would crowd a neighbouring number on the same row. A unit
 * wider than its slot is fine when it has a row of its own; when a tall neighbour's number has to
 * leave its place to clear the unit, the two captions read as one value.
 */
internal fun weeklyValueLabels(
  captions: List<WeeklyValueCaption>,
  slotWidth: Float,
  minGap: Float,
  canvasWidth: Float,
  topRowIndices: Set<Int> = emptySet(),
): List<PlacedWeeklyValueLabel> {
  if (captions.isEmpty()) return visibleWeeklyValueLabels(captions, slotWidth, minGap, canvasWidth)
  val current = captions.last()
  val numberCaptions =
    captions.dropLast(1) +
      current.copy(withUnit = current.number, withUnitWidth = current.numberWidth)
  val numberOnly =
    visibleWeeklyValueLabels(numberCaptions, slotWidth, minGap, canvasWidth, topRowIndices)
  val withUnit = visibleWeeklyValueLabels(captions, slotWidth, minGap, canvasWidth, topRowIndices)
  val kept = withUnit.map { it.index }.toSet()
  val hidesNeighbour = numberOnly.any { it.index != captions.lastIndex && it.index !in kept }
  val unitOnTopRow = withUnit.firstOrNull { it.index == captions.lastIndex }?.topRow == true
  // A tall neighbour in the unit's exclusion zone is the "5 3 workouts" shape: keeping the unit has
  // taken the place of that neighbour's value. A unit on a row of its own keeps its caption.
  val unitLeft = weeklyLabelX(captions.lastIndex, current.withUnitWidth, slotWidth, canvasWidth)
  val exclusionStart = unitLeft - 2 * minGap
  val crowdsNeighbour =
    unitOnTopRow &&
      withUnit.any { label ->
        label.index != captions.lastIndex &&
          label.index in topRowIndices &&
          label.left + label.width >= exclusionStart - CROWD_EPSILON
      }
  return if (hidesNeighbour || crowdsNeighbour) numberOnly else withUnit
}

/**
 * Value captions to draw above the bars. The current (last) bar always keeps its unit; earlier bars
 * keep only the number when its width fits into [slotWidth] with [minGap] to spare. Boxes are
 * walked back from the current week and shifted left when clamping leaves less than [minGap] before
 * the next kept caption; a caption that would leave its own slot is dropped instead. When the unit
 * itself cannot fit a slot, it moves to its own top row above every bar. Captions listed in
 * [topRowIndices] reach that row, so their boxes are also kept [minGap] away from the unit. Empty
 * input produces no captions.
 */
internal fun visibleWeeklyValueLabels(
  captions: List<WeeklyValueCaption>,
  slotWidth: Float,
  minGap: Float,
  canvasWidth: Float,
  topRowIndices: Set<Int> = emptySet(),
): List<PlacedWeeklyValueLabel> {
  if (captions.isEmpty()) return emptyList()
  val last = captions.lastIndex
  val lastCaption = captions[last]
  val topRow = lastCaption.withUnitWidth + minGap > slotWidth
  val layout =
    WeeklyValueLayout(
      slotWidth,
      minGap,
      canvasWidth,
      if (topRow) weeklyLabelX(last, lastCaption.withUnitWidth, slotWidth, canvasWidth) else null,
    )
  val placed = mutableListOf<PlacedWeeklyValueLabel>()
  var nextLeft = Float.POSITIVE_INFINITY
  for (index in last downTo 0) {
    val isLast = index == last
    val caption = captions[index]
    val text = if (isLast) caption.withUnit else caption.number
    val width = if (isLast) caption.withUnitWidth else caption.numberWidth
    val sharesTopRow = !isLast && layout.topRowLeft != null && index in topRowIndices
    val left = placedValueLeft(index, width, isLast, sharesTopRow, layout, nextLeft)
    if (left != null) {
      placed.add(PlacedWeeklyValueLabel(index, text, width, left, isLast && topRow))
      if (!isLast || !topRow) nextLeft = left
    }
  }
  return placed.asReversed()
}

private data class WeeklyValueLayout(
  val slotWidth: Float,
  val minGap: Float,
  val canvasWidth: Float,
  val topRowLeft: Float?,
)

/**
 * Horizontal box of one caption: kept in its canvas, with [minGap] before the caption to its right.
 * A caption on a tallest bar shares the unit's top row, so it is kept clear of [topRowLeft] too.
 */
private fun placedValueLeft(
  index: Int,
  width: Float,
  isLast: Boolean,
  sharesTopRow: Boolean,
  layout: WeeklyValueLayout,
  nextLeft: Float,
): Float? {
  if (!isLast && width + layout.minGap > layout.slotWidth) return null
  var left = weeklyLabelX(index, width, layout.slotWidth, layout.canvasWidth)
  val limit = if (sharesTopRow) minOf(nextLeft, layout.topRowLeft!! - layout.minGap) else nextLeft
  if (left + width + layout.minGap > limit) left = limit - width - layout.minGap
  // A number pushed out of its own slot would read as the value of a neighbouring bar.
  return if (!isLast && left < index * layout.slotWidth) null else left.coerceAtLeast(0f)
}

/**
 * Indices of axis captions to draw. The step is the smallest integer at least 1 for which the
 * widest caption plus [minGap] fits into that many slots; captions are then counted back from the
 * last (current) week, which is always labeled. An empty input has no captions.
 */
internal fun weeklyLabelIndices(
  labelWidths: List<Float>,
  slotWidth: Float,
  minGap: Float,
): Set<Int> {
  if (labelWidths.isEmpty()) return emptySet()
  val last = labelWidths.lastIndex
  val requiredWidth = labelWidths.max() + minGap
  var step = 1
  while (step <= last && requiredWidth > step * slotWidth) step++
  return (last downTo 0 step step).toSet()
}

/** Left edge of a caption kept inside a canvas of [canvasWidth] pixels. */
internal fun weeklyLabelX(
  index: Int,
  width: Float,
  slotWidth: Float,
  canvasWidth: Float,
): Float {
  val maxX = (canvasWidth - width).coerceAtLeast(0f)
  return (index * slotWidth + (slotWidth - width) * HALF).coerceIn(0f, maxX)
}

/**
 * Captions actually drawn: [weeklyLabelIndices] gives the step, then captions are walked back from
 * the current week and dropped when clamping their box to the canvas leaves less than [minGap]
 * before the next kept caption. The current week is always kept. Clamping can pull the edge
 * captions toward their neighbors, so the raw step alone does not guarantee a gap.
 */
internal fun visibleWeeklyLabelIndices(
  labelWidths: List<Float>,
  slotWidth: Float,
  minGap: Float,
  canvasWidth: Float,
): Set<Int> {
  val kept = mutableSetOf<Int>()
  var nextLeft = Float.POSITIVE_INFINITY
  for (index in weeklyLabelIndices(labelWidths, slotWidth, minGap).sortedDescending()) {
    val width = labelWidths[index]
    val left = weeklyLabelX(index, width, slotWidth, canvasWidth)
    if (left + width + minGap <= nextLeft) {
      kept.add(index)
      nextLeft = left
    }
  }
  return kept
}

internal fun previewWeeklyPoints(): List<ChartPoint> =
  PREVIEW_WEEKLY_VALUES.mapIndexed { index, value ->
    ChartPoint("${index + 1}", value)
  }

@Preview(name = "Weekly attendance, light")
@Composable
private fun WeeklyBarChartLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    val minutesUnit = stringResource(R.string.dose_unit_minutes)
    val pattern = stringResource(R.string.value_with_unit)
    val locale = LocalConfiguration.current.locales[0]
    Surface {
      WeeklyBarChart(
        bars = previewWeeklyPoints(),
        valueLabel = { formatValueWithUnit(pattern, formatChartValue(it, locale), minutesUnit) },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Preview(name = "Weekly attendance, dark")
@Composable
private fun WeeklyBarChartDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    val minutesUnit = stringResource(R.string.dose_unit_minutes)
    val pattern = stringResource(R.string.value_with_unit)
    val locale = LocalConfiguration.current.locales[0]
    Surface {
      WeeklyBarChart(
        bars = previewWeeklyPoints(),
        valueLabel = { formatValueWithUnit(pattern, formatChartValue(it, locale), minutesUnit) },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}
