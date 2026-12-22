package com.nullnumber1.aifit.features.history.vm

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistoryView
import java.util.Locale
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The Progress view of the connected History gets its dates from the UI locale, not the process
 * default.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class ProgressRouteLocaleTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `progress chart dates come from the configuration locale`() {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.US)
    try {
      val workouts =
        FakeWorkouts(
          listOf(
            weightedWorkout("w1", "2026-11-30T12:00:00Z", "squat", 80.0),
            weightedWorkout("w2", "2026-12-07T12:00:00Z", "squat", 82.5),
          ),
        )
      val viewModel = ProgressViewModel(workouts, FakeCatalog(), progressClock, progressZone)
      val listViewModel = HistoryListViewModel(workouts, progressZone)
      compose.setContent {
        AppTheme {
          Surface {
            HistoryRoute(
              viewModel = listViewModel,
              progressViewModel = viewModel,
              view = HistoryView.Progress,
              onViewChange = {},
              onOpen = {},
            )
          }
        }
      }
      compose.waitForIdle()

      val content = viewModel.state.value as ProgressVmState.Content
      assertTrue(
        content.attendance.any { it.label == "30 нояб." && it.value > 0f },
        "Russian week caption missing from ${content.attendance.map { it.label }}",
      )
      assertTrue(content.attendance.none { it.label == "Nov 30" })
    } finally {
      Locale.setDefault(previous)
    }
  }
}
