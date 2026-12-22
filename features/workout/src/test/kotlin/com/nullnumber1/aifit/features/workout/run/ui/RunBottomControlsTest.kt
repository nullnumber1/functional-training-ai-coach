package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.DpSize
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
  @Config(sdk = [35], qualifiers = "en-w891dp-h600dp-land")
  fun `stacked bottom controls share the camera cutout inset with the content`() =
    checkHorizontalInsets(
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.displayCutout(), cutoutInsets())
        .build(),
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h600dp-land")
  fun `stacked bottom controls share the side navigation inset with the content`() =
    checkHorizontalInsets(
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.navigationBars(), cutoutInsets())
        .build(),
    )

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h600dp-land")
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

  /** A split-screen resize switches the controls from two rows to one while resting. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h600dp-land")
  fun `viewport bottom padding follows controls across a compact resize while resting`() =
    checkResize(sampleRestState())

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h600dp-land")
  fun `viewport bottom padding follows controls across a compact resize with the rest button`() =
    checkResize(sampleRunState(withTimer = false))

  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h600dp-land")
  fun `viewport bottom padding follows controls across a reverse resize while resting`() =
    checkResize(sampleRestState(), reverse = true)

  /** The space saved in a tall window is larger, and a running rest keeps the larger one. */
  @Test
  @Config(sdk = [35], qualifiers = "en-w891dp-h600dp-land")
  fun `viewport bottom padding follows controls restored in a low window while resting`() {
    var height = FULL_HEIGHT
    var padding = 0.dp
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.ForcedSize(DpSize(CONTROL_WIDTH.dp, height.dp)),
      ) {
        AppTheme {
          WorkoutRunScreenContent(
            sampleRestState(),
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
    }
    compose.waitForIdle()
    val before = padding

    height = COMPACT_HEIGHT
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    val controls = controlsHeight()
    assertTrue(padding < before, "setup: the low window has lower controls")
    assertTrue(
      abs(padding.value - controls.value) <= 1f,
      "restored viewport padding $padding does not match the controls height $controls",
    )
  }

  private fun checkResize(state: RunUiState, reverse: Boolean = false) {
    var size by
      mutableStateOf(
        DpSize(
          CONTROL_WIDTH.dp,
          (if (reverse) COMPACT_HEIGHT else FULL_HEIGHT).dp,
        ),
      )
    var padding = 0.dp
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.ForcedSize(size)) {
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
    }
    compose.waitForIdle()
    val firstHeight = controlsHeight()
    assertTrue(
      abs(padding.value - firstHeight.value) <= 1f,
      "initial viewport padding $padding does not match the controls height $firstHeight",
    )

    size = DpSize(CONTROL_WIDTH.dp, (if (reverse) FULL_HEIGHT else COMPACT_HEIGHT).dp)
    compose.waitForIdle()
    val secondHeight = controlsHeight()
    assertTrue(
      if (reverse) secondHeight > firstHeight else secondHeight < firstHeight,
      "resize did not change the controls height: $firstHeight to $secondHeight",
    )
    assertTrue(
      abs(padding.value - secondHeight.value) <= 1f,
      "resized viewport padding $padding does not match the controls height $secondHeight",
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
    val viewport = compose.onNodeWithTag(RUN_SCROLL_VIEW_TAG).fetchSemanticsNode().boundsInRoot
    val toolbar = bounds(RUN_TOOLBAR_TAG)
    val rest = bounds(REST_BAR_TAG)
    val tolerance = with(compose.density) { 1.dp.toPx() }
    val leftSlack = with(compose.density) { AppTheme.spacing.l.toPx() }
    assertTrue(viewport.left > 0f, "the simulated inset did not reach the content column")
    // The compact row pads the controls with spacing.xs and the stacked column with spacing.l;
    // neither may cross the shared inset or be inset a second time.
    assertTrue(
      rest.left >= viewport.left - tolerance && rest.left <= viewport.left + leftSlack + tolerance,
      "Rest bar $rest is not inside the shared safe area of $viewport",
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
        .boundsInRoot
        .height
        .toDp()
    }
}

private const val CUTOUT_LEFT = 96
private const val CUTOUT_RIGHT = 64
private const val CONTROL_WIDTH = 411
private const val FULL_HEIGHT = 600
private const val COMPACT_HEIGHT = 450
