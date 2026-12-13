package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.formatValueWithUnit
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings

private const val ASPECT_RATIO = 16f / 9f
private const val HALF = 0.5f
private const val DOT_RADIUS_FACTOR = 1.5f
private const val LABEL_GAP_FACTOR = 2f
private val PREVIEW_LINE_VALUES = listOf(60f, 60.5f, 61f, 62f, 61.5f, 62.3f, 63f, 66f)

/**
 * A line over evenly spaced points: the value axis is labeled with min and max on the left, the
 * first and the last point are labeled below. When both captions cannot fit side by side (long
 * value labels at a large font scale), only the last point keeps its caption. [valueLabel] formats
 * the value axis, so numeric captions carry their unit. The whole chart is announced as one
 * semantics node with [contentDescription]; pass a screen-specific summary, or use the overload
 * without it to announce every value with its unit and axis caption. Canvas has no text semantics.
 * Non-finite values are ignored; an empty result draws nothing (the screen owns the empty state).
 */
@Composable
fun LineChart(
  points: List<ChartPoint>,
  contentDescription: String,
  modifier: Modifier = Modifier,
  valueLabel: ((Float) -> String)? = null,
) {
  LineChartContent(points, contentDescription, valueLabel ?: rememberChartValueLabel(), modifier)
}

/**
 * Line chart whose TalkBack description is built from [points], [valueLabel] and their captions.
 */
@Composable
fun LineChart(
  points: List<ChartPoint>,
  modifier: Modifier = Modifier,
  valueLabel: ((Float) -> String)? = null,
) {
  val label = valueLabel ?: rememberChartValueLabel()
  val description =
    chartSpokenDescription(points, label, stringResource(R.string.chart_point_spoken))
  LineChartContent(points, description, label, modifier)
}

@Composable
private fun LineChartContent(
  points: List<ChartPoint>,
  description: String,
  valueLabel: (Float) -> String,
  modifier: Modifier = Modifier,
) {
  val finitePoints = points.filter { it.value.isFinite() }
  if (finitePoints.isEmpty()) return
  val colors = MaterialTheme.colorScheme
  val labelStyle = MaterialTheme.typography.labelSmall.copy(color = colors.onSurfaceVariant)
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val gap = with(density) { AppTheme.spacing.xs.toPx() }
  val strokeWidth = with(density) { AppTheme.spacing.xxs.toPx() }
  val values = finitePoints.map { it.value }
  val min = values.min()
  val max = values.max()
  val minText = valueLabel(min)
  val maxText = valueLabel(max)
  val minLabel = measurer.measure(minText, labelStyle)
  val maxLabel = measurer.measure(maxText, labelStyle)
  val leftInset = maxOf(minLabel.size.width, maxLabel.size.width) + gap * LABEL_GAP_FACTOR
  val topInset = maxLabel.size.height * HALF + gap
  val firstLabel = measurer.measure(finitePoints.first().label, labelStyle)
  val lastLabel = measurer.measure(finitePoints.last().label, labelStyle)
  val bottomInset = maxOf(firstLabel.size.height, lastLabel.size.height) + gap

  Box(
    modifier.aspectRatio(ASPECT_RATIO).clearAndSetSemantics {
      this.contentDescription = description
    },
  ) {
    Canvas(Modifier.fillMaxSize()) {
      val plotWidth = (size.width - leftInset - gap).coerceAtLeast(0f)
      val plotHeight = (size.height - topInset - bottomInset).coerceAtLeast(0f)
      val positions =
        linePositions(values, plotWidth, plotHeight).map { it + Offset(leftInset, topInset) }

      drawPoints(
        points = positions,
        color = colors.primary,
        strokeWidth = strokeWidth,
        cap = StrokeCap.Round,
        pointMode = PointMode.Polygon,
      )
      positions.forEach {
        drawCircle(colors.primary, radius = strokeWidth * DOT_RADIUS_FACTOR, center = it)
      }

      if (min == max) {
        val measured = measurer.measure(maxText, labelStyle)
        drawText(
          measurer,
          maxText,
          topLeft = Offset(0f, topInset + plotHeight * HALF - measured.size.height * HALF),
          style = labelStyle,
        )
      } else {
        drawText(
          measurer,
          maxText,
          topLeft = Offset(0f, topInset - maxLabel.size.height * HALF),
          style = labelStyle,
        )
        drawText(
          measurer,
          minText,
          topLeft = Offset(0f, topInset + plotHeight - minLabel.size.height * HALF),
          style = labelStyle,
        )
      }
      val labelY = size.height - firstLabel.size.height
      if (finitePoints.size == 1) {
        drawText(
          measurer,
          finitePoints.first().label,
          topLeft = Offset(leftInset + (plotWidth - firstLabel.size.width) * HALF, labelY),
          style = labelStyle,
        )
      } else if (
        !fitsBothCaptions(
          plotWidth,
          firstLabel.size.width.toFloat(),
          lastLabel.size.width.toFloat(),
          gap,
        )
      ) {
        // Only the latest point stays captioned when the two captions would overlap.
        drawText(
          measurer,
          finitePoints.last().label,
          topLeft = Offset(leftInset + plotWidth - lastLabel.size.width, labelY),
          style = labelStyle,
        )
      } else {
        drawText(
          measurer,
          finitePoints.first().label,
          topLeft = Offset(leftInset, labelY),
          style = labelStyle,
        )
        drawText(
          measurer,
          finitePoints.last().label,
          topLeft = Offset(leftInset + plotWidth - lastLabel.size.width, labelY),
          style = labelStyle,
        )
      }
    }
  }
}

internal fun previewLinePoints(): List<ChartPoint> =
  PREVIEW_LINE_VALUES.mapIndexed { index, value ->
    ChartPoint("${index + 1}", value)
  }

@Preview(name = "Weight gain, light")
@Composable
private fun LineChartLightPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    val kgUnit = stringResource(R.string.dose_unit_kg)
    val pattern = stringResource(R.string.value_with_unit)
    val locale = LocalConfiguration.current.locales[0]
    Surface {
      LineChart(
        points = previewLinePoints(),
        valueLabel = { formatValueWithUnit(pattern, formatChartValue(it, locale), kgUnit) },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Preview(name = "Weight gain, dark")
@Composable
private fun LineChartDarkPreview() {
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    val kgUnit = stringResource(R.string.dose_unit_kg)
    val pattern = stringResource(R.string.value_with_unit)
    val locale = LocalConfiguration.current.locales[0]
    Surface {
      LineChart(
        points = previewLinePoints(),
        valueLabel = { formatValueWithUnit(pattern, formatChartValue(it, locale), kgUnit) },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Preview(name = "Flat line")
@Composable
private fun LineChartFlatPreview() {
  AppTheme {
    val kgUnit = stringResource(R.string.dose_unit_kg)
    val pattern = stringResource(R.string.value_with_unit)
    val locale = LocalConfiguration.current.locales[0]
    Surface {
      LineChart(
        points = List(8) { index -> ChartPoint("${index + 1}", 62f) },
        valueLabel = { formatValueWithUnit(pattern, formatChartValue(it, locale), kgUnit) },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}

@Preview(name = "Single point")
@Composable
private fun LineChartSinglePreview() {
  AppTheme {
    val kgUnit = stringResource(R.string.dose_unit_kg)
    val pattern = stringResource(R.string.value_with_unit)
    val locale = LocalConfiguration.current.locales[0]
    Surface {
      LineChart(
        points = listOf(ChartPoint("1", 62f)),
        valueLabel = { formatValueWithUnit(pattern, formatChartValue(it, locale), kgUnit) },
        modifier = Modifier.fillMaxWidth(),
      )
    }
  }
}
