package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Landscape references of the run screen with the plan scrolled to its end. The last planned set
 * must stay above the bottom controls in every phase; the behavioural inset test covers the cutout
 * alignment itself.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class WorkoutRunLandscapeScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `english phases at single font`() = checkLandscape("en", "1")

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun `english phases at double font`() = checkLandscape("en", "2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w891dp-h411dp-land-xxhdpi")
  fun `russian phases at single font`() = checkLandscape("ru", "1")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w891dp-h411dp-land-xxhdpi", fontScale = 2f)
  fun `russian phases at double font`() = checkLandscape("ru", "2")

  private fun checkLandscape(language: String, scale: String) {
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
    listOf(
        "ready" to sampleRunState(withTimer = false),
        "work" to sampleRunState(RunPhase.Work),
        "rest" to sampleRestState(),
      )
      .forEach { (phase, state) ->
        current = state
        compose.waitForIdle()
        scrollToEnd(checkNotNull(scroll))
        assertLastSetClear(phase)
        compose.assertScreenLayout()
        compose.assertContrastGuard()
        compose
          .onRoot()
          .captureRoboImage("src/test/screenshots/run_landscape_${phase}_${language}_${scale}.png")
        compose.assertContrastGuardAcrossThemes(settings)
      }
  }

  private fun scrollToEnd(state: ScrollState) {
    repeat(20) {
      if (state.value >= state.maxValue) return@repeat
      compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
      compose.waitForIdle()
    }
    check(state.value >= state.maxValue) { "the plan list did not reach its end" }
  }

  private fun assertLastSetClear(phase: String) {
    val lastSet =
      compose
        .onNodeWithTag("$RUN_PLAN_SET_TAG:1:2", useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val controls =
      compose
        .onNodeWithTag(RUN_BOTTOM_CONTROLS_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      lastSet.bottom <= controls.top + tolerance,
      "$phase: last set ends at ${lastSet.bottom}, controls start at ${controls.top}",
    )
  }
}
