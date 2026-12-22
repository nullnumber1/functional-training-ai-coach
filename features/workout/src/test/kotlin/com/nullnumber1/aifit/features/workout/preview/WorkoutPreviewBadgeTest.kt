package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.model.BlockUi
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The highlighted block of a not-yet-started workout is "up next", never "current block". */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewBadgeTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `preview badge says up next and never current block`() {
    setContent()

    assertBadge("Up next")
    assertNoCurrentBlock()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `preview badge uses the localized up next label`() {
    setContent()

    assertBadge("Следующий")
    assertNoCurrentBlock()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `preview badge stays whole at double font on a narrow window`() {
    setContent()
    val text = "Следующий"
    val badge =
      compose.onNodeWithText(text, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
    val node = badge.fetchSemanticsNode()

    val layouts = mutableListOf<TextLayoutResult>()
    assertEquals(true, node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts))
    val layout = layouts.single()
    for (line in 0 until layout.lineCount) {
      val end = layout.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == text.length || text[end].isWhitespace(),
        "$text breaks inside a word at $end",
      )
    }
    assertTrue(
      layout.size.width <= layout.layoutInput.constraints.maxWidth,
      "badge text is cut sideways",
    )
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    assertTrue(node.boundsInRoot.left >= root.left, "badge is cut on the left")
    assertTrue(node.boundsInRoot.right <= root.right, "badge is cut on the right")

    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/workout_preview_ru_badge_large_font_light.png")
  }

  private fun assertBadge(text: String) {
    compose.onNodeWithText(text, useUnmergedTree = true).performScrollTo().assertIsDisplayed()
  }

  private fun assertNoCurrentBlock() {
    for (text in listOf("Current block", "Текущий блок")) {
      compose.onAllNodesWithText(text, useUnmergedTree = true).assertCountEquals(0)
      compose.onAllNodesWithContentDescription(text, substring = true).assertCountEquals(0)
    }
  }

  private fun setContent() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface {
          WorkoutPreviewScreen(
            state =
              PreviewUiState.Content(
                title = "Full body strength",
                rationale = "Push and pull in balance.",
                estimatedMinutes = 45,
                blocks =
                  listOf(
                    BlockUi(
                      index = 0,
                      kind = BlockKind.Warmup,
                      format = BlockFormat.Flow,
                      timer = TimerSpec(600, null, null, null, null, null),
                      items = emptyList(),
                      note = null,
                      completed = false,
                      locked = false,
                    ),
                  ),
                feedback = "",
                reworking = false,
                reworkError = null,
              ),
            onBack = {},
            onStart = {},
            onItemClick = { _, _ -> },
            onTimerClick = {},
            onAddItem = {},
            onConfirmSuggestion = { _, _ -> },
            feedbackField = rememberTextFieldState(),
            onRework = {},
            onDismissConfirmError = {},
          )
        }
      }
    }
  }
}
