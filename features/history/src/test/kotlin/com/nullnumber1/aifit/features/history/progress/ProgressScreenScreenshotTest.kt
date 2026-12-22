package com.nullnumber1.aifit.features.history.progress

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.PseudoLocaleAllow
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.assertTextWithinBounds
import java.time.LocalDate
import java.util.Locale
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ProgressScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    compose.setContent { AppTheme { Surface { ProgressScreen(sampleProgress, {}, {}) } } }
    compose.waitForIdle()

    assertAllTextFromResources(compose, allow = PseudoLocaleAllow.historyProgress)
  }

  @Test fun fullLight() = capture(ThemeMode.Light, sampleProgress, "progress_full_light")

  @Test fun fullDark() = capture(ThemeMode.Dark, sampleProgress, "progress_full_dark")

  @Test
  fun singlePlaceLight() =
    capture(ThemeMode.Light, singlePlaceProgress, "progress_single_place_light")

  @Test
  fun singlePlaceDark() = capture(ThemeMode.Dark, singlePlaceProgress, "progress_single_place_dark")

  @Test
  fun separatePlacesLight() =
    capture(ThemeMode.Light, separatePlacesProgress, "progress_separate_places_light")

  @Test
  fun separatePlacesDark() =
    capture(ThemeMode.Dark, separatePlacesProgress, "progress_separate_places_dark")

  @Test
  fun twoPlacesAndNoPlaceLight() =
    capture(ThemeMode.Light, twoPlacesAndNoPlaceProgress, "progress_two_places_no_place_light")

  @Test fun noPlaceLight() = capture(ThemeMode.Light, noPlaceProgress, "progress_no_place_light")

  @Test
  fun runningLight() =
    capture(
      ThemeMode.Light,
      runningProgress,
      "progress_running_light",
      scrollToChart = label(R.string.progress_running_distance),
    )

  @Test
  fun runningDark() =
    capture(
      ThemeMode.Dark,
      runningProgress,
      "progress_running_dark",
      scrollToChart = label(R.string.progress_running_distance),
    )

  @Test
  fun paceChartLight() =
    capture(
      ThemeMode.Light,
      paceWithShortRun,
      "progress_pace_chart_light",
      scrollToChart = label(R.string.progress_running_pace),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun paceChartRussianLight() = captureRussianPace(ThemeMode.Light, "progress_pace_chart_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun paceChartRussianDoubleFontLight() =
    captureRussianPace(ThemeMode.Light, "progress_pace_chart_ru_large_font_light")

  @Test
  fun repeatedRunsLight() =
    capture(
      ThemeMode.Light,
      repeatedRunsProgress,
      "progress_repeated_runs_light",
      scrollToChart = repeatedRunDescription("Riverside Park", "5 km"),
      scrollToTile = "26 min 10 s",
    )

  @Test
  fun repeatedRunsDark() =
    capture(
      ThemeMode.Dark,
      repeatedRunsProgress,
      "progress_repeated_runs_dark",
      scrollToChart = repeatedRunDescription("Riverside Park", "5 km"),
      scrollToTile = "26 min 10 s",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun repeatedRunsRussianLight() =
    captureRussianRepeated(ThemeMode.Light, "progress_repeated_runs_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun repeatedRunsRussianDoubleFontLight() =
    captureRussianRepeated(ThemeMode.Light, "progress_repeated_runs_ru_large_font_light")

  @Test
  fun repeatedRunsLongTimesLight() =
    captureLongTimes(
      ThemeMode.Light,
      "progress_repeated_runs_long_times_light",
      "Riverside Park",
      "5 km",
      "1 h 00 min",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun repeatedRunsRussianNarrowDoubleFontLight() =
    captureLongTimes(
      ThemeMode.Light,
      "progress_repeated_runs_ru_narrow_large_font_light",
      "Физкультурно-оздоровительный комплекс Заречье",
      "5 ${label(R.string.progress_running_km)}",
      "1 ч 00 мин",
    )

  @Test fun noRunningLight() = capture(ThemeMode.Light, sampleProgress, "progress_no_running_light")

  @Test fun sparseLight() = capture(ThemeMode.Light, sparseProgress, "progress_sparse_light")

  @Test fun sparseDark() = capture(ThemeMode.Dark, sparseProgress, "progress_sparse_dark")

  @Test
  fun strengthEmptyLight() =
    capture(
      ThemeMode.Light,
      strengthEmptyProgress,
      "progress_strength_empty_light",
      scrollToText = label(R.string.progress_strength_hint),
    )

  @Test
  fun strengthEmptyDark() =
    capture(
      ThemeMode.Dark,
      strengthEmptyProgress,
      "progress_strength_empty_dark",
      scrollToText = label(R.string.progress_strength_hint),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun strengthEmptyRussianLight() =
    capture(
      ThemeMode.Light,
      strengthEmptyProgress,
      "progress_strength_empty_ru_light",
      scrollToText = label(R.string.progress_strength_hint),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun strengthEmptyRussianDark() =
    capture(
      ThemeMode.Dark,
      strengthEmptyProgress,
      "progress_strength_empty_ru_dark",
      scrollToText = label(R.string.progress_strength_hint),
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun strengthEmptyLargeFontLight() =
    capture(
      ThemeMode.Light,
      strengthEmptyProgress,
      "progress_strength_empty_large_font_light",
      scrollToText = label(R.string.progress_strength_hint),
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun strengthEmptyLargeFontDark() =
    capture(
      ThemeMode.Dark,
      strengthEmptyProgress,
      "progress_strength_empty_large_font_dark",
      scrollToText = label(R.string.progress_strength_hint),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun strengthEmptyRussianLargeFontLight() =
    capture(
      ThemeMode.Light,
      strengthEmptyProgress,
      "progress_strength_empty_ru_large_font_light",
      scrollToText = label(R.string.progress_strength_hint),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun strengthEmptyRussianLargeFontDark() =
    capture(
      ThemeMode.Dark,
      strengthEmptyProgress,
      "progress_strength_empty_ru_large_font_dark",
      scrollToText = label(R.string.progress_strength_hint),
    )

  @Test fun emptyLight() = capture(ThemeMode.Light, ProgressUiState.Empty, "progress_empty_light")

  @Test fun emptyDark() = capture(ThemeMode.Dark, ProgressUiState.Empty, "progress_empty_dark")

  @Test fun errorLight() = capture(ThemeMode.Light, ProgressUiState.Error, "progress_error_light")

  @Test fun errorDark() = capture(ThemeMode.Dark, ProgressUiState.Error, "progress_error_dark")

  @Test
  fun loadingLight() = capture(ThemeMode.Light, ProgressUiState.Loading, "progress_loading_light")

  @Test
  fun loadingDark() = capture(ThemeMode.Dark, ProgressUiState.Loading, "progress_loading_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFontLight() = capture(ThemeMode.Light, sampleProgress, "progress_large_font_light")

  @Test
  fun metconsLight() =
    capture(
      ThemeMode.Light,
      sampleProgress,
      "progress_metcons_light",
      scrollToChart = label(R.string.progress_metcon_description, "Thruster"),
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFontMetconsLight() =
    capture(
      ThemeMode.Light,
      sampleProgress,
      "progress_large_font_metcons_light",
      scrollToChart = label(R.string.progress_metcon_description, "Thruster"),
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = captureRussian(ThemeMode.Light, "progress_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFontLight() = captureRussian(ThemeMode.Light, "progress_ru_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLongLight() = captureRussianLong(ThemeMode.Light, "progress_ru_long_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLongDoubleFontLight() =
    captureRussianLong(ThemeMode.Light, "progress_ru_long_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianSparseLight() = captureRussianSparse(ThemeMode.Light, "progress_ru_sparse_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianSparseDoubleFontLight() =
    captureRussianSparse(ThemeMode.Light, "progress_ru_sparse_large_font_light")

  private fun captureRussianSparse(mode: ThemeMode, name: String) {
    val state =
      sparseProgress.copy(
        exercises = listOf(sparseProgress.exercises.first().copy(name = "Становая тяга")),
      )
    capture(mode, state, name)
    assertTextWithinBounds(compose)
  }

  private fun captureRussianLong(mode: ThemeMode, name: String) {
    capture(mode, russianLongProgress(), name)
    assertTextWithinBounds(compose)
  }

  /** Real Russian chrome and data, with the longest exercise and metcon names. */
  private fun russianLongProgress(): ProgressUiState.Content {
    val outdoors = PlaceLabel.Named("Дом")
    return sampleProgress.copy(
      attendanceByPlace =
        sampleProgress.attendanceByPlace.map { week ->
          week.copy(
            byPlace =
              week.byPlace.map { part ->
                if (part.place is PlaceLabel.Named) part.copy(place = outdoors, key = outdoors.key)
                else part
              },
          )
        },
      exercises =
        listOf(
          sampleProgress.exercises
            .first()
            .copy(
              name = "Приседание со штангой в глубоком седе",
              topKg =
                listOf(
                  ChartPoint("Сен", 80f),
                  ChartPoint("Окт", 82.5f),
                  ChartPoint("Ноя", 85f),
                  ChartPoint("Дек", 87.5f),
                ),
            ),
          sampleProgress.exercises.last().copy(name = "Жим лёжа узким хватом"),
        ),
      metcons =
        listOf(
          sampleProgress.metcons
            .first()
            .copy(
              exercises =
                listOf(
                  MetconExerciseUi("burpee", "Берпи"),
                  MetconExerciseUi("row", "Гребля на гребном тренажёре"),
                ),
            ),
          sampleProgress.metcons
            .last()
            .copy(exercises = listOf(MetconExerciseUi("thruster", "Трастер с гантелями"))),
        ),
    )
  }

  private fun captureRussian(mode: ThemeMode, name: String) {
    capture(mode, sampleProgress, name)
    assertTextWithinBounds(compose)
  }

  private fun captureRussianPace(mode: ThemeMode, name: String) {
    capture(mode, paceWithShortRun, name, scrollToChart = label(R.string.progress_running_pace))
    assertTextWithinBounds(compose)
  }

  /** The longest realistic place name keeps the card title readable at double font scale. */
  private fun captureRussianRepeated(mode: ThemeMode, name: String) {
    val place = "Физкультурно-оздоровительный комплекс Заречье"
    val distance = "5 ${label(R.string.progress_running_km)}"
    val running = requireNotNull(repeatedRunsProgress.running)
    val repeated = running.repeated.first().copy(place = PlaceLabel.Named(place))
    val state = repeatedRunsProgress.copy(running = running.copy(repeated = listOf(repeated)))
    capture(
      mode,
      state,
      name,
      scrollToChart = repeatedRunDescription(place, distance),
      scrollToTile = "26 мин 10 с",
    )
    assertTextWithinBounds(compose)
  }

  /** Hour-long times cannot fit side by side; both stacked tiles stay in the reference. */
  private fun captureLongTimes(
    mode: ThemeMode,
    name: String,
    place: String,
    distance: String,
    bestTime: String,
  ) {
    val running = requireNotNull(repeatedRunsProgress.running)
    val dates = AppDateFormatter(Locale.getDefault())
    val repeated =
      running.repeated
        .first()
        .copy(
          place = PlaceLabel.Named(place),
          points =
            listOf(
              ChartPoint(dates.short(LocalDate.of(2026, 11, 2)), 3_600f),
              ChartPoint(dates.short(LocalDate.of(2026, 12, 7)), 3_725f),
            ),
          latestSec = 3_725,
          bestSec = 3_600,
        )
    val state = repeatedRunsProgress.copy(running = running.copy(repeated = listOf(repeated)))
    capture(
      mode,
      state,
      name,
      scrollToChart = repeatedRunDescription(place, distance),
      scrollToTile = bestTime,
    )
    assertTextWithinBounds(compose)
  }

  private fun repeatedRunDescription(place: String, distance: String): String =
    label(R.string.progress_repeated_run_results, place, distance)

  private fun capture(
    mode: ThemeMode,
    state: ProgressUiState,
    name: String,
    scrollToChart: String? = null,
    scrollToTile: String? = null,
    scrollToText: String? = null,
  ) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { Surface { ProgressScreen(state, {}, {}) } } }
    if (scrollToChart != null)
      compose.onNodeWithContentDescription(scrollToChart, substring = true).performScrollTo()
    // The first card's caption is the first match; other cards repeat the same caption.
    if (scrollToTile != null) compose.onNodeWithContentDescription(scrollToTile).performScrollTo()
    if (scrollToText != null) compose.onNodeWithText(scrollToText).performScrollTo()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
