package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Russian screenshot coverage for the run screen, kept separate from the large English suite. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class WorkoutRunRussianScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun ruLight() {
    render()
    compose.onRoot().captureRoboImage("src/test/screenshots/run_ru_light.png")
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large font keeps the toolbar inside the screen`() {
    render()
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val actionNode = compose.onNodeWithText(label(R.string.run_next_block))
    val action = actionNode.fetchSemanticsNode().boundsInRoot
    assertTrue(action.left >= root.left && action.right <= root.right)
    assertTrue(action.top >= root.top && action.bottom <= root.bottom)
    assertFits(textLayout(actionNode), "toolbar action")

    val captionNode = compose.onNodeWithText(label(R.string.run_positions), useUnmergedTree = true)
    val captionBounds = captionNode.fetchSemanticsNode().boundsInRoot
    assertTrue(captionBounds.left >= root.left && captionBounds.right <= root.right)
    assertTrue(captionBounds.top >= root.top && captionBounds.bottom <= root.bottom)
    assertFits(textLayout(captionNode), "section caption")

    compose.onRoot().captureRoboImage("src/test/screenshots/run_ru_large_font_light.png")
  }

  /** The counter shows the number once: the plural label next to it has no number (PR #473). */
  @Test
  fun `ru rounds counter shows the number once`() {
    render(sampleRunState().copy(canCountRounds = true, roundsCounted = 3))
    assertTrue(
      compose.onAllNodesWithText("3", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty(),
    )
    compose.onNodeWithText("раунда выполнено", useUnmergedTree = true).assertExists()
    assertEquals(
      0,
      compose
        .onAllNodesWithText("3 раунда", substring = true, useUnmergedTree = true)
        .fetchSemanticsNodes()
        .size,
    )
  }

  private fun render(state: RunUiState = sampleRunState()) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
  }

  private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    assertEquals(true, laidOut)
    return results.single()
  }

  private fun assertFits(layout: TextLayoutResult, label: String) {
    assertEquals(1, layout.lineCount, "$label wraps")
    assertTrue(
      layout.size.width <= layout.layoutInput.constraints.maxWidth,
      "$label is cut sideways",
    )
    assertTrue(
      layout.size.height <= layout.layoutInput.constraints.maxHeight,
      "$label is cut vertically",
    )
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
