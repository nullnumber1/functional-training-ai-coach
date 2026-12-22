package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.run.ui.RUN_BOTTOM_CONTROLS_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_SCROLL_VIEW_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_START_PAUSE_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TIMER_RING_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RunPlanList
import com.nullnumber1.aifit.features.workout.run.ui.RunUiState
import com.nullnumber1.aifit.features.workout.run.ui.WorkoutRunScreenContent
import com.nullnumber1.aifit.features.workout.run.ui.sampleAmrapState
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val RUN_LAND = "w891dp-h411dp-land-xxhdpi"
private const val RUN_SPLIT = "w411dp-h450dp-xxhdpi"

/** Acceptance tests of #693: the clock of a timed block in a window lower than 480 dp. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-$RUN_LAND")
class LowWindowRunAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private var starts by mutableIntStateOf(0)

  @Test fun `the AMRAP clock is visible in landscape`() = assertClockVisible(amrap)

  @Test
  @Config(qualifiers = "ru-$RUN_LAND")
  fun `the AMRAP clock is visible in Russian landscape`() = assertClockVisible(amrap)

  @Test
  @Config(fontScale = 2f)
  fun `the AMRAP clock is visible in landscape at double font`() = assertClockVisible(amrap)

  @Test
  @Config(qualifiers = "ru-$RUN_LAND", fontScale = 2f)
  fun `the AMRAP clock is visible in Russian landscape at double font`() = assertClockVisible(amrap)

  @Test
  @Config(qualifiers = "en-$RUN_SPLIT")
  fun `the AMRAP clock is visible in a short window`() = assertClockVisible(amrap)

  @Test
  @Config(qualifiers = "ru-$RUN_SPLIT", fontScale = 2f)
  fun `the AMRAP clock is visible in a short Russian window at double font`() =
    assertClockVisible(amrap)

  @Test fun `the For Time clock is visible in landscape`() = assertClockVisible(forTime)

  @Test
  @Config(qualifiers = "ru-$RUN_LAND")
  fun `the For Time clock is visible in Russian landscape`() = assertClockVisible(forTime)

  @Test
  @Config(qualifiers = "ru-$RUN_LAND", fontScale = 2f)
  fun `the For Time clock is visible in Russian landscape at double font`() =
    assertClockVisible(forTime)

  @Test
  @Config(qualifiers = "ru-$RUN_SPLIT")
  fun `the For Time clock is visible in a short Russian window`() = assertClockVisible(forTime)

  @Test
  @Config(qualifiers = "en-$RUN_SPLIT", fontScale = 2f)
  fun `the For Time clock is visible in a short window at double font`() =
    assertClockVisible(forTime)

  @Test
  @Config(qualifiers = "en-w891dp-h891dp-xxhdpi")
  fun `two rotations keep the clock and touch no control of the timer`() {
    var window by mutableStateOf(DpSize(411.dp, 891.dp))
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(window)) {
        AppTheme {
          WorkoutRunScreenContent(
            amrap,
            { starts++ },
            {},
            {},
            {},
            {},
            {},
            logContent = { RunPlanList(amrap.block.items) },
          )
        }
      }
    }
    compose.waitForIdle()
    val portrait = clockWords()

    compose.runOnIdle { window = DpSize(891.dp, 411.dp) }
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    assertClockWhole()
    assertEquals(portrait, clockWords())
    compose.onNodeWithTag(RUN_SCROLL_VIEW_TAG).performTouchInput { swipeUp() }
    compose.waitForIdle()

    compose.runOnIdle { window = DpSize(411.dp, 891.dp) }
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
    assertEquals(portrait, clockWords())
    assertEquals(0, starts, "taps on Start or Pause")
  }

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi")
  fun `the clock keeps its size in a window of 480 dp`() {
    open(amrap)

    val width = with(compose.density) { tagged(RUN_TIMER_RING_TAG).size.width.toDp() }
    assertTrue(abs(width.value - 280f) <= 1f, "the ring is $width wide")
  }

  private fun assertClockVisible(state: RunUiState) {
    open(state)

    assertClockWhole()
    compose.assertScreenLayout()
  }

  /** Nothing is scrolled: the digits and the timer button are whole and apart from each other. */
  private fun assertClockWhole() {
    val controls = tagged(RUN_BOTTOM_CONTROLS_TAG).boundsInRoot
    val digits = digitNodes()
    assertTrue(digits.isNotEmpty(), "setup: no digits in the clock")
    digits.forEach { node ->
      assertWhole(node, "the digits of the clock")
      assertTrue(
        !node.boundsInRoot.overlaps(controls),
        "the controls $controls cover the digits ${node.boundsInRoot}",
      )
    }
    assertWhole(tagged(RUN_START_PAUSE_TAG), "the timer button")
  }

  private fun assertWhole(node: SemanticsNode, what: String) {
    val bounds = node.boundsInRoot
    val window = compose.onAllNodes(isRoot()).fetchSemanticsNodes().first().boundsInRoot
    assertTrue(
      bounds.height >= node.size.height - 1f && bounds.width >= node.size.width - 1f,
      "$what cut: $bounds of ${node.size}",
    )
    assertTrue(bounds.bottom <= window.bottom, "$what below the window: $bounds, $window")
  }

  /** The numbers of the clock; the units and the phase have no digits. */
  private fun digitNodes(): List<SemanticsNode> {
    val number =
      SemanticsMatcher("shows a number") { node ->
        val text = node.config.getOrNull(SemanticsProperties.Text).orEmpty()
        text.isNotEmpty() && text.all { part -> part.text.any(Char::isDigit) }
      }
    return compose
      .onAllNodes(number and hasAnyAncestor(hasTestTag(RUN_TIMER_RING_TAG)), useUnmergedTree = true)
      .fetchSemanticsNodes()
  }

  private fun clockWords(): List<String> =
    tagged(RUN_TIMER_RING_TAG).config[SemanticsProperties.ContentDescription]

  private fun tagged(tag: String): SemanticsNode =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

  private fun open(state: RunUiState) {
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
          logContent = { RunPlanList(state.block.items) },
        )
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    val amrap: RunUiState =
      sampleAmrapState().let { state ->
        state.copy(block = state.block.copy(timer = TimerSpec(600, null, null, null, null, null)))
      }

    /** The clock counts up to the cap, and the last block offers Finish workout. */
    val forTime: RunUiState =
      amrap.copy(
        blockIndex = amrap.blockCount - 1,
        block =
          amrap.block.copy(
            format = BlockFormat.ForTime,
            timer = TimerSpec(null, 600, null, null, null, null),
          ),
        timer = amrap.timer?.copy(remaining = 95.seconds, round = null, countUp = true),
        canCountRounds = false,
        canFinishEarly = true,
        isLastBlock = true,
      )
  }
}
