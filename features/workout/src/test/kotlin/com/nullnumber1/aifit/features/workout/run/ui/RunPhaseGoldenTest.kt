package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Plan-only run screen references in both languages at both font scales (F8, DESIGN.md). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunPhaseGoldenTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `english phases at single font`() = phases("en", "1")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `english phases at double font`() = phases("en", "2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian phases at single font`() = phases("ru", "1")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `russian phases at double font`() = phases("ru", "2")

  private fun phases(language: String, scale: String) {
    var current by mutableStateOf(sampleRunState(withTimer = false))
    compose.setContent {
      AppTheme {
        WorkoutRunScreen(
          RunScreenState.Ready(current),
          {},
          {},
          {},
          {},
          {},
          {},
          {},
          logContent = {
            RunPlanList(current.block.items.map { it.copy(item = it.item.copy(restSec = 90)) })
          },
        )
      }
    }
    listOf(
        "ready" to sampleRunState(withTimer = false),
        "work" to sampleRunState(RunPhase.Work),
        "rest" to sampleRestState(),
      )
      .forEach { (phase, state) ->
        current = state
        compose.waitForIdle()
        compose.assertScreenLayout()
        compose
          .onRoot()
          .captureRoboImage("src/test/screenshots/run_plan_${phase}_${language}_${scale}.png")
      }
  }
}
