package com.nullnumber1.aifit.core.ui

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.component.BlockHeaderState
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The run screen keeps the current-block label; the preview alone says up next. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class BlockHeaderStateLabelTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `current state keeps the run screen label`() {
    render(BlockHeaderState.Current)

    compose.onNodeWithText("Current block", useUnmergedTree = true).assertIsDisplayed()
    compose.onNodeWithText("Up next", useUnmergedTree = true).assertDoesNotExist()
  }

  @Test
  fun `up next state uses the preview label`() {
    render(BlockHeaderState.UpNext)

    compose.onNodeWithText("Up next", useUnmergedTree = true).assertIsDisplayed()
    compose.onNodeWithText("Current block", useUnmergedTree = true).assertDoesNotExist()
  }

  private fun render(state: BlockHeaderState) {
    compose.setContent {
      AppTheme {
        Surface {
          BlockHeader(
            kind = BlockKind.Warmup,
            format = BlockFormat.Flow,
            timerParts = listOf(DosePart("10", "min")),
            state = state,
          )
        }
      }
    }
  }
}
