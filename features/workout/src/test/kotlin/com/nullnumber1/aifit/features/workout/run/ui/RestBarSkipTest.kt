package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The in-app Skip control ends a rest like the notification Skip and stays reachable on a narrow
 * screen at double font, in both bar layouts and both locales.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
class RestBarSkipTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `a tap reports one skip and brings back the Rest control`() {
    var current by mutableStateOf(sampleRestState())
    val events = mutableListOf<String>()
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          current,
          {},
          {},
          {},
          {},
          {},
          {},
          onRest = { events += "rest" },
          onSkipRest = {
            events += "skip"
            current = sampleRunState(withTimer = false)
          },
        )
      }
    }
    compose.waitForIdle()

    compose.onNodeWithText("Skip rest").assertIsDisplayed().performClick()
    compose.waitForIdle()

    assertEquals(listOf("skip"), events)
    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).assertIsDisplayed()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `TalkBack finds the skip control by its Russian label`() {
    render()
    compose.onNodeWithText("Пропустить отдых").assertIsDisplayed().assertHasClickAction()
  }

  @Test fun `english regular skip fits at double font`() = checkLayout()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h450dp-xxhdpi", fontScale = 2f)
  fun `english compact skip fits at double font`() = checkLayout()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `russian regular skip fits at double font`() = checkLayout()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h450dp-xxhdpi", fontScale = 2f)
  fun `russian compact skip fits at double font`() = checkLayout()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h450dp-xxhdpi", fontScale = 1.4f)
  fun `russian compact skip fits just above the default font scale`() = checkLayout()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h450dp-xxhdpi", fontScale = 1f)
  fun `russian compact skip fits at the default font`() = checkLayout()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h450dp-xxhdpi", fontScale = 1f)
  fun `english compact skip fits at the default font`() = checkLayout()

  /** Skip is added beside the existing controls: Next block must not move into the menu. */
  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h450dp-xxhdpi", fontScale = 2f)
  fun `russian compact rest at double font keeps Next block on the toolbar`() {
    val skips = mutableListOf<Unit>()
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          sampleRestState(),
          {},
          {},
          {},
          {},
          {},
          {},
          onSkipRest = { skips += Unit },
        )
      }
    }
    compose.waitForIdle()
    val nextBlock =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.run_next_block)

    val toolbar = compose.onNodeWithTag(RUN_TOOLBAR_TAG).fetchSemanticsNode().boundsInRoot
    val next = compose.onNodeWithText(nextBlock).assertIsDisplayed().fetchSemanticsNode()
    assertTrue(
      toolbar.contains(next.boundsInRoot.topLeft) &&
        toolbar.contains(next.boundsInRoot.bottomRight - Offset(1f, 1f)),
      "Next block ${next.boundsInRoot} is not on the toolbar $toolbar",
    )
    compose.onNodeWithText("Пропустить отдых").assertIsDisplayed().performClick()
    compose.waitForIdle()
    assertEquals(1, skips.size)
  }

  /** The window height selects the real compact row, where the toolbar shares the bar's width. */
  private fun render(onClockLayout: (TextLayoutResult) -> Unit = {}) {
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          sampleRestState(),
          {},
          {},
          {},
          {},
          {},
          {},
          onClockLayout = onClockLayout,
        )
      }
    }
    compose.waitForIdle()
  }

  private fun checkLayout() {
    val clocks = mutableListOf<TextLayoutResult>()
    render { clocks += it }
    val label =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.run_skip_rest)

    val clock = clocks.last()
    assertEquals("1:15", clock.layoutInput.text.toString())
    assertFalse(clock.hasVisualOverflow, "the rest clock is clipped")

    val skip = compose.onNodeWithText(label, useUnmergedTree = true).fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    val action = checkNotNull(skip.config[SemanticsActions.GetTextLayoutResult].action)
    assertTrue(action(layouts), "the skip label has no text layout")
    val layout = layouts.single()
    val bar = compose.onNodeWithTag(REST_BAR_TAG).fetchSemanticsNode().boundsInRoot
    assertEquals(label, layout.layoutInput.text.toString())
    assertTrue(
      layout.size.width <= layout.layoutInput.constraints.maxWidth,
      "the skip label is cut sideways: ${layout.size} in ${layout.layoutInput.constraints}",
    )
    for (line in 0 until layout.lineCount) {
      val end = layout.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == label.length || label[end].isWhitespace(),
        "$label breaks inside a word at $end in ${layout.layoutInput.constraints}",
      )
    }

    val button = compose.onNodeWithTag(REST_SKIP_BUTTON_TAG).fetchSemanticsNode().boundsInRoot
    // The label must be drawn inside its button, not only inside its own constraints: a label
    // placed wider than the button's content area is clipped at the button edge.
    val text = skip.boundsInRoot
    assertTrue(
      text.left >= button.left && text.right <= button.right,
      "the skip label $text is wider than its button $button",
    )
    val clockBounds =
      compose.onNodeWithText("1:15", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val minTouch = with(compose.density) { AppTheme.sizes.touchTarget.toPx() }
    assertTrue(button.height >= minTouch, "the skip button is below the touch target: $button")
    assertTrue(
      button.left >= bar.left && button.right <= bar.right,
      "the skip button leaves the bar: $button in $bar",
    )
    assertTrue(
      clockBounds.left >= bar.left && clockBounds.right <= bar.right,
      "the clock leaves the bar: $clockBounds in $bar",
    )
  }
}
