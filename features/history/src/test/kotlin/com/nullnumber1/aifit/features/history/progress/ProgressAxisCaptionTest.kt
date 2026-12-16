package com.nullnumber1.aifit.features.history.progress

import androidx.compose.material3.Surface
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.component.chart.WeeklyBarChartTags
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The audit case: only the week before the current one has workouts, ru, double font scale. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
class ProgressAxisCaptionTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `no axis caption claims the previous week bar`() {
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru"))
    val first = LocalDate.of(2026, 9, 28)
    val attendance =
      List(12) { index ->
        val week = first.plusWeeks(index.toLong())
        ChartPoint(formatter.short(week), if (index == 10) 2f else 0f, formatter.month(week))
      }
    val state = sampleProgress.copy(attendance = attendance, attendanceByPlace = emptyList())
    compose.setContent { AppTheme { Surface { ProgressScreen(state, {}, {}) } } }

    compose.onNodeWithTag(WeeklyBarChartTags.CHART).performScrollTo()
    val chartBounds = compose.onNodeWithTag(WeeklyBarChartTags.CHART).getBoundsInRoot()
    val (chartLeft, chartRight) =
      with(compose.density) { chartBounds.left.toPx() to chartBounds.right.toPx() }
    val slot = (chartRight - chartLeft) / 12f
    val barCenter = chartLeft + slot * 10.5f
    val captions =
      (0 until 12).flatMap { index ->
        compose.onAllNodesWithTag(WeeklyBarChartTags.axisCaption(index)).fetchSemanticsNodes()
      }
    assertTrue("no axis caption was drawn", captions.isNotEmpty())
    captions.forEach { caption ->
      val box = caption.boundsInRoot
      assertTrue(
        "a caption covers the previous week's bar center $barCenter",
        box.right <= barCenter || box.left >= barCenter,
      )
    }

    val current =
      compose.onAllNodesWithTag(WeeklyBarChartTags.axisCaption(11)).fetchSemanticsNodes()
    // A month form that cannot be placed is dropped rather than drawn over the bar.
    if (current.isNotEmpty()) {
      val box = current.first().boundsInRoot
      val slotCenter = chartLeft + slot * 11.5f
      assertTrue("slot center is outside the caption box", slotCenter in box.left..box.right)
      val captionCenter = (box.left + box.right) / 2f
      assertTrue(
        "caption center is outside its own slot",
        captionCenter in (chartLeft + slot * 11)..(chartLeft + slot * 12),
      )
    }
  }
}
