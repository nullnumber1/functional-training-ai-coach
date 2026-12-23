package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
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

  /** A three-item Flow warm-up: no current exercise, so the hero keeps only header and ring. */
  private fun flowState(): RunUiState {
    val base = sampleRunState(withTimer = false)
    return base.copy(
      block =
        base.block.copy(
          kind = BlockKind.Warmup,
          format = BlockFormat.Flow,
          items = base.block.items + base.block.items[0].copy(index = 2),
        ),
      restSec = null,
    )
  }

  /**
   * A timed block, whose clock is the ring of the hero: only there the caption can say "Paused".
   */
  private fun pausedState(): RunUiState {
    val amrap = sampleAmrapState()
    return amrap.copy(timer = amrap.timer?.copy(paused = true))
  }

  private fun phaseStates(): List<Pair<String, RunUiState>> =
    listOf(
      "ready" to sampleRunState(withTimer = false),
      "flow" to flowState(),
      "work" to sampleRunState(RunPhase.Work),
      "rest" to sampleRestState(),
      "paused" to pausedState(),
      "finished" to sampleRunState(RunPhase.Finished).copy(isFinished = true),
    )

  private fun phases(language: String, scale: String) {
    var current by mutableStateOf(sampleRunState(withTimer = false))
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    var scroll: ScrollState? = null
    compose.setContent {
      val state = rememberScrollState()
      scroll = state
      AppTheme(settings.value) {
        WorkoutRunScreenContent(
          current,
          {},
          {},
          {},
          {},
          {},
          {},
          logContent = {
            RunPlanList(current.block.items.map { it.copy(item = it.item.copy(restSec = 90)) })
          },
          scrollState = state,
        )
      }
    }
    val states = phaseStates()
    listOf(ThemeMode.Light, ThemeMode.Dark).forEach { mode ->
      settings.value = ThemeSettings(mode = mode)
      states.forEach { (phase, state) ->
        current = state
        compose.waitForIdle()
        compose.assertScreenLayout()
        compose.assertContrastGuard()
        val themeSuffix = if (mode == ThemeMode.Light) "" else "_dark"
        compose
          .onRoot()
          .captureRoboImage(
            "src/test/screenshots/run_plan_${phase}_${language}_${scale}${themeSuffix}.png",
          )
      }
    }

    // The last row must stay clear of the bottom controls once the list is scrolled to the end.
    settings.value = ThemeSettings(mode = ThemeMode.Light)
    current = sampleRunState(withTimer = false)
    compose.waitForIdle()
    val scrollState = checkNotNull(scroll)
    repeat(20) {
      if (scrollState.value >= scrollState.maxValue) return@repeat
      compose.onNodeWithTag(RUN_SCROLL_VIEW_TAG).performTouchInput { swipeUp() }
      compose.waitForIdle()
    }
    check(scrollState.value >= scrollState.maxValue) { "the plan list did not reach its end" }
    compose.assertScreenLayout()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/run_plan_scrolled_${language}_${scale}.png")
  }
}
