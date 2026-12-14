package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A block change rearranges the bar; taps inside that window must not reach the new controls. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunToolbarTapDebounceTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Test
  fun `two next taps 80 ms apart advance one block and a tap after 600 ms advances again`() {
    var block by mutableIntStateOf(0)
    val events = mutableListOf<String>()
    render({ block }, { block++ }, events)

    val next = label(R.string.run_next_block)
    compose.onNodeWithText(next).performClick()
    compose.waitForIdle()
    advance(80)
    compose.onNodeWithText(next).performClick()
    compose.waitForIdle()
    assertEquals(listOf("next 0"), events)
    assertEquals(1, block)

    advance(520)
    compose.onNodeWithText(next).performClick()
    compose.waitForIdle()
    assertEquals(listOf("next 0", "next 1"), events)
    assertEquals(2, block)
  }

  @Test
  fun `a round tap right after a block change is ignored and works after the window`() {
    var block by mutableIntStateOf(0)
    val events = mutableListOf<String>()
    render({ block }, { block++ }, events)

    compose.onNodeWithText(label(R.string.run_next_block)).performClick()
    compose.waitForIdle()
    advance(80)
    compose.onNodeWithText(label(R.string.run_add_round)).performClick()
    compose.waitForIdle()
    assertEquals(listOf("next 0"), events)

    advance(520)
    compose.onNodeWithText(label(R.string.run_add_round)).performClick()
    compose.waitForIdle()
    assertEquals(listOf("next 0", "round"), events)
  }

  private fun render(block: () -> Int, onNext: () -> Unit, events: MutableList<String>) {
    compose.setContent {
      AppTheme {
        Surface {
          RunToolbar(
            state = state(block()),
            onStartPause = { events += "start" },
            onNextBlock = {
              events += "next ${block()}"
              onNext()
            },
            onRoundTap = { events += "round" },
            onFinish = { events += "finish" },
          )
        }
      }
    }
    compose.waitForIdle()
  }

  /**
   * Block 0 is a sets block; block 1 and later are running AMRAP blocks with a live round action.
   */
  private fun state(block: Int): RunUiState =
    if (block == 0) {
      sampleRunState().copy(blockIndex = 0, isLastBlock = false)
    } else {
      sampleAmrapState().copy(blockIndex = block, roundsCounted = 0, isLastBlock = false)
    }

  private fun advance(millis: Long) {
    dispatcher.scheduler.advanceTimeBy(millis)
    dispatcher.scheduler.runCurrent()
    compose.waitForIdle()
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
