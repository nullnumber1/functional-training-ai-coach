package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

/** Finish actions of a running For Time block, on the last block and on earlier ones. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunToolbarTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `final running for time block has a single finish workout button`() {
    val events = mutableListOf<String>()
    render(finalForTime(), events)

    compose.onAllNodesWithText(label(R.string.run_finish)).assertCountEquals(0)
    compose.onAllNodesWithText(label(R.string.run_next_block)).assertCountEquals(0)
    compose.onAllNodesWithText(label(R.string.run_finish_workout)).assertCountEquals(1)

    compose.onNodeWithText(label(R.string.run_finish_workout)).performClick()
    assertEquals(listOf("finish"), events)
  }

  @Test
  fun `non final running for time block keeps finish and next block buttons`() {
    val events = mutableListOf<String>()
    render(finalForTime().copy(isLastBlock = false), events)

    compose.onAllNodesWithText(label(R.string.run_finish)).assertCountEquals(1)
    compose.onAllNodesWithText(label(R.string.run_next_block)).assertCountEquals(1)
    compose.onAllNodesWithText(label(R.string.run_finish_workout)).assertCountEquals(0)

    compose.onNodeWithText(label(R.string.run_finish)).performClick()
    compose.mainClock.advanceTimeBy(BLOCK_CHANGE_TAP_DELAY_MS + 1)
    compose.onNodeWithText(label(R.string.run_next_block)).performClick()
    assertEquals(listOf("finish", "next"), events)
  }

  @Test
  fun `add round is disabled ready and enabled while the clock runs`() {
    val events = mutableListOf<String>()
    val amrap = sampleAmrapState().copy(canFinishEarly = false)
    val addRound = label(R.string.run_add_round)

    var current by
      mutableStateOf(
        amrap.copy(timer = amrap.timer!!.copy(phase = RunPhase.Ready), roundsCounted = 0),
      )
    render({ current }, events)
    compose.onNodeWithText(addRound).assertIsNotEnabled()

    current = amrap
    compose.waitForIdle()
    compose.onNodeWithText(addRound).assertIsEnabled()
    compose.onNodeWithText(addRound).performClick()
    assertEquals(listOf("round"), events)
  }

  private fun render(state: RunUiState, events: MutableList<String>) = render({ state }, events)

  private fun render(state: () -> RunUiState, events: MutableList<String>) {
    compose.setContent {
      AppTheme {
        Surface {
          RunToolbar(
            state = state(),
            onStartPause = { events += "start" },
            onNextBlock = { events += "next" },
            onRoundTap = { events += "round" },
            onFinish = { events += "finish" },
          )
        }
      }
    }
    compose.waitForIdle()
  }

  /** A running For Time metcon with no round counter, paired with the last block flag. */
  private fun finalForTime(): RunUiState {
    val metcon = sampleAmrapState()
    return metcon.copy(
      block = metcon.block.copy(format = BlockFormat.ForTime),
      canCountRounds = false,
      canFinishEarly = true,
      isLastBlock = true,
    )
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
