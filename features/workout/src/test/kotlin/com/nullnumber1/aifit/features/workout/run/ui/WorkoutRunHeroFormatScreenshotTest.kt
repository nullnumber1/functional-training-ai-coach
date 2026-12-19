package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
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

/**
 * Run goldens of the hero rule beyond AMRAP and For Time: multi-item Intervals and Tabata have no
 * current exercise and show no card, a single-item AMRAP knows its exercise and keeps it.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunHeroFormatScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Test
  fun intervalsLight() =
    capture(intervalState(BlockFormat.Intervals), "run_intervals_light", showsExercise = false)

  @Test
  fun tabataLight() =
    capture(intervalState(BlockFormat.Tabata), "run_tabata_light", showsExercise = false)

  @Test
  fun singleItemAmrapLight() =
    capture(singleItemAmrapState(), "run_amrap_single_item_light", showsExercise = true)

  private fun capture(state: RunUiState, name: String, showsExercise: Boolean) {
    compose.setContent {
      AppTheme(theme.value) {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.waitForIdle()
    if (showsExercise) {
      compose.onNodeWithTag(RUN_EXERCISE_PAGER_TAG).assertExists()
    } else {
      compose.onAllNodesWithTag(RUN_EXERCISE_PAGER_TAG).assertCountEquals(0)
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  /** A two-item interval block in a work interval, round three of eight, nothing to count. */
  private fun intervalState(format: BlockFormat): RunUiState {
    val amrap = sampleAmrapState()
    return amrap.copy(
      block = amrap.block.copy(format = format),
      timer =
        TimerUi(
          RunPhase.Work,
          INTERVAL_REMAINING.seconds,
          INTERVAL_PROGRESS,
          INTERVAL_ROUND,
          INTERVAL_ROUNDS,
          false,
        ),
      roundsCounted = 0,
      canCountRounds = false,
    )
  }

  /** An AMRAP of one movement: the hero names it without paging. */
  private fun singleItemAmrapState(): RunUiState {
    val amrap = sampleAmrapState()
    return amrap.copy(block = amrap.block.copy(items = amrap.block.items.take(1)))
  }
}

private const val INTERVAL_REMAINING = 20
private const val INTERVAL_PROGRESS = 0.3f
private const val INTERVAL_ROUND = 3
private const val INTERVAL_ROUNDS = 8
