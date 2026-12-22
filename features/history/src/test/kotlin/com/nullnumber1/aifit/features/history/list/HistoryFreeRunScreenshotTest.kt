package com.nullnumber1.aifit.features.history.list

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import java.time.LocalDate
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Free runs with and without a log, and a run from the coach with its own title (#634). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryFreeRunScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun english() = capture("history_list_free_run_en")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun englishDoubleFont() = capture("history_list_free_run_en_double_font")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russian() = capture("history_list_free_run_ru")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFont() = capture("history_list_free_run_ru_double_font")

  private fun capture(name: String) {
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Workouts,
            onSelectView = {},
            listState = HistoryListUiState.Content(rows),
            progressState = ProgressUiState.Loading,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
      theme.value = ThemeSettings(mode = mode)
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
    }
  }

  private val rows =
    listOf(
      run("logged", 28, FREE_RUN_TITLE, SetLog(0, 0, 0, null, null, 1_500, true, 5_000.0)),
      run("unlogged", 22, FREE_RUN_TITLE, null),
      run("coach", 18, "Easy river run", null),
    )

  private fun run(id: String, day: Int, title: String, log: SetLog?) =
    HistoryRowUi(
      id = id,
      date = LocalDate.of(2026, 12, day),
      title = title,
      durationMinutes = 25,
      blockKinds = listOf(BlockKind.Metcon),
      effort = 5,
      status = WorkoutStatus.Completed,
      place = PlaceLabel.Named("Outdoors"),
      isRunSession = true,
      runLog = log,
    )
}
