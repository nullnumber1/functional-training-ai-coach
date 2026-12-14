package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * In a short window the Rest control and the Next block toolbar must sit on one row and leave only
 * a thin strip at the bottom. Robolectric has no system bars, so the navigation inset is supplied
 * explicitly and counted in the measured height.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h450dp-xxhdpi")
class RunCompactHeightTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `rest button and next block share one compact row`() {
    render(sampleRunState(withTimer = false))
    assertOneRow(bounds(RUN_REST_BUTTON_TAG), bounds(RUN_TOOLBAR_TAG))
  }

  @Test
  fun `rest bar and next block share one compact row`() {
    render(sampleRestState())
    assertOneRow(bounds(REST_BAR_TAG), bounds(RUN_TOOLBAR_TAG))
  }

  @Test
  fun `compact controls fit within 96 dp in both states`() {
    var current by mutableStateOf<RunUiState>(sampleRunState(withTimer = false))
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(navigationBars())) {
        AppTheme {
          WorkoutRunScreenContent(
            current,
            {},
            {},
            {},
            {},
            {},
            {},
            logContent = { RunPlanList(sampleBlock().items) },
          )
        }
      }
    }
    listOf(sampleRunState(withTimer = false), sampleRestState()).forEach { state ->
      current = state
      compose.waitForIdle()
      val height = controlsHeight()
      assertTrue(
        height <= MAX_CONTROLS_HEIGHT.dp,
        "${state.timer?.phase}: controls are $height, limit ${MAX_CONTROLS_HEIGHT.dp}",
      )
    }
  }

  private fun assertOneRow(rest: Rect, toolbar: Rect) {
    val minTouch = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    assertTrue(
      rest.top < toolbar.bottom && toolbar.top < rest.bottom,
      "Rest control and toolbar are not on the same row: $rest vs $toolbar",
    )
    assertTrue(rest.right <= toolbar.left, "Rest control overlaps the toolbar: $rest vs $toolbar")
    assertTrue(rest.height >= minTouch, "Rest control is below the touch target: $rest")
    assertTrue(toolbar.height >= minTouch, "toolbar is below the touch target: $toolbar")
  }

  private fun render(state: RunUiState) {
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(navigationBars())) {
        AppTheme {
          WorkoutRunScreenContent(
            state,
            {},
            {},
            {},
            {},
            {},
            {},
            logContent = { RunPlanList(sampleBlock().items) },
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun navigationBars(): WindowInsetsCompat {
    val bottom = with(compose.density) { NAVIGATION_BAR.dp.toPx().roundToInt() }
    return WindowInsetsCompat.Builder()
      .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottom))
      .build()
  }

  private fun bounds(tag: String) =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private fun controlsHeight() =
    with(compose.density) {
      compose
        .onNodeWithTag(RUN_BOTTOM_CONTROLS_TAG, useUnmergedTree = true)
        .fetchSemanticsNode()
        .size
        .height
        .toDp()
    }
}

private const val NAVIGATION_BAR = 24
private const val MAX_CONTROLS_HEIGHT = 96
