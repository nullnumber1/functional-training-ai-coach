package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Measures the real edge date caption and checks that no placed box claims another week's bar. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class WeeklyAxisCaptionPlacementTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `the wide edge date stays on its own week at both font scales and canvas widths`() {
    lateinit var measurer: TextMeasurer
    lateinit var style: TextStyle
    compose.setContent {
      AppTheme {
        style = MaterialTheme.typography.labelSmall
        measurer = rememberTextMeasurer()
      }
    }
    val screenDensity = compose.density.density
    // Only the week before the current one has workouts, as in the Progress audit.
    val bars = List(12) { index -> if (index == 10) 2f else 0f }
    val date = "14 дек."

    listOf(1f, 2f).forEach { fontScale ->
      val density = Density(density = screenDensity, fontScale = fontScale)
      val labels = measuredDateLabels(date, measurer, style, density)
      listOf(360f, 411f).forEach { canvasDp ->
        val canvas = with(density) { canvasDp.dp.toPx() }
        val slot = canvas / bars.size
        val boxes = visibleWeeklyLabelBoxes(labels, bars, slot, axisLabelGapPx(density), canvas)
        assertBoxes(boxes, bars, slot, canvas, fontScale)
      }
    }
  }

  private fun measuredDateLabels(
    date: String,
    measurer: TextMeasurer,
    style: TextStyle,
    density: Density,
  ): List<WeeklyAxisLabel> {
    val full = measurer.measure(date, style, density = density, softWrap = false, maxLines = 1)
    val compactText = compactWeekLabel(date)
    val compact =
      measurer.measure(compactText, style, density = density, softWrap = false, maxLines = 1)
    return List(12) {
      WeeklyAxisLabel(
        text = date,
        compact = compactText,
        width = full.size.width.toFloat(),
        height = full.size.height.toFloat(),
        compactWidth = compact.size.width.toFloat(),
        compactHeight = compact.size.height.toFloat(),
      )
    }
  }

  private fun assertBoxes(
    boxes: List<ChartAxisCaption>,
    bars: List<Float>,
    slot: Float,
    canvas: Float,
    fontScale: Float,
  ) {
    assertTrue("current week is not marked", boxes.any { it.index == bars.lastIndex })
    if (fontScale == 2f) {
      assertEquals("14", boxes.first { it.index == bars.lastIndex }.text)
    }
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
      assertTrue(
        "caption ${box.index} leaves the canvas",
        box.left + box.width <= canvas + 0.01f,
      )
    }
  }

  private companion object {
    const val HALF_SLOT = 0.5f
  }
}
