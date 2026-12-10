package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A chip or tile is one spoken phrase: TalkBack never reads a number apart from its unit. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ChipSemanticsTest {

  @get:Rule val compose = createComposeRule()

  private val duration = DosePart("1", "min", followers = listOf(DoseSegment("30", "s rest")))

  @Test
  fun `each dose chip announces its full phrase`() {
    compose.setContent {
      AppTheme {
        Surface { DoseChipRow(listOf(DosePart("3", "sets"), DosePart("8", "reps"))) }
      }
    }

    compose.onAllNodesWithContentDescription("3 sets", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("8 reps", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithText("sets", useUnmergedTree = true).assertCountEquals(0)
  }

  @Test
  fun `a duration stays one phrase in a chip`() {
    compose.setContent { AppTheme { Surface { DoseChip(duration) } } }

    compose
      .onAllNodesWithContentDescription("1 min 30 s rest", useUnmergedTree = true)
      .assertCountEquals(1)
    compose
      .onAllNodesWithContentDescription("30 s rest", useUnmergedTree = true)
      .assertCountEquals(0)
  }

  @Test
  fun `a duration stays one phrase in a stat tile`() {
    compose.setContent { AppTheme { Surface { StatTile(duration) } } }

    compose
      .onAllNodesWithContentDescription("1 min 30 s rest", useUnmergedTree = true)
      .assertCountEquals(1)
    compose
      .onAllNodesWithContentDescription("30 s rest", useUnmergedTree = true)
      .assertCountEquals(0)
  }

  @Test
  fun `wrapping timer tiles keep every unit with its number`() {
    compose.setContent {
      AppTheme {
        Surface {
          StatTileFlowRow(
            listOf(DosePart("4", "rounds"), DosePart("90", "s work"), DosePart("75", "s rest")),
          )
        }
      }
    }

    compose
      .onAllNodesWithContentDescription("4 rounds", useUnmergedTree = true)
      .assertCountEquals(1)
    compose
      .onAllNodesWithContentDescription("90 s work", useUnmergedTree = true)
      .assertCountEquals(1)
    compose
      .onAllNodesWithContentDescription("75 s rest", useUnmergedTree = true)
      .assertCountEquals(1)
  }
}
