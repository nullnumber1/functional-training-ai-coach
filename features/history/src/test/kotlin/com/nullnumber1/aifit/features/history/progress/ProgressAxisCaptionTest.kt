package com.nullnumber1.aifit.features.history.progress

import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Rect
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
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import java.time.LocalDate
import java.util.Locale
import org.junit.Assert.assertEquals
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
  fun `the current week is labeled and clears the previous week bar at 411 dp`() {
    val layout = renderAuditCase()

    val current = layout.current
    assertTrue("current week unlabeled", current != null)
    assertTrue(
      "the current caption misses its own slot center",
      layout.slotCenter(11) in current!!.left..current.right,
    )
    layout.captions.forEach { box ->
      assertTrue(
        "a caption covers the previous week's bar center ${layout.slotCenter(10)}",
        box.right < layout.slotCenter(10) || box.left > layout.slotCenter(10),
      )
    }
    layout.assertNoOverlap()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `the current week keeps its month at the right edge at 360 dp`() {
    val layout = renderAuditCase()

    val current = layout.current
    assertTrue("current week unlabeled", current != null)
    assertTrue(
      "the current caption misses its own slot center",
      layout.slotCenter(11) in current!!.left..current.right,
    )
    assertEquals("not end-aligned to the chart", layout.chartRight, current.right, 1f)
    // No room for the month between the previous bar and the edge: that week loses its caption.
    if (current.left <= layout.slotCenter(10)) {
      assertTrue("the covered week has a caption", layout.captionOf(10) == null)
    }
    layout.assertNoOverlap()
  }

  private class AxisLayout(
    val chartLeft: Float,
    val chartRight: Float,
    val captions: List<Rect>,
    val byIndex: Map<Int, Rect>,
  ) {
    val current: Rect?
      get() = byIndex[11]

    fun captionOf(index: Int): Rect? = byIndex[index]

    fun slotCenter(index: Int): Float = chartLeft + (chartRight - chartLeft) / 12f * (index + 0.5f)

    fun assertNoOverlap() {
      captions
        .sortedBy { it.left }
        .zipWithNext()
        .forEach { (left, right) ->
          assertTrue("captions overlap: $left and $right", left.right < right.left)
        }
    }
  }

  private fun renderAuditCase(): AxisLayout {
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru"))
    val first = LocalDate.of(2026, 9, 28)
    val attendance =
      List(12) { index ->
        val week = first.plusWeeks(index.toLong())
        ChartPoint(formatter.short(week), if (index == 10) 2f else 0f, formatter.month(week))
      }
    val state = sampleProgress.copy(attendance = attendance, attendanceByPlace = emptyList())
    compose.setContent {
      AppTheme {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Progress,
            onSelectView = {},
            listState = HistoryListUiState.Loading,
            progressState = state,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }

    compose.onNodeWithTag(WeeklyBarChartTags.CHART).performScrollTo()
    val chart = compose.onNodeWithTag(WeeklyBarChartTags.CHART).getBoundsInRoot()
    val byIndex =
      (0 until 12)
        .mapNotNull { index ->
          compose
            .onAllNodesWithTag(WeeklyBarChartTags.axisCaption(index))
            .fetchSemanticsNodes()
            .singleOrNull()
            ?.let { index to it.boundsInRoot }
        }
        .toMap()
    return with(compose.density) {
      AxisLayout(chart.left.toPx(), chart.right.toPx(), byIndex.values.toList(), byIndex)
    }
  }
}
