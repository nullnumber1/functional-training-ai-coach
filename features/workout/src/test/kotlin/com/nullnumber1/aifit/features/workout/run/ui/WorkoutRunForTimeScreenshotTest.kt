package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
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

/** English For Time run goldens: the hero keeps the header and ring and names no exercise. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunForTimeScreenshotTest {
  @get:Rule val compose = createComposeRule()

  private val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Test fun forTimeLight() = capture("run_for_time_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun forTimeLargeFontLight() = capture("run_for_time_large_font_light")

  private fun capture(name: String) {
    compose.setContent {
      AppTheme(theme.value) {
        WorkoutRunScreen(RunScreenState.Ready(forTimeState()), {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  /**
   * A For Time block with two movements and an elapsed clock counting up to its cap, on the last
   * position so the block label and the finish action agree.
   */
  private fun forTimeState(): RunUiState {
    val amrap = sampleAmrapState()
    return amrap.copy(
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
      isLastBlock = true,
      canFinishEarly = true,
    )
  }
}

private const val FOR_TIME_ELAPSED = 95
private const val FOR_TIME_PROGRESS = 0.4f
