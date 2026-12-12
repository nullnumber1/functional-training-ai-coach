package com.nullnumber1.aifit.features.history.progress

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextOverflow
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.assertTextWithinBounds
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The repeated-run title must keep whole words at narrow width and double font scale. A word that
 * cannot fit on a line at all may wrap, but only with a hyphen drawn by the line breaker.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
class RepeatedRunTitleLineBreakTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `Russian title breaks only at spaces and after an existing hyphen`() {
    val title = showTitle("Физкультурно-оздоровительный комплекс Заречье")
    val lines = visibleLines(title)

    assertTrue(title.layout.lineCount > 1, "the long title must wrap at narrow width")
    assertTrue(
      lines.any { it.endsWith("Физкультурно-") },
      "expected a line ending after the existing hyphen: $lines",
    )
    assertTrue(
      lines.any { it.contains("оздоровительный") },
      "the second half of the compound must stay whole: $lines",
    )
    assertWordBoundaries(title)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `English title breaks only at spaces`() {
    val title = showTitle("Riverside Community Sports Centre")
    val lines = visibleLines(title)

    assertTrue(title.layout.lineCount > 1, "the long title must wrap at narrow width")
    assertWordBoundaries(title)
    assertEquals(LineBreak.Paragraph, title.layout.layoutInput.style.lineBreak)
  }

  @Test
  fun `A single overlong word wraps with hyphenation enabled and stays in bounds`() {
    val longWord = "Физкультурнооздоровительныйкомплексзаречье"
    val title = showTitle(longWord)

    assertTrue(title.layout.lineCount > 1, "a word wider than the line must wrap")
    assertTextWithinBounds(compose, title.text)
    assertEquals(LineBreak.Paragraph, title.layout.layoutInput.style.lineBreak)
    assertEquals(Hyphens.Auto, title.layout.layoutInput.style.hyphens)
  }

  @Test
  fun `Title keeps its typography max lines and overflow`() {
    val title = showTitle("Riverside Park")
    val input = title.layout.layoutInput

    assertEquals(expectedTypography.fontSize, input.style.fontSize)
    assertEquals(expectedTypography.fontWeight, input.style.fontWeight)
    assertEquals(expectedTypography.lineHeight, input.style.lineHeight)
    assertEquals(Int.MAX_VALUE, input.maxLines)
    assertEquals(TextOverflow.Clip, input.overflow)
    assertTrue(input.softWrap)
  }

  private data class Title(val text: String, val layout: TextLayoutResult)

  private var expectedTypography: TextStyle = TextStyle()

  private fun showTitle(place: String): Title {
    val distance = "5 ${label(R.string.progress_running_km)}"
    val text = label(R.string.progress_repeated_run_title, place, distance)
    val running = requireNotNull(repeatedRunsProgress.running)
    val repeated = running.repeated.first().copy(place = PlaceLabel.Named(place))
    val state = repeatedRunsProgress.copy(running = running.copy(repeated = listOf(repeated)))
    compose.setContent {
      AppTheme {
        expectedTypography = MaterialTheme.typography.titleMedium
        ProgressScreen(state, {}, {})
      }
    }
    val node =
      compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().single()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
      "no text layout for $text",
    )
    return Title(text, layouts.single())
  }

  /** A line may end only before a space or immediately after a hyphen already in the text. */
  private fun assertWordBoundaries(title: Title) {
    val text = title.text
    for (line in 0 until title.layout.lineCount) {
      val end = title.layout.getLineEnd(line, visibleEnd = true)
      assertTrue(
        end == text.length || text[end].isWhitespace() || (end > 0 && text[end - 1] == '-'),
        "title breaks inside a word at $end: ${visibleLines(title)}",
      )
    }
  }

  private fun visibleLines(title: Title): List<String> =
    (0 until title.layout.lineCount).map { line ->
      title.text
        .substring(
          title.layout.getLineStart(line),
          title.layout.getLineEnd(line, visibleEnd = true),
        )
        .trim()
    }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)
}
