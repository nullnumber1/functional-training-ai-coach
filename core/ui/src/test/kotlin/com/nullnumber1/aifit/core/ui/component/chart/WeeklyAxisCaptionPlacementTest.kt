package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Measures real date captions and checks that no placed box claims another week's bar. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class WeeklyAxisCaptionPlacementTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `the wide edge date keeps its month at both font scales and canvas widths`() {
    val (measurer, style, screenDensity) = measuredStyle()
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru"))
    val date = LocalDate.of(2026, 12, 14)
    val full = formatter.short(date)
    val month = formatter.month(date)
    // Only the week before the current one has workouts, as in the Progress audit.
    val bars = List(12) { index -> if (index == 10) 2f else 0f }

    listOf(1f, 2f).forEach { fontScale ->
      val density = Density(density = screenDensity, fontScale = fontScale)
      val labels = measureLabels(List(12) { full to month }, measurer, style, density)
      listOf(360f, 411f).forEach { canvasDp ->
        val canvas = with(density) { canvasDp.dp.toPx() }
        val boxes =
          visibleWeeklyLabelBoxes(labels, bars, canvas / bars.size, axisLabelGapPx(density), canvas)
        assertBoxes(boxes, bars, canvas / bars.size, canvas)
        if (fontScale == 2f && canvasDp == 411f) {
          assertEquals(month, boxes.first { it.index == 11 }.text)
        }
      }
    }
  }

  @Test
  fun `every caption keeps a month at double font scale with a bar in every week`() {
    val (measurer, style, screenDensity) = measuredStyle()
    val first = LocalDate.of(2026, 9, 21)
    val dates = List(12) { first.plusWeeks(it.toLong()) }
    listOf(Locale.ENGLISH, Locale.forLanguageTag("ru")).forEach { locale ->
      val formatter = AppDateFormatter(locale)
      val months = dates.map { formatter.month(it) }
      val labels =
        measureLabels(
          dates.map { formatter.short(it) to formatter.month(it) },
          measurer,
          style,
          Density(screenDensity, 2f),
        )
      val bars = List(12) { 4f }
      listOf(360f, 411f).forEach { canvasDp ->
        val density = Density(screenDensity, 2f)
        val canvas = with(density) { canvasDp.dp.toPx() }
        val slot = canvas / bars.size
        val boxes = visibleWeeklyLabelBoxes(labels, bars, slot, axisLabelGapPx(density), canvas)
        assertBoxes(boxes, bars, slot, canvas)
        if (canvasDp == 411f) assertTrue("no caption was kept", boxes.isNotEmpty())
        boxes.forEach { box ->
          assertTrue(
            "caption ${box.index} has no month: ${box.text}",
            months.any { box.text.contains(it) },
          )
        }
      }
    }
  }

  private fun measuredStyle(): Triple<TextMeasurer, TextStyle, Float> {
    lateinit var measurer: TextMeasurer
    lateinit var style: TextStyle
    compose.setContent {
      AppTheme {
        style = MaterialTheme.typography.labelSmall
        measurer = rememberTextMeasurer()
      }
    }
    return Triple(measurer, style, compose.density.density)
  }

  private fun measureLabels(
    forms: List<Pair<String, String>>,
    measurer: TextMeasurer,
    style: TextStyle,
    density: Density,
  ): List<WeeklyAxisLabel> = forms.map { (full, month) ->
    val measuredFull =
      measurer.measure(full, style, density = density, softWrap = false, maxLines = 1)
    val measuredMonth =
      measurer.measure(month, style, density = density, softWrap = false, maxLines = 1)
    WeeklyAxisLabel(
      text = full,
      compact = month,
      width = measuredFull.size.width.toFloat(),
      height = measuredFull.size.height.toFloat(),
      compactWidth = measuredMonth.size.width.toFloat(),
      compactHeight = measuredMonth.size.height.toFloat(),
    )
  }

  private fun assertBoxes(
    boxes: List<ChartAxisCaption>,
    bars: List<Float>,
    slot: Float,
    canvas: Float,
  ) {
    boxes.forEach { box ->
      val ownCenter = box.index * slot + slot * HALF_SLOT
      assertTrue(
        "caption ${box.index} misses its own slot center",
        box.left <= ownCenter && ownCenter <= box.left + box.width,
      )
      bars.indices
        .filter { bars[it] > 0f && it != box.index }
        .forEach { bar ->
          val barCenter = bar * slot + slot * HALF_SLOT
          assertTrue(
            "caption ${box.index} covers bar $bar",
            barCenter < box.left || barCenter > box.left + box.width,
          )
        }
      assertTrue("caption ${box.index} leaves the canvas", box.left >= 0f)
      assertTrue("caption ${box.index} leaves the canvas", box.left + box.width <= canvas + 0.01f)
    }
  }

  private companion object {
    const val HALF_SLOT = 0.5f
  }
}
