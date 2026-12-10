package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Captions above the block scale (#435): blocks on the left, minutes left on the right. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunProgressCaptionsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `progress captions appear once at the scale and carry the remaining minutes`() {
    val state = sampleRunState().copy(blockIndex = 1, blockCount = 5, remainingMinutes = 18)
    compose.setContent {
      AppTheme {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.onAllNodesWithText("Block 2 of 5").assertCountEquals(1)
    compose.onAllNodesWithText("18 min left").assertCountEquals(1)
  }

  /** DESIGN.md, "Данные и числа": the minutes caption sits at the right edge of the scale. */
  @Test
  fun `minutes caption ends at the right edge of the block scale`() {
    val state = sampleRunState().copy(blockIndex = 1, blockCount = 5, remainingMinutes = 18)
    compose.setContent {
      AppTheme {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
    val caption = compose.onNodeWithText("18 min left").getBoundsInRoot()
    val scale = compose.onNodeWithTag(RUN_BLOCK_SEGMENTS_TAG).getBoundsInRoot()
    val gap = abs((scale.right - caption.right).value)
    assertTrue(gap <= 1f, "caption right ${caption.right} vs scale right ${scale.right}")
  }

  @Test
  fun `no minutes caption when nothing is left to show`() {
    val state = sampleRunState().copy(remainingMinutes = null)
    compose.setContent {
      AppTheme {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.onAllNodesWithText("min left", substring = true).assertCountEquals(0)
    compose.onAllNodesWithText("Block 2 of 4").assertCountEquals(1)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w240dp-h640dp-xxhdpi", fontScale = 2f)
  fun `progress captions wrap at double font size`() {
    val state = sampleRunState().copy(blockCount = 5, remainingMinutes = 18)
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/run_progress_labels_large_font.png")
    compose.onAllNodesWithText("Block 2 of 5").assertCountEquals(1)
    compose.onAllNodesWithText("18 min left").assertCountEquals(1)
  }
}
