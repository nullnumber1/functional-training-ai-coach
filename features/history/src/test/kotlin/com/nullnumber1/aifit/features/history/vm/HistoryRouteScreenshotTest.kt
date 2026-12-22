package com.nullnumber1.aifit.features.history.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.HistoryView
import java.time.YearMonth
import java.util.Locale
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryRouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    val viewModel =
      HistoryListViewModel(
        FakeWorkouts(listOf(completedWorkout)),
        historyZone,
      )
    val hiddenProgress =
      ProgressViewModel(FakeWorkouts(emptyList()), FakeCatalog(), progressClock, progressZone)
    compose.setContent {
      AppTheme {
        Surface {
          HistoryRoute(
            viewModel = viewModel,
            progressViewModel = hiddenProgress,
            view = HistoryView.Workouts,
            onViewChange = {},
            onOpen = {},
          )
        }
      }
    }
    compose.waitForIdle()

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic workout title, formatted date and the single row count.
        val formatter = AppDateFormatter(Locale.ENGLISH)
        val date =
          requireNotNull(completedWorkout.startedAt)
            .toJavaInstant()
            .atZone(historyZone)
            .toLocalDate()
        text == completedWorkout.plan.title ||
          text == formatter.short(date) ||
          text == formatter.monthYear(YearMonth.from(date)) ||
          text == "1"
      },
    )
  }

  @Test
  fun listRoute() {
    val viewModel =
      HistoryListViewModel(
        FakeWorkouts(
          listOf(
            completedWorkout,
            generatedWorkout("future", Instant.parse("2026-12-01T03:00:00Z")),
          ),
        ),
        historyZone,
      )
    val hiddenProgress =
      ProgressViewModel(FakeWorkouts(emptyList()), FakeCatalog(), progressClock, progressZone)
    val theme = mutableStateOf(ThemeSettings())
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          HistoryRoute(
            viewModel = viewModel,
            progressViewModel = hiddenProgress,
            view = HistoryView.Workouts,
            onViewChange = {},
            onOpen = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/history_list_route_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test
  fun detailRoute() {
    val viewModel =
      HistoryDetailViewModel(
        completedWorkout.id,
        FakeWorkouts(listOf(completedWorkout)),
        FakeCatalog(),
        historyZone,
      )
    val theme = mutableStateOf(ThemeSettings())
    compose.setContent { AppTheme(theme.value) { Surface { HistoryDetailRoute(viewModel, {}) } } }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/history_detail_route_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test
  fun historyRouteWithProgressView() {
    val listViewModel = HistoryListViewModel(FakeWorkouts(listOf(completedWorkout)), historyZone)
    val progressViewModel =
      ProgressViewModel(
        FakeWorkouts(listOf(completedWorkout)),
        FakeCatalog(),
        progressClock,
        progressZone,
      )
    val theme = mutableStateOf(ThemeSettings())
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          HistoryRoute(
            viewModel = listViewModel,
            progressViewModel = progressViewModel,
            view = HistoryView.Progress,
            onViewChange = {},
            onOpen = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/history_route_progress_view_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test fun progressRoute() = captureProgress(ThemeMode.Light, "progress_route_light")

  @Test fun progressRouteDark() = captureProgress(ThemeMode.Dark, "progress_route_dark")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun progressRouteLargeFontLight() =
    captureProgress(ThemeMode.Light, "progress_route_large_font_light")

  private fun captureProgress(mode: ThemeMode, name: String) {
    val workouts =
      FakeWorkouts(
        listOf(
          weightedWorkout("w1", "2026-10-05T12:00:00Z", "squat", 80.0),
          weightedWorkout("w2", "2026-11-09T12:00:00Z", "squat", 82.5),
          weightedWorkout("w3", "2026-12-07T12:00:00Z", "squat", 85.0),
          metconWorkout(
            "m1",
            "2026-10-05T12:00:00Z",
            BlockFormat.Amrap,
            MetconResult(0, 5, 12, null, false),
          ),
          metconWorkout(
            "m2",
            "2026-12-07T12:00:00Z",
            BlockFormat.Amrap,
            MetconResult(0, 6, 3, null, false),
          ),
        ),
      )
    // No rows, so the switch shows no workout count.
    val listViewModel = HistoryListViewModel(FakeWorkouts(emptyList()), historyZone)
    val progressViewModel = ProgressViewModel(workouts, FakeCatalog(), progressClock, progressZone)
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          HistoryRoute(
            viewModel = listViewModel,
            progressViewModel = progressViewModel,
            view = HistoryView.Progress,
            onViewChange = {},
            onOpen = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
