package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Windows of the run toolbar in which a quick second tap is dropped (#716). The clock of the test
 * is moved by hand, so the time between two taps is exact.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunToolbarTapGuardTest {
  @get:Rule val compose = createComposeRule()

  private val events = mutableListOf<String>()
  private var state by mutableStateOf(running())

  @Test
  fun `a finish tap blocks every control from the tap itself`() {
    render()
    tap(R.string.run_finish)
    // The host has not published the finished clock yet.
    pass(80)
    tap(R.string.run_finish)
    tap(R.string.run_next_block)
    startPause().performClick()
    assertEquals(listOf("finish"), events)

    pass(520)
    tap(R.string.run_next_block)
    assertEquals(listOf("finish", "next"), events)
  }

  @Test
  fun `the finished clock that follows a finish tap does not extend its window`() {
    render()
    tap(R.string.run_finish)
    pass(300)
    state = finished()
    pass(80)
    tap(R.string.run_next_block)
    assertEquals(listOf("finish"), events)

    pass(220)
    tap(R.string.run_next_block)
    assertEquals(listOf("finish", "next"), events)
  }

  @Test
  fun `a clock that ends by itself blocks the bar for a moment`() {
    render()
    state = finished()
    pass(80)
    startPause().performClick()
    tap(R.string.run_next_block)
    assertEquals(emptyList(), events)

    pass(520)
    startPause().performClick()
    assertEquals(listOf("start"), events)
  }

  @Test
  fun `a bar that opens with a finished clock works at once`() {
    state = finished()
    render()
    tap(R.string.run_next_block)
    assertEquals(listOf("next"), events)
  }

  @Test
  fun `a block change inside the window starts it anew`() {
    render()
    tap(R.string.run_finish)
    pass(400)
    state = running().copy(blockIndex = state.blockIndex + 1)
    pass(200)
    tap(R.string.run_next_block)
    assertEquals(listOf("finish"), events)

    pass(400)
    tap(R.string.run_next_block)
    assertEquals(listOf("finish", "next"), events)
  }

  @Test
  @Config(qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `finish from the overflow menu blocks the bar too`() {
    state = running().copy(canCountRounds = true)
    render()
    compose.onNodeWithTag(RUN_TOOLBAR_OVERFLOW_TAG).performClick()
    pass(500)
    tap(R.string.run_finish)
    state = finished().copy(canCountRounds = true)
    pass(80)
    startPause().performClick()
    assertEquals(listOf("finish"), events)

    pass(520)
    startPause().performClick()
    assertEquals(listOf("finish", "start"), events)
  }

  @Test
  fun `quick taps on start count once and leave the other controls available`() {
    state = running().copy(canCountRounds = true, canFinishEarly = false)
    render()
    startPause().performClick()
    pass(80)
    startPause().performClick()
    pass(70)
    startPause().performClick()
    repeat(3) { tap(R.string.run_add_round) }
    assertEquals(listOf("start", "round", "round", "round"), events)

    pass(450)
    startPause().performClick()
    assertEquals("start", events.last())
    assertEquals(5, events.size)
  }

  private fun render() {
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        Surface {
          RunToolbar(
            state = state,
            onStartPause = { events += "start" },
            onNextBlock = { events += "next" },
            onRoundTap = { events += "round" },
            onFinish = { events += "finish" },
          )
        }
      }
    }
    pass(100)
  }

  private fun pass(millis: Long) {
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(millis)
    compose.waitForIdle()
  }

  private fun tap(label: Int) {
    val text = ApplicationProvider.getApplicationContext<Context>().getString(label)
    compose.onNodeWithText(text).performClick()
  }

  private fun startPause(): SemanticsNodeInteraction = compose.onNodeWithTag(RUN_START_PAUSE_TAG)

  /** A running For Time block that is not the last one. */
  private fun running(): RunUiState {
    val metcon = sampleAmrapState()
    return metcon.copy(
      block = metcon.block.copy(format = BlockFormat.ForTime),
      canCountRounds = false,
      canFinishEarly = true,
      isLastBlock = false,
    )
  }

  private fun finished(): RunUiState {
    val run = running()
    return run.copy(timer = run.timer?.copy(phase = RunPhase.Finished), canFinishEarly = false)
  }
}
