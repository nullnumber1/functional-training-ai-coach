package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Baselines of the single finish action on the last For Time block, in both locales and scales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunToolbarScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun amrapReadyLight() = captureAmrapReady("run_toolbar_amrap_ready_light", ThemeMode.Light)

  @Test fun amrapReadyDark() = captureAmrapReady("run_toolbar_amrap_ready_dark", ThemeMode.Dark)

  @Test fun finalForTimeLight() = capture("run_toolbar_final_for_time_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun finalForTimeLargeFontLight() = capture("run_toolbar_final_for_time_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun finalForTimeRuLight() = capture("run_toolbar_final_for_time_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun finalForTimeRuLargeFontLight() = capture("run_toolbar_final_for_time_ru_large_font_light")

  /** The round action keeps its slot in Ready, so the bar cannot shift under a double tap. */
  private fun captureAmrapReady(name: String, mode: ThemeMode) {
    val amrap = sampleAmrapState()
    val state =
      amrap.copy(
        timer = amrap.timer!!.copy(phase = RunPhase.Ready),
        roundsCounted = 0,
        canFinishEarly = false,
      )
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        PhaseBackground(RunPhase.Ready) {
          RunToolbar(state, onStartPause = {}, onNextBlock = {}, onRoundTap = {}, onFinish = {})
        }
      }
    }
    compose.waitForIdle()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun capture(name: String) {
    val metcon = sampleAmrapState()
    val state =
      metcon.copy(
        block = metcon.block.copy(format = BlockFormat.ForTime),
        canCountRounds = false,
        canFinishEarly = true,
        isLastBlock = true,
      )
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        PhaseBackground(RunPhase.Work) {
          RunToolbar(state, onStartPause = {}, onNextBlock = {}, onRoundTap = {}, onFinish = {})
        }
      }
    }
    compose.waitForIdle()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
