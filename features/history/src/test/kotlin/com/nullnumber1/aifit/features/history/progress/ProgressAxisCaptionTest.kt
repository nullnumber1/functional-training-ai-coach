package com.nullnumber1.aifit.features.history.progress

import androidx.compose.material3.Surface
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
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
  fun `current week caption stays clear of the previous week bar`() {
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru"))
    val first = LocalDate.of(2026, 9, 28)
    val attendance =
      List(12) { index ->
        val week = first.plusWeeks(index.toLong())
        ChartPoint(formatter.short(week), if (index == 10) 2f else 0f, formatter.month(week))
      }
    val state = sampleProgress.copy(attendance = attendance, attendanceByPlace = emptyList())
    compose.setContent { AppTheme { Surface { ProgressScreen(state, {}, {}) } } }

    val currentCaption = compose.onNodeWithTag(WeeklyBarChartTags.axisCaption(11))
    currentCaption.performScrollTo()
    val chart = compose.onNodeWithTag(WeeklyBarChartTags.CHART).getBoundsInRoot()
    val caption = currentCaption.getBoundsInRoot()
    val slot = (chart.right - chart.left) / 12
    val ownLeft = chart.left + slot * 11
    val ownRight = chart.left + slot * 12
    val captionCenter = (caption.left + caption.right) / 2
    assertTrue(
      "caption center $captionCenter is outside its own slot $ownLeft..$ownRight",
      captionCenter >= ownLeft && captionCenter <= ownRight,
    )
    val slotCenter = (ownLeft + ownRight) / 2
    assertTrue(
      "slot center $slotCenter is outside the caption $caption",
      slotCenter >= caption.left && slotCenter <= caption.right,
    )
    val previousBarCenter = chart.left + slot * 10.5f
    assertTrue(
      "caption covers the previous week's bar center $previousBarCenter",
      caption.right <= previousBarCenter || caption.left >= previousBarCenter,
    )
  }
}
