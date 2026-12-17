package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class IslandRowTest {

  @get:Rule val compose = createComposeRule()

  private var rowWidth by mutableStateOf(160.dp)
  private var headline by mutableStateOf(LONG_HEADLINE)

  @Test
  fun `badge returns to trailing position after the row widens`() {
    render()
    assertTrue(badgeIsBelow(), "a narrow row must move the badge below the headline")

    rowWidth = 360.dp
    compose.waitForIdle()

    assertTrue(!badgeIsBelow(), "a wider row must return the badge to the trailing position")
  }

  @Test
  fun `badge returns to trailing position after the headline is replaced with a short one`() {
    render()
    assertTrue(badgeIsBelow(), "a narrow row must move the badge below the headline")

    headline = "Note"
    compose.waitForIdle()

    assertTrue(!badgeIsBelow(), "a short headline must return the badge to the trailing position")
  }

  @Test
  fun `supplied width keeps the badge responsive to the row width`() {
    render(supplyWidth = true)
    assertTrue(badgeIsBelow(), "a narrow row must move the badge below the headline")

    rowWidth = 360.dp
    compose.waitForIdle()

    assertTrue(!badgeIsBelow(), "a wider row must return the badge to the trailing position")
  }

  @Test
  fun `supplied width lays out inside intrinsic height without a subcomposition`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.height(IntrinsicSize.Min)) {
            IslandRow(
              headline = "Note",
              leadingContent = { Box(Modifier.testTag("leading").size(AppTheme.sizes.shapedIcon)) },
              trailing = { Text("Add", modifier = Modifier.testTag("badge")) },
              avoidCrowdedTrailing = true,
              availableWidth = 160.dp,
            )
          }
        }
      }
    }
    compose.waitForIdle()

    compose.onNodeWithText("Note").assertExists()
    compose.onNodeWithTag("badge", useUnmergedTree = true).assertExists()
  }

  @Test
  fun `badge moves below when the supporting text breaks mid-word`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(160.dp)) {
            IslandRow(
              headline = "Note",
              supporting = LONG_SUPPORTING,
              trailing = { Text("Add", modifier = Modifier.testTag("badge")) },
              avoidCrowdedTrailing = true,
            )
          }
        }
      }
    }
    compose.waitForIdle()

    assertTrue(badgeIsBelow("Note"), "a long supporting text must move the badge below")
  }

  /** A one-line Material list item keeps its leading icon centered at the normal font size. */
  @Test
  fun `one line row centers the leading icon`() {
    compose.setContent {
      AppTheme {
        Surface {
          IslandRow(
            headline = "Note",
            leadingContent = { Box(Modifier.testTag("leading").size(AppTheme.sizes.shapedIcon)) },
            modifier = Modifier.testTag("row"),
          )
        }
      }
    }
    compose.waitForIdle()

    val row = compose.onNodeWithTag("row").fetchSemanticsNode().boundsInRoot
    val icon =
      compose.onNodeWithTag("leading", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      abs(icon.center.y - row.center.y) <= tolerance,
      "leading icon center ${icon.center.y} differs from row center ${row.center.y}",
    )
  }

  @Test
  fun `row without badge avoidance renders inside intrinsic height`() {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.height(IntrinsicSize.Min)) {
            IslandRow(
              headline = "Note",
              trailing = { Text("Add") },
              avoidCrowdedTrailing = false,
            )
          }
        }
      }
    }
    compose.waitForIdle()

    compose.onNodeWithText("Note").assertExists()
  }

  private fun render(supplyWidth: Boolean = false) {
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(rowWidth)) {
            IslandRow(
              headline = headline,
              trailing = { Text("Add", modifier = Modifier.testTag("badge")) },
              avoidCrowdedTrailing = true,
              availableWidth = if (supplyWidth) rowWidth else null,
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun badgeIsBelow(text: String = headline): Boolean {
    val headlineBounds =
      compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val badgeBounds =
      compose.onNodeWithTag("badge", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    return badgeBounds.top >= headlineBounds.bottom
  }

  private companion object {
    const val LONG_HEADLINE = "longunbreakableheadlineword"
    const val LONG_SUPPORTING = "longunbreakablesupportingtextwordthatislongerthantherow"
  }
}
