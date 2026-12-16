package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import kotlin.test.assertEquals
import kotlin.test.assertTrue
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
    assertLongNames(state)
  }

  /** The plan list replaces the duplicate exercises list in Russian as well. */
  @Test
  fun `ru run screen has no duplicate exercises list`() {
    render(sampleRunState())
    compose.onAllNodesWithText("Упражнения").assertCountEquals(0)
  }

  @Test
  fun `ru amrap with round counter light`() =
    capture(
      longRussianData(sampleAmrapState().copy(roundsCounted = AMRAP_ROUNDS)),
      "run_ru_amrap_light",
    )

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru amrap with round counter large font light`() {
    val state = longRussianData(sampleAmrapState().copy(roundsCounted = AMRAP_ROUNDS))
    render(state)
    compose.onNodeWithTag(RUN_SCROLL_VIEW_TAG).performTouchInput { swipeUp() }
    assertLongNames(state)
    compose.onNodeWithText("раундов выполнено", useUnmergedTree = true).assertExists()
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
    assertLongNames(state)
  }

  /** The counter shows the number once: the plural label next to it has no number (PR #473). */
  @Test
  fun `ru rounds counter shows the number once`() {
    render(sampleRunState().copy(canCountRounds = true, roundsCounted = 3))
    assertTrue(
      compose.onAllNodesWithText("3", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
    )
    compose.onNodeWithText("раунда выполнено", useUnmergedTree = true).assertExists()
    assertEquals(
      0,
      compose
        .onAllNodesWithText("3 раунда", substring = true, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .size,
    )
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

  private fun assertLongNames(state: RunUiState) {
    compose.onAllNodesWithText(state.title)[0].assertExists()
    compose.onAllNodesWithText(EXERCISE_LONG)[0].assertExists()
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
private const val AMRAP_ROUNDS = 12
private const val FOR_TIME_ELAPSED = 95
private const val FOR_TIME_PROGRESS = 0.4f
private const val FOR_TIME_MINUTES_LEFT = 2
