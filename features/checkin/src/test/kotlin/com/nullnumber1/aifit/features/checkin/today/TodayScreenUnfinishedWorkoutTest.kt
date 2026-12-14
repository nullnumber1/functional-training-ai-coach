package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.material3.Surface
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TodayScreenUnfinishedWorkoutTest {

  @get:Rule val compose = createComposeRule()

  private val placed = SemanticsMatcher("is placed") { it.layoutInfo.isPlaced }

  @Test
  fun `an unfinished workout shows its start date instead of the daily heading in English`() {
    setContent(unfinished = true)

    compose.onNodeWithText("Unfinished workout").assertExists()
    compose.onNodeWithText("Dec 9").assertExists()
    compose.onNodeWithText("Workout of the day").assertDoesNotExist()
    compose.onNodeWithText("Continue").assertExists()
    compose.onNodeWithText("Generate a new one").assertExists()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `an unfinished workout shows its start date instead of the daily heading in Russian`() {
    setContent(unfinished = true)

    compose.onNodeWithText("Незавершённая тренировка").assertExists()
    compose.onNodeWithText("9 дек.").assertExists()
    compose.onNodeWithText("Тренировка дня").assertDoesNotExist()
    compose.onNodeWithText("Продолжить").assertExists()
    compose.onNodeWithText("Составить новую").assertExists()
  }

  @Test
  fun `a workout started today keeps the daily heading and has no date line`() {
    setContent(unfinished = false)

    compose.onNodeWithText("Workout of the day").assertExists()
    compose.onNodeWithText("Unfinished workout").assertDoesNotExist()
    compose.onNodeWithText("Dec 9").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `the unfinished heading fits the narrow window at double font scale`() {
    setContent(unfinished = true)

    val screen = compose.onRoot().fetchSemanticsNode().size
    listOf("Незавершённая тренировка", "9 дек.").forEach { text ->
      val bounds =
        compose
          .onNode(hasText(text) and placed, useUnmergedTree = true)
          .fetchSemanticsNode()
          .boundsInRoot
      assertTrue(
        "$text is clipped horizontally: $bounds",
        bounds.left >= 0f && bounds.right <= screen.width.toFloat(),
      )
      assertTrue(
        "$text is clipped vertically: $bounds",
        bounds.top >= 0f && bounds.bottom <= screen.height.toFloat(),
      )
    }
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `the unfinished heading wraps only at spaces in a narrow window`() {
    val layouts = mutableListOf<TextLayoutResult>()
    setContent(unfinished = true, onHeadingLayout = { layouts += it })

    val heading = "Незавершённая тренировка"
    val layout = layouts.last()
    assertEquals(heading, layout.layoutInput.text.toString())
    assertFalse(layout.hasVisualOverflow)
    (0 until layout.lineCount - 1).forEach { line ->
      val end = layout.getLineEnd(line, visibleEnd = true)
      assertTrue(
        "heading breaks inside a word on line $line at $end",
        end >= heading.length || heading[end].isWhitespace() || heading[end - 1].isWhitespace(),
      )
    }
  }

  private fun setContent(
    unfinished: Boolean,
    onHeadingLayout: (TextLayoutResult) -> Unit = {},
  ) {
    val next =
      NextWorkoutUi(
        "synthetic-workout",
        "Air Runner Intervals",
        45,
        listOf(BlockLine(BlockKind.Warmup, BlockFormat.Flow, 3)),
        true,
        unfinishedStart = if (unfinished) LocalDate.of(2026, 12, 9) else null,
      )
    compose.setContent {
      AppTheme {
        Surface {
          TodayScreen(
            TodayUiState.Ready(next, 5, false, null, DayPart.Evening),
            {},
            {},
            {},
            {},
            {},
            onHeadingLayout = onHeadingLayout,
          )
        }
      }
    }
  }
}
