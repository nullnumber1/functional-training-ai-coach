package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The floating bottom controls must keep the same horizontal safe area as the scrolling plan, and
 * the viewport must give back the space when the Rest bar leaves. Robolectric has no system bars or
 * cutout, so the insets are supplied explicitly.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w891dp-h411dp-land")
class RunBottomControlsTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `bottom controls share the camera cutout inset with the content`() =
    checkHorizontalInsets(
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.displayCutout(), cutoutInsets())
        .build(),
    )

  @Test
  fun `bottom controls share the side navigation inset with the content`() =
    checkHorizontalInsets(
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.navigationBars(), cutoutInsets())
        .build(),
    )

  @Test
  fun `viewport bottom padding follows the current bottom controls height`() {
    var state by mutableStateOf(sampleRestState())
    var padding = 0.dp
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          state,
          {},
          {},
          {},
          {},
          {},
          {},
          onViewportBottomPadding = { padding = it },
        )
      }
    }
    compose.waitForIdle()
    val whileResting = padding
    assertTrue(whileResting > 0.dp, "viewport never reserved space for the controls")

    // End the rest: the bar leaves and only the Rest button and the toolbar remain.
    state = sampleRunState(withTimer = false)
    compose.waitForIdle()
    val controls = controlsHeight()
    assertTrue(
      padding < whileResting,
      "viewport kept the larger resting padding: $padding after rest vs $whileResting during rest",
    )
    assertTrue(
      abs(padding.value - controls.value) <= 1f,
      "viewport padding $padding does not match the current controls height $controls",
    )
  }

  private fun checkHorizontalInsets(insets: WindowInsetsCompat) {
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme {
          WorkoutRunScreenContent(
            sampleRestState(),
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
    val viewport = compose.onNode(hasScrollAction()).fetchSemanticsNode().boundsInRoot
    val toolbar = bounds(RUN_TOOLBAR_TAG)
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(viewport.left > 0f, "the simulated inset did not reach the content column")
    assertTrue(
      abs(viewport.left - toolbar.left) <= tolerance,
      "toolbar left ${toolbar.left} does not match the content left ${viewport.left}",
    )
    assertTrue(
      abs(viewport.right - toolbar.right) <= tolerance,
      "toolbar right ${toolbar.right} does not match the content right ${viewport.right}",
    )
  }

  private fun cutoutInsets(): Insets {
    val left = with(compose.density) { CUTOUT_LEFT.dp.toPx().roundToInt() }
    val right = with(compose.density) { CUTOUT_RIGHT.dp.toPx().roundToInt() }
    return Insets.of(left, 0, right, 0)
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

private const val CUTOUT_LEFT = 96
private const val CUTOUT_RIGHT = 64
