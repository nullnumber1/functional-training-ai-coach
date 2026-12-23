package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.ForcedSize
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
  fun `compact controls fit within 96 dp in both states`() = checkControlsFit(MAX_CONTROLS_HEIGHT)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h450dp-xxhdpi")
  fun `narrow russian compact controls fit within 96 dp in both states`() =
    checkControlsFit(MAX_CONTROLS_HEIGHT)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `russian large compact controls keep a bounded height in both states`() =
    checkControlsFit(MAX_LARGE_FONT_CONTROLS_HEIGHT)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h450dp-xxhdpi", fontScale = 2f)
  fun `narrow russian large compact controls keep a bounded height in both states`() =
    checkControlsFit(MAX_LARGE_FONT_CONTROLS_HEIGHT)

  /** The rest clock keeps its full m:ss text even when the translated phase label is long. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h450dp-xxhdpi", fontScale = 2f)
  fun `russian large rest clock is fully visible`() {
    val clocks = mutableListOf<TextLayoutResult>()
    render(sampleRestState()) { clocks += it }
    val clock = clocks.last()
    assertEquals("1:15", clock.layoutInput.text.toString())
    assertFalse(clock.hasVisualOverflow, "the rest clock is clipped: $clock")

    val bar = bounds(REST_BAR_TAG)
    val clockBounds =
      compose.onNodeWithText("1:15", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val inset = with(compose.density) { AppTheme.spacing.l.toPx() }
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      clockBounds.right <= bar.right - inset + tolerance,
      "clock $clockBounds extends past rest bar $bar",
    )
    assertTrue(
      clockBounds.left >= bar.left + inset - tolerance,
      "clock $clockBounds starts before the rest bar padding $bar",
    )
  }

  private fun checkControlsFit(limit: Int) {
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
        height <= limit.dp,
        "${state.timer?.phase}: controls are $height, limit ${limit.dp}",
      )
      val plan = bounds(RUN_SCROLL_VIEW_TAG)
      val controls = bounds(RUN_BOTTOM_CONTROLS_TAG)
      assertTrue(
        abs(plan.bottom - controls.top) <= with(compose.density) { 1.dp.toPx() },
        "${state.timer?.phase}: the plan ends at ${plan.bottom}, the controls start at " +
          "${controls.top}",
      )
    }
  }

  @Test
  fun `layout switches only below the 480 dp breakpoint`() {
    var height by mutableStateOf(COMPACT_BOUNDARY - 1)
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(navigationBars())) {
        DeviceConfigurationOverride(
          DeviceConfigurationOverride.ForcedSize(DpSize(CONTROL_WIDTH.dp, height.dp)),
        ) {
          AppTheme {
            WorkoutRunScreenContent(
              sampleRunState(withTimer = false),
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
    }
    compose.waitForIdle()
    assertOneRow(bounds(RUN_REST_BUTTON_TAG), bounds(RUN_TOOLBAR_TAG))

    height = COMPACT_BOUNDARY
    compose.waitForIdle()
    val rest = bounds(RUN_REST_BUTTON_TAG)
    val toolbar = bounds(RUN_TOOLBAR_TAG)
    assertTrue(
      rest.bottom <= toolbar.top + with(compose.density) { 1.dp.toPx() },
      "at the breakpoint the controls must stack: $rest vs $toolbar",
    )
  }

  private fun assertOneRow(rest: Rect, toolbar: Rect) {
    val minTouch = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      rest.top < toolbar.bottom && toolbar.top < rest.bottom,
      "Rest control and toolbar are not on the same row: $rest vs $toolbar",
    )
    assertTrue(rest.right <= toolbar.left, "Rest control overlaps the toolbar: $rest vs $toolbar")
    assertTrue(rest.height >= minTouch, "Rest control is below the touch target: $rest")
    assertTrue(toolbar.height >= minTouch, "toolbar is below the touch target: $toolbar")

    val restCenter = (rest.top + rest.bottom) / 2f
    val toolbarCenter = (toolbar.top + toolbar.bottom) / 2f
    assertTrue(
      abs(restCenter - toolbarCenter) <= tolerance,
      "Rest control center $restCenter does not match the toolbar center $toolbarCenter",
    )
    // DeviceConfigurationOverride adds its own root; the controls container bottom is the safe
    // area edge minus the navigation inset applied to that container.
    val safeBottom =
      bounds(RUN_BOTTOM_CONTROLS_TAG).bottom - with(compose.density) { NAVIGATION_BAR.dp.toPx() }
    assertTrue(
      rest.bottom <= safeBottom + tolerance,
      "Rest control enters the navigation bar: $rest, safe bottom $safeBottom",
    )
    assertTrue(
      toolbar.bottom <= safeBottom + tolerance,
      "toolbar enters the navigation bar: $toolbar, safe bottom $safeBottom",
    )
  }

  private fun render(state: RunUiState, onClockLayout: (TextLayoutResult) -> Unit = {}) {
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
            onClockLayout = onClockLayout,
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

/** One compact row at the default font, including the 24 dp navigation bar. */
private const val MAX_CONTROLS_HEIGHT = 96

/**
 * At fontScale 1.5 and above the rest bar takes its own row above the toolbar, so Next block stays
 * visible beside the Skip control. Measured in Russian at fontScale 2 in a 450 dp window, 411 and
 * 360 dp wide: 168 dp during rest (72 dp bar, 72 dp toolbar row, 24 dp navigation bar) and 96 dp
 * without rest. A text Skip button with a 48 dp touch target cannot share the toolbar row at this
 * font, so the band is about 37% of the window instead of the one third a single row would keep.
 */
private const val MAX_LARGE_FONT_CONTROLS_HEIGHT = 170
private const val CONTROL_WIDTH = 411
private const val COMPACT_BOUNDARY = 480
