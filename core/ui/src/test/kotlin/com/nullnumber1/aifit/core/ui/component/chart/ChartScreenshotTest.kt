package com.nullnumber1.aifit.core.ui.component.chart

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import java.time.LocalDate
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private val WEEK_DATES =
  listOf(
    "Sep 21",
    "Sep 28",
    "Oct 5",
    "Oct 12",
    "Oct 19",
    "Oct 26",
    "Nov 2",
    "Nov 9",
    "Nov 16",
    "Nov 23",
    "Nov 30",
    "Dec 7",
  )

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ChartScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun weightGainLight() =
    captureLine(ThemeMode.Light, previewLinePoints(), "line_weight_gain_light")

  @Test
  fun weightGainDark() = captureLine(ThemeMode.Dark, previewLinePoints(), "line_weight_gain_dark")

  @Test
  fun flatLineLight() =
    captureLine(ThemeMode.Light, List(8) { ChartPoint("${it + 1}", 62f) }, "line_flat_light")

  @Test
  fun flatLineDark() =
    captureLine(ThemeMode.Dark, List(8) { ChartPoint("${it + 1}", 62f) }, "line_flat_dark")

  @Test
  fun singlePointLight() =
    captureLine(ThemeMode.Light, listOf(ChartPoint("1", 62f)), "line_single_light")

  @Test
  fun singlePointDark() =
    captureLine(ThemeMode.Dark, listOf(ChartPoint("1", 62f)), "line_single_dark")

  @Test fun weeklyAttendanceLight() = captureBars(ThemeMode.Light, "bars_weekly_light")

  @Test fun weeklyAttendanceDark() = captureBars(ThemeMode.Dark, "bars_weekly_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun weeklyAttendanceLargeFontLight() =
    captureBars(ThemeMode.Light, "bars_weekly_font_scale_2_light", weeklyDatePoints())

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun weeklyAttendanceLargeFontTallNeighbourLight() =
    captureBars(
      ThemeMode.Light,
      "bars_weekly_font_scale_2_tall_neighbour_light",
      weeklyDatePoints().mapIndexed { index, point ->
        if (index == 10) point.copy(value = 9f) else point
      },
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun weeklyAttendanceLargeFontWideValuesLight() =
    captureBars(
      ThemeMode.Light,
      "bars_weekly_font_scale_2_wide_values_light",
      weeklyDatePoints().mapIndexed { index, point ->
        when (index) {
          5 -> point.copy(value = 120f)
          11 -> point.copy(value = 95f)
          else -> point.copy(value = 4f)
        }
      },
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun weeklyAttendanceLargeFontAdjacentWideValuesLight() =
    captureBars(
      ThemeMode.Light,
      "bars_weekly_font_scale_2_adjacent_wide_values_light",
      weeklyDatePoints().mapIndexed { index, point ->
        when (index) {
          10 -> point.copy(value = 120f)
          11 -> point.copy(value = 119f)
          else -> point.copy(value = 4f)
        }
      },
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun weeklyAttendanceLargeFontNarrowEn() =
    captureBars(
      ThemeMode.Light,
      "bars_weekly_font_scale_2_narrow_en_light",
      weeklyDatePoints(),
      CHART_WIDTH,
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun weeklyAttendanceLargeFontNarrowRu() =
    captureBars(
      ThemeMode.Light,
      "bars_weekly_font_scale_2_narrow_ru_light",
      weeklyRuDatePoints(),
      CHART_WIDTH,
    )

  @Test
  fun attendanceSampleLight() =
    captureWorkoutBars(
      ThemeMode.Light,
      "bars_attendance_sample_light",
      sampleAttendanceBars(),
      "workouts",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun attendanceSampleRuLight() =
    captureWorkoutBars(
      ThemeMode.Light,
      "bars_attendance_sample_ru_light",
      sampleAttendanceBars(ru = true),
      "тренировки",
      Locale.forLanguageTag("ru"),
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun attendanceSampleLargeFontLight() =
    captureWorkoutBars(
      ThemeMode.Light,
      "bars_attendance_sample_font_scale_2_light",
      sampleAttendanceBars(),
      "workouts",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun attendanceSampleRuLargeFontLight() =
    captureWorkoutBars(
      ThemeMode.Light,
      "bars_attendance_sample_font_scale_2_ru_light",
      sampleAttendanceBars(ru = true),
      "тренировки",
      Locale.forLanguageTag("ru"),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun edgeMonthRu411() =
    captureEdgeCase("bars_edge_month_font_scale_2_ru_411_light", ru = true, ISLAND_411)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun edgeMonthRu360() =
    captureEdgeCase("bars_edge_month_font_scale_2_ru_360_light", ru = true, ISLAND_360)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun edgeMonthEn411() =
    captureEdgeCase("bars_edge_month_font_scale_2_en_411_light", ru = false, ISLAND_411)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun edgeMonthEn360() =
    captureEdgeCase("bars_edge_month_font_scale_2_en_360_light", ru = false, ISLAND_360)

  /** The Progress audit case: only the week before the current one has workouts. */
  private fun captureEdgeCase(name: String, ru: Boolean, width: Dp) {
    val formatter = AppDateFormatter(if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH)
    val first = LocalDate.of(2026, 9, 28)
    val bars =
      List(12) { index ->
        val week = first.plusWeeks(index.toLong())
        ChartPoint(formatter.short(week), if (index == 10) 2f else 0f, formatter.month(week))
      }
    captureWorkoutBars(
      ThemeMode.Light,
      name,
      bars,
      if (ru) "тренировки" else "workouts",
      if (ru) Locale.forLanguageTag("ru") else Locale.ENGLISH,
      width,
    )
  }

  private fun weeklyDatePoints(): List<ChartPoint> =
    previewWeeklyPoints().mapIndexed { index, point ->
      ChartPoint(WEEK_DATES[index], point.value, enMonth(index))
    }

  private fun weeklyRuDatePoints(): List<ChartPoint> {
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru"))
    val first = LocalDate.of(2026, 9, 21)
    return previewWeeklyPoints().mapIndexed { index, point ->
      ChartPoint(
        formatter.short(first.plusWeeks(index.toLong())),
        point.value,
        formatter.month(first.plusWeeks(index.toLong())),
      )
    }
  }

  private fun enMonth(index: Int): String =
    AppDateFormatter(Locale.ENGLISH).month(FIRST_DATE.plusWeeks(index.toLong()))

  /** Sample attendance: week 10 is one of the tallest, the current week 12 is shorter. */
  private fun sampleAttendanceBars(ru: Boolean = false): List<ChartPoint> {
    val formatter = AppDateFormatter(Locale.forLanguageTag("ru"))
    val first = LocalDate.of(2026, 9, 21)
    return listOf(2f, 3f, 0f, 4f, 3f, 5f, 2f, 4f, 3f, 5f, 4f, 3f).mapIndexed { index, value ->
      val week = first.plusWeeks(index.toLong())
      val label = if (ru) formatter.short(week) else WEEK_DATES[index]
      ChartPoint(label, value, if (ru) formatter.month(week) else enMonth(index))
    }
  }

  /** Narrow island width: the unit has to clear a tall week 10 without joining its number. */
  private fun captureWorkoutBars(
    mode: ThemeMode,
    name: String,
    bars: List<ChartPoint>,
    unit: String,
    locale: Locale = Locale.ENGLISH,
    width: Dp = CHART_WIDTH,
  ) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          WeeklyBarChart(
            bars = bars,
            valueLabel = { "${formatChartValue(it, locale)} $unit" },
            modifier = Modifier.width(width),
          )
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun captureLine(mode: ThemeMode, points: List<ChartPoint>, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        val kgUnit = stringResource(R.string.dose_unit_kg)
        Surface {
          LineChart(
            points = points,
            valueLabel = { "${formatChartValue(it, Locale.ENGLISH)} $kgUnit" },
            modifier = Modifier.fillMaxWidth(),
          )
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun captureBars(
    mode: ThemeMode,
    name: String,
    bars: List<ChartPoint> = previewWeeklyPoints(),
    width: Dp? = null,
  ) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        val minutesUnit = stringResource(R.string.dose_unit_minutes)
        Surface {
          WeeklyBarChart(
            bars = bars,
            valueLabel = { "${formatChartValue(it, Locale.ENGLISH)} $minutesUnit" },
            modifier = if (width != null) Modifier.width(width) else Modifier.fillMaxWidth(),
          )
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private companion object {
    /** Chart width inside an island at 411 dp, where the date captions are tightest. */
    val CHART_WIDTH = 320.dp

    /** Attendance chart width on the Progress tab of a 411 dp and a 360 dp wide screen. */
    val ISLAND_411 = 347.dp
    val ISLAND_360 = 296.dp
    val FIRST_DATE = LocalDate.of(2026, 9, 21)
  }
}
