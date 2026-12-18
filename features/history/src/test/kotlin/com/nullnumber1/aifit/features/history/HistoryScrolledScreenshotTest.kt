package com.nullnumber1.aifit.features.history

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.list.HistoryRowUi
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.sampleProgress
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Scrolled History goldens: the top edge fades under the pinned switch at both text scales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryScrolledScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun workoutsScrolledLight() = workouts(ThemeMode.Light, "history_workouts_scrolled_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun workoutsScrolledLargeFontLight() =
    workouts(ThemeMode.Light, "history_workouts_scrolled_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun workoutsScrolledRussianLight() =
    workouts(ThemeMode.Light, "history_workouts_scrolled_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun workoutsScrolledRussianLargeFontLight() =
    workouts(ThemeMode.Light, "history_workouts_scrolled_ru_large_font_light")

  @Test fun progressScrolledLight() = progress(ThemeMode.Light, "history_progress_scrolled_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun progressScrolledLargeFontLight() =
    progress(ThemeMode.Light, "history_progress_scrolled_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun progressScrolledRussianLight() =
    progress(ThemeMode.Light, "history_progress_scrolled_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun progressScrolledRussianLargeFontLight() =
    progress(ThemeMode.Light, "history_progress_scrolled_ru_large_font_light")

  private fun workouts(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    val listScroll = LazyListState()
    compose.setContent {
      AppTheme(settings.value) {
        HistorySwitcherScreen(
          view = HistoryView.Workouts,
          onSelectView = {},
          listState = HistoryListUiState.Content(manyRows()),
          progressState = ProgressUiState.Loading,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
          listScrollState = listScroll,
        )
      }
    }
    compose.onNode(hasScrollAction()).performScrollToNode(hasText("Workout 25"))
    capture(name, settings)
  }

  private fun progress(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    val progressScroll = ScrollState(0)
    compose.setContent {
      AppTheme(settings.value) {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = sampleProgress,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
          progressScrollState = progressScroll,
        )
      }
    }
    compose.onNodeWithText("Thruster").performScrollTo()
    capture(name, settings)
  }

  private fun capture(
    name: String,
    settings: MutableState<ThemeSettings>,
  ) {
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  /** Enough rows for several cards to sit under the switch at the capture window height. */
  private fun manyRows(): List<HistoryRowUi> =
    List(30) { index ->
      HistoryRowUi(
        id = "row-$index",
        date = LocalDate.of(2026, 12, 28).minusDays(index.toLong()),
        title = "Workout $index",
        durationMinutes = 45,
        blockKinds = listOf(BlockKind.Strength),
        effort = 7,
        status = WorkoutStatus.Completed,
      )
    }
}
