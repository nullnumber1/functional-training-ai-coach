package com.nullnumber1.aifit.features.history.progress

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.breaksWord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistorySwitcherScreen
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.assertTextWithinBounds
import com.nullnumber1.aifit.features.history.list.HistoryListUiState
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The repeated-run title wraps at word boundaries only. Automatic hyphenation is off: it inserts
 * hyphens into ordinary words and renders differently on the device than in the test layout. A
 * compound name gets a break opportunity after the hyphen it already contains, in the display text.
 */
@RunWith(AndroidJUnit4::class)
class RepeatedRunTitleLineBreakTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w320dp-h800dp-xxhdpi")
  fun `Russian title keeps words whole at 320 dp`() = checkTitle(RUSSIAN_PLACE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `Russian title keeps words whole at 320 dp and double font`() =
    checkTitle(RUSSIAN_PLACE_NARROW)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w412dp-h891dp-xxhdpi")
  fun `Russian title keeps words whole at 412 dp`() = checkTitle(RUSSIAN_PLACE)

  @Test
  @Config(sdk = [35], qualifiers = "ru-w412dp-h891dp-xxhdpi", fontScale = 2f)
  fun `Russian title keeps words whole at 412 dp and double font`() = checkTitle(RUSSIAN_PLACE)

  @Test
  @Config(sdk = [35], qualifiers = "en-w320dp-h800dp-xxhdpi")
  fun `English title keeps words whole at 320 dp`() = checkTitle(ENGLISH_PLACE)

  @Test
  @Config(sdk = [35], qualifiers = "en-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `English title keeps words whole at 320 dp and double font`() = checkTitle(ENGLISH_PLACE)

  @Test
  @Config(sdk = [35], qualifiers = "en-w412dp-h891dp-xxhdpi")
  fun `English title keeps words whole at 412 dp`() = checkTitle(ENGLISH_PLACE)

  @Test
  @Config(sdk = [35], qualifiers = "en-w412dp-h891dp-xxhdpi", fontScale = 2f)
  fun `English title keeps words whole at 412 dp and double font`() = checkTitle(ENGLISH_PLACE)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `title keeps its typography with paragraph breaking and no hyphenation`() {
    val title = showTitle("Riverside Park")
    val actual = title.layout.layoutInput
    val expected = layoutOf(STYLE_PROBE).layoutInput

    assertEquals(
      expected.style.copy(lineBreak = LineBreak.Paragraph, hyphens = Hyphens.None),
      actual.style,
    )
    assertEquals(expected.maxLines, actual.maxLines)
    assertEquals(expected.overflow, actual.overflow)
    assertEquals(expected.softWrap, actual.softWrap)
  }

  private fun checkTitle(place: String) {
    val title = showTitle(place)

    assertTrue(title.layout.lineCount > 1, "the long title must wrap: ${visibleLines(title)}")
    assertEquals(Hyphens.None, title.layout.layoutInput.style.hyphens)
    assertFalse(title.layout.breaksWord(), "title breaks inside a word: ${visibleLines(title)}")
    assertNumberAndUnitTogether(title)
    assertTextWithinBounds(compose, title.text)
  }

  private data class Title(val text: String, val layout: TextLayoutResult)

  private fun showTitle(place: String): Title {
    val distance = titleDistanceLabel(5f, label(R.string.progress_running_km), Locale.ENGLISH)
    val shown = label(R.string.progress_repeated_run_title, place, distance).breakableAfterHyphens()
    val running = requireNotNull(repeatedRunsProgress.running)
    val repeated = running.repeated.first().copy(place = PlaceLabel.Named(place))
    val state = repeatedRunsProgress.copy(running = running.copy(repeated = listOf(repeated)))
    compose.setContent {
      AppTheme {
        HistorySwitcherScreen(
          view = HistoryView.Progress,
          onSelectView = {},
          listState = HistoryListUiState.Loading,
          progressState = state,
          onOpen = {},
          onSelectExercise = {},
          onRetryLoad = {},
        )
        // Same theme and content color as the title, without the line-break overrides.
        TonalBackground { Text(STYLE_PROBE, style = MaterialTheme.typography.titleMedium) }
      }
    }
    return Title(shown, layoutOf(shown))
  }

  /** The non-breaking space between the number and the unit must never become a line break. */
  private fun assertNumberAndUnitTogether(title: Title) {
    val joined = title.text.indexOf('\u00A0')
    assertTrue(joined > 0, "the title must join the number and the unit")
    for (line in 0 until title.layout.lineCount) {
      assertTrue(
        title.layout.getLineEnd(line, visibleEnd = true) != joined,
        "number and unit are split across lines: ${visibleLines(title)}",
      )
    }
    assertTrue(
      visibleLines(title).any { it.indexOf('\u00A0') >= 0 },
      "number and unit must appear on the same line: ${visibleLines(title)}",
    )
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

  private fun layoutOf(text: String): TextLayoutResult {
    val node =
      compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().single()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
      "no text layout for $text",
    )
    return layouts.single()
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private companion object {
    const val RUSSIAN_PLACE = "Физкультурно-оздоровительный комплекс Заречье"
    // At double font on the narrowest screen even a whole word of the long name exceeds the card,
    // so the break-after-hyphen case uses a compound whose parts both fit on a line.
    const val RUSSIAN_PLACE_NARROW = "Физкультурно-комплекс Заречье"
    const val ENGLISH_PLACE = "Riverside-Community Sports Centre"
    const val STYLE_PROBE = "Style probe"
  }
}
