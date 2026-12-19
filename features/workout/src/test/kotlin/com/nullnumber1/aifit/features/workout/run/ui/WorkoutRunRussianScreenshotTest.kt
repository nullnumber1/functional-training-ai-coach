package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Russian-locale references of the run screen, with the longest realistic workout data. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class WorkoutRunRussianScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings())

  @Test
  fun `ru strength light`() = capture(longRussianData(sampleRunState()), "run_ru_strength_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru strength large font light`() {
    val state = longRussianData(sampleRunState())
    capture(state, "run_ru_strength_large_font_light")
    assertLongNames(state, heroShowsExercise = true)
  }

  /** The plan list replaces the duplicate exercises list in Russian as well. */
  @Test
  fun `ru run screen has no duplicate exercises list`() {
    render(sampleRunState())
    compose.onAllNodesWithText("Упражнения").assertCountEquals(0)
  }

  @Test fun `ru amrap light`() = capture(longRussianData(sampleAmrapState()), "run_ru_amrap_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru amrap large font light`() {
    val state = longRussianData(sampleAmrapState())
    render(state)
    compose.onNodeWithTag(RUN_SCROLL_VIEW_TAG).performTouchInput { swipeUp() }
    assertLongNames(state, heroShowsExercise = false)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/run_ru_amrap_large_font_light.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  @Test fun `ru for time last block light`() = capture(forTimeLast(), "run_ru_for_time_last_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru for time last block large font light`() {
    val state = forTimeLast()
    capture(state, "run_ru_for_time_last_large_font_light")
    assertLongNames(state, heroShowsExercise = false)
  }

  /** A For Time block on the last position, with an elapsed clock and no interval rounds. */
  private fun forTimeLast(): RunUiState {
    val amrap = sampleAmrapState()
    return longRussianData(
      amrap.copy(
        blockIndex = amrap.blockCount - 1,
        block = amrap.block.copy(format = BlockFormat.ForTime),
        timer =
          amrap.timer?.copy(
            remaining = FOR_TIME_ELAPSED.seconds,
            progress = FOR_TIME_PROGRESS,
            round = null,
            totalRounds = null,
            countUp = true,
          ),
        remainingMinutes = FOR_TIME_MINUTES_LEFT,
        isLastBlock = true,
        canFinishEarly = true,
      ),
    )
  }

  private fun longRussianData(state: RunUiState): RunUiState {
    val names = listOf(EXERCISE_LONG, EXERCISE_SECOND)
    val items =
      state.block.items.mapIndexed { index, item ->
        item.copy(name = names[index % names.size], nameEnglish = null)
      }
    return state.copy(title = TITLE_LONG, block = state.block.copy(items = items))
  }

  /**
   * The long title is always shown. [heroShowsExercise] is the expected hero for the case, stated
   * by the test rather than read from the production mapping: a Sets hero names the long exercise,
   * a multi-item AMRAP or For Time hero has no exercise card at all.
   */
  private fun assertLongNames(state: RunUiState, heroShowsExercise: Boolean) {
    compose.onAllNodesWithText(state.title)[0].assertExists()
    if (heroShowsExercise) {
      compose.onAllNodesWithText(EXERCISE_LONG)[0].assertExists()
    } else {
      compose.onAllNodesWithTag(RUN_EXERCISE_PAGER_TAG).assertCountEquals(0)
    }
  }

  private fun capture(state: RunUiState, name: String) {
    render(state)
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun render(state: RunUiState) {
    theme.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(theme.value) {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.waitForIdle()
  }
}

private const val TITLE_LONG = "Тренировка всего тела с длинным названием блока"
private const val EXERCISE_LONG = "Приседание со штангой на спине с длинным названием"
private const val EXERCISE_SECOND = "Румынская тяга со штангой в длинной формулировке"
private const val FOR_TIME_ELAPSED = 95
private const val FOR_TIME_PROGRESS = 0.4f
private const val FOR_TIME_MINUTES_LEFT = 2
