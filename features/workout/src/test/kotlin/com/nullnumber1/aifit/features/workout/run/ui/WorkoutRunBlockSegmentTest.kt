package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The block stepper under the run header (#341): a Sets block stays full while its between-set rest
 * timer runs, while a block with its own clock still fills the current segment by that clock.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunBlockSegmentTest {

  @get:Rule val compose = createComposeRule()

  /** Rest has a timer of its own, but it is reported by the rest bar, not by the stepper. */
  @Test
  fun `current segment of a Sets block stays full through rest`() {
    val timer = checkNotNull(sampleRestState().timer)
    var current by mutableStateOf(sampleRestState())
    render { current }
    listOf(0f, 0.5f, 1f).forEach { progress ->
      current = sampleRestState().copy(timer = timer.copy(progress = progress))
      compose.waitForIdle()
      assertEquals(1f, currentSegmentFraction(current), 0.02f, "rest progress $progress")
    }
  }

  /** A block with its own clock keeps filling by that clock's progress, as before. */
  @Test
  fun `current segment of an AMRAP block fills by its own clock`() {
    val state = sampleAmrapState()
    render { state }
    compose.waitForIdle()
    assertEquals(0.5f, currentSegmentFraction(state), 0.02f)
  }

  private fun render(state: () -> RunUiState) {
    compose.setContent {
      AppTheme { WorkoutRunScreen(RunScreenState.Ready(state()), {}, {}, {}, {}, {}, {}, {}) }
    }
  }

  /**
   * Measured from the rendered track and fill so the assertion covers the composable, not a copy.
   */
  private fun currentSegmentFraction(state: RunUiState): Float {
    val index = state.blockIndex
    val track = compose.onNodeWithTag("$RUN_BLOCK_SEGMENT_TRACK_TAG$index").getBoundsInRoot()
    val fill = compose.onNodeWithTag("$RUN_BLOCK_SEGMENT_FILL_TAG$index").getBoundsInRoot()
    return (fill.right - fill.left) / (track.right - track.left)
  }
}
