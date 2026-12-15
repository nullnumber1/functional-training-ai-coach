package com.nullnumber1.aifit.features.catalog.detail

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The expanded title shares the 16 dp content column with the subtitle and the Overview card. It is
 * measured at the narrowest supported window with the largest accessibility font, where an end
 * inset that differs from the content gutter is visible.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
class ExerciseDetailTitleInsetsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `expanded title aligns with the content column on both sides`() {
    setContent()
    val title = bounds(DETAIL_TITLE_EXPANDED_TAG)
    val subtitle = bounds(DETAIL_SUBTITLE_TAG)
    val card = bounds(DETAIL_OVERVIEW_CARD_TAG)
    val tolerance = with(compose.density) { 1.dp.toPx() }

    assertTrue(
      abs(title.left - subtitle.left) <= tolerance,
      "title left ${title.left} differs from subtitle left ${subtitle.left}",
    )
    assertTrue(
      abs(title.right - card.right) <= tolerance,
      "title right ${title.right} differs from card right ${card.right}",
    )
  }

  @Test
  fun `expanded title wraps only between words within the double font line limit`() {
    setContent()
    val layout = layout()
    assertEquals(expandedTitleMaxLines(2f), layout.layoutInput.maxLines)
    assertEquals(TITLE, layout.layoutInput.text.text)
    for (line in 0 until layout.lineCount) {
      val end = layout.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == TITLE.length || TITLE[end].isWhitespace(),
        "title breaks inside a word at $end: ${visibleLines(layout)}",
      )
    }
  }

  private fun setContent() {
    val state =
      sampleDetailContent.copy(
        exercise = sampleDetailContent.exercise.copy(name = TITLE, nameEnglish = "Goblet Squat"),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }
    compose.waitForIdle()
  }

  private fun bounds(tag: String) = compose.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

  private fun layout(): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    val node = compose.onNodeWithTag(DETAIL_TITLE_EXPANDED_TAG).fetchSemanticsNode()
    check(node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true)
    return layouts.single()
  }

  private fun visibleLines(layout: TextLayoutResult): List<String> =
    (0 until layout.lineCount).map { line ->
      TITLE.substring(layout.getLineStart(line), layout.getLineEnd(line, visibleEnd = true)).trim()
    }

  private companion object {
    const val TITLE = "Приседания с гирей на груди"
  }
}
