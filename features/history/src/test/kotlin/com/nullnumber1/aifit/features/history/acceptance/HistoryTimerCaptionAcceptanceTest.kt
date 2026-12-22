package com.nullnumber1.aifit.features.history.acceptance

import android.content.Context
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.toSize
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.label.labelRes
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private val emomTimer = noTimer.copy(intervalSec = 60, rounds = 14)
private val forTimeTimer = noTimer.copy(timeCapSec = 840)
private val intervalsTimer = noTimer.copy(workSec = 40, restSec = 20, rounds = 14)

/**
 * Acceptance tests of #643 on the timer row of a block: a caption next to the values says what they
 * are. The tests do not fix its wording. Every timer here has the number 14 in one of its values.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryTimerCaptionAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test fun `an AMRAP timer has a caption`() = checkCaption(BlockFormat.Amrap, amrapTimer)

  @Test fun `an EMOM timer has a caption`() = checkCaption(BlockFormat.Emom, emomTimer)

  @Test fun `a time cap has a caption`() = checkCaption(BlockFormat.ForTime, forTimeTimer)

  @Test
  fun `an intervals timer has a caption`() = checkCaption(BlockFormat.Intervals, intervalsTimer)

  @Test fun `a Tabata timer has a caption`() = checkCaption(BlockFormat.Tabata, intervalsTimer)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `an AMRAP timer has a Russian caption`() = checkCaption(BlockFormat.Amrap, amrapTimer)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `an EMOM timer has a Russian caption`() = checkCaption(BlockFormat.Emom, emomTimer)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a time cap has a Russian caption`() = checkCaption(BlockFormat.ForTime, forTimeTimer)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `an intervals timer has a Russian caption`() =
    checkCaption(BlockFormat.Intervals, intervalsTimer)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a Tabata timer has a Russian caption`() = checkCaption(BlockFormat.Tabata, intervalsTimer)

  /** Stored timers may lack a value; the one that is left still needs its caption. */
  @Test
  fun `a timer with a single value has a caption`() =
    checkCaption(BlockFormat.Emom, noTimer.copy(rounds = 14))

  @Test
  @Config(qualifiers = "en-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `the caption is whole at double font in a narrow window`() = checkWholeCaption()

  @Test
  @Config(qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `the Russian caption is whole at double font in the narrowest window`() = checkWholeCaption()

  /** Without a value there is nothing to caption: the island holds the exercise only. */
  @Test
  fun `a block without timer values has no timer row`() {
    compose.showBlocks(
      listOf(
        historyBlock(BlockFormat.Sets),
        historyBlock(BlockFormat.Flow),
        historyBlock(BlockFormat.Amrap),
      ),
    )

    val blocks = compose.shownBlocks()
    assertBlockCount(3, blocks)
    assertEquals(listOf(1, 1, 1), blocks.map { it.rows.size }, "rows of each block")
  }

  private fun checkCaption(format: BlockFormat, timer: TimerSpec) {
    val block = historyBlock(format, timer)
    compose.showBlocks(listOf(block))

    val caption = captions(timerRow()).joinToString(" ") { it.shownText() }
    val russian = context.resources.configuration.locales[0].language == "ru"
    assertEquals(
      russian,
      caption.any { it in 'а'..'я' || it in 'А'..'Я' },
      "the caption is in the wrong language: \"$caption\"",
    )
    // The block title already shows both; neither says what the value is.
    listOf(block.kind.labelRes(), format.labelRes())
      .map { context.getString(it) }
      .forEach { title ->
        assertFalse(caption.equals(title, ignoreCase = true), "the caption repeats \"$title\"")
      }
  }

  private fun checkWholeCaption() {
    compose.showBlocks(listOf(historyBlock(BlockFormat.Intervals, intervalsTimer)))

    val row = timerRow()
    val values = row.descendants().filter { it.spokenText().isNotEmpty() }.map { it.bounds() }
    captions(row).forEach { caption ->
      val text = caption.shownText()
      val layouts = mutableListOf<TextLayoutResult>()
      val drawn = caption.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
      assertTrue(drawn == true, "no text layout for \"$text\"")
      val layout = layouts.single()
      // hasVisualOverflow is also true for a whole text at font scale two (see LayoutGuard), so
      // the width the words need is compared with the width they got.
      val intrinsics = layout.multiParagraph.intrinsics
      val needed =
        if (layout.lineCount == 1) intrinsics.maxIntrinsicWidth else intrinsics.minIntrinsicWidth
      assertFalse(
        layout.didOverflowHeight || needed > layout.size.width + 1f,
        "\"$text\" is cut",
      )
      (0 until layout.lineCount - 1).forEach { line ->
        val last = text[layout.getLineEnd(line) - 1]
        assertTrue(last.isWhitespace() || last == '-', "\"$text\" breaks inside a word")
      }
      val bounds = caption.bounds()
      val inside = row.bounds()
      assertTrue(
        bounds.left >= inside.left && bounds.right <= inside.right,
        "\"$text\" leaves its row: $bounds, $inside",
      )
      assertTrue(values.none { it.overlaps(bounds) }, "\"$text\" lies on a value")
    }
  }

  /** The island row that speaks the value 14. */
  private fun timerRow(): SemanticsNode {
    val value = Regex("""\b14\b""")
    val rows =
      compose.shownBlocks().single().rows.filter { row ->
        row.descendants().any { value.containsMatchIn(it.spokenText()) }
      }
    assertEquals(1, rows.size, "rows with the timer value")
    return rows.single()
  }

  /**
   * Texts of the row beside the values. A value is a chip that speaks a description; the unmerged
   * tree still holds the text the chip replaces, and that text is not a caption.
   */
  private fun captions(row: SemanticsNode): List<SemanticsNode> {
    val captions =
      row.children
        .flatMap { it.outsideValues() }
        .filter { node ->
          node.shownText().any { it.isLetter() }
        }
    assertTrue(captions.isNotEmpty(), "the timer row has no caption")
    return captions
  }

  private fun SemanticsNode.outsideValues(): List<SemanticsNode> =
    if (spokenText().isNotEmpty()) emptyList()
    else listOf(this) + children.flatMap { it.outsideValues() }

  private fun SemanticsNode.bounds(): Rect = Rect(positionInRoot, size.toSize())
}
