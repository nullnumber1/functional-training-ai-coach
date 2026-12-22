package com.nullnumber1.aifit.features.history.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import com.nullnumber1.aifit.features.history.progress.AttendancePlaceCountUi
import com.nullnumber1.aifit.features.history.progress.AttendanceWeekUi
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val EN_QUALIFIERS = "en-w411dp-h891dp-xxhdpi"
private const val RU_QUALIFIERS = "ru-w411dp-h891dp-xxhdpi"

/**
 * Acceptance tests of #666: the longer Strength hint fits the golden matrix of en and ru, font
 * scale 1 and 2, light and dark, without clipped text or a break inside a word. Goldens themselves
 * are recorded by CI; the layout defects they would record are asserted here directly.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_QUALIFIERS)
class StrengthHintLayoutAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `hint fits in English at normal font in light`() = assertHintFits(ThemeMode.Light)

  @Test fun `hint fits in English at normal font in dark`() = assertHintFits(ThemeMode.Dark)

  @Test
  @Config(fontScale = 2f)
  fun `hint fits in English at double font in light`() = assertHintFits(ThemeMode.Light)

  @Test
  @Config(fontScale = 2f)
  fun `hint fits in English at double font in dark`() = assertHintFits(ThemeMode.Dark)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `hint fits in Russian at normal font in light`() = assertHintFits(ThemeMode.Light)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `hint fits in Russian at normal font in dark`() = assertHintFits(ThemeMode.Dark)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `hint fits in Russian at double font in light`() = assertHintFits(ThemeMode.Light)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `hint fits in Russian at double font in dark`() = assertHintFits(ThemeMode.Dark)

  private fun assertHintFits(mode: ThemeMode) {
    val hint = hint()
    assertStrengthHintNamesTwoWorkouts(hint)
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          HistorySwitcherScreen(
            view = HistoryView.Progress,
            onSelectView = {},
            listState = HistoryListUiState.Loading,
            progressState = hintOnlyProgress,
            onOpen = {},
            onSelectExercise = {},
            onRetryLoad = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.onNodeWithText(hint).performScrollTo().assertIsDisplayed()
    compose.waitForIdle()

    compose.assertLayoutInvariants(compose.onRoot())
  }

  private fun hint(): String =
    ApplicationProvider.getApplicationContext<Context>().getString(R.string.progress_strength_hint)
}

private val hintOnlyProgress =
  ProgressUiState.Content(
    attendance = listOf(ChartPoint("Dec 7", 1f)),
    attendanceByPlace =
      listOf(
        AttendanceWeekUi(
          "Dec 7",
          listOf(
            AttendancePlaceCountUi(PlaceLabel.DefaultPlace, PlaceLabel.DefaultPlace.key, 1f),
          ),
        ),
      ),
    exercises = emptyList(),
    selectedExerciseId = null,
    metcons = emptyList(),
  )
