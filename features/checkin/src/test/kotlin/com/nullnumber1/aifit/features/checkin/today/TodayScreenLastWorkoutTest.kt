package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayScreenLastWorkoutTest {

  @get:Rule val compose = createComposeRule()

  // Owner's 07.12 rule forbids a separator, so the sentence stays one text node.
  @Test
  fun `zero days in the greeting shows today instead of zero days ago`() {
    setContent(TodayUiState.Ready(nextWorkout, 0, false, null, DayPart.Evening))

    compose.onNodeWithText("Last workout today").assertExists()
    compose.onNodeWithText("0 days ago", substring = true).assertDoesNotExist()
  }

  @Test
  fun `zero days with no workout shows today instead of zero days ago`() {
    setContent(TodayUiState.Ready(null, 0, false, null))

    compose.onNodeWithText("Last workout today").assertExists()
    compose.onNodeWithText("0 days ago", substring = true).assertDoesNotExist()
  }

  @Test
  fun `one day still uses the existing plural`() {
    setContent(TodayUiState.Ready(null, 1, false, null))

    compose.onNodeWithText("Last workout 1\u00A0day ago").assertExists()
    compose.onNodeWithText("Last workout today").assertDoesNotExist()
  }

  private val nextWorkout =
    NextWorkoutUi(
      "synthetic-workout",
      "Air Runner Intervals",
      45,
      listOf(BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3)),
      false,
    )

  private fun setContent(state: TodayUiState) {
    compose.setContent {
      AppTheme {
        Surface { TodayScreen(state, {}, {}, {}, {}, {}) }
      }
    }
  }
}
