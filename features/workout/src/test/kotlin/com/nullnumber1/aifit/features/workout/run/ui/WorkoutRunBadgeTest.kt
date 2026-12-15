package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The hero badge names the run state, not the workout title or the block. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunBadgeTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `english hero badge says the run is in progress while running`() {
    render(running())
    compose.onNodeWithText("In progress").assertIsDisplayed()
  }

  @Test
  fun `english hero badge is hidden when the run is finished`() {
    render(finished())
    compose.onNodeWithText("In progress").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `russian hero badge says the run is in progress while running`() {
    render(running())
    compose.onNodeWithText("Идёт тренировка").assertIsDisplayed()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `russian badge fits a narrow window at double font`() {
    val layout = renderAndMeasure()
    assertEquals(BADGE_LABEL, layout.layoutInput.text.toString())
    val bounds =
      compose.onNodeWithText(BADGE_LABEL, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    assertTrue(
      bounds.left >= root.left && bounds.right <= root.right,
      "the hero badge is off screen",
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w300dp-h800dp-xxhdpi", fontScale = 2f)
  fun `russian badge wraps only between words at double font`() {
    val layout = renderAndMeasure()
    assertFalse(layout.hasVisualOverflow, "the hero badge is cut")

    val text = layout.layoutInput.text.toString()
    val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
    val laidOutWords =
      (0 until layout.lineCount).flatMap { line ->
        text
          .substring(layout.getLineStart(line), layout.getLineEnd(line))
          .split(Regex("\\s+"))
          .filter { it.isNotEmpty() }
      }
    assertTrue(layout.lineCount > 1, "the hero badge did not wrap on a narrow window")
    assertEquals(words, laidOutWords, "the hero badge wrapped inside a word")
  }

  private fun renderAndMeasure(): TextLayoutResult {
    render(running())
    val node = compose.onNodeWithText(BADGE_LABEL, useUnmergedTree = true)
    val layouts = mutableListOf<TextLayoutResult>()
    val action =
      checkNotNull(node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action)
    assertEquals(true, action(layouts))
    return layouts.single()
  }

  private fun running(): RunUiState = sampleRunState().copy(isFinished = false)

  private fun finished(): RunUiState = sampleRunState().copy(isFinished = true)

  private fun render(state: RunUiState) {
    compose.setContent {
      AppTheme {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.waitForIdle()
  }
}

private const val BADGE_LABEL = "Идёт тренировка"
