package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.text.SpanStyle
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.label.DoseSegment
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which spaces of a dose chip become no-break spaces (#440, clarification 4). */
class DoseLineBreaksTest {

  private val rest = DosePart("1", "мин", followers = listOf(DoseSegment("30", "с отдыха")))

  @Test
  fun `words keep reading order and mark every joint`() {
    val words = rest.words()
    assertEquals(listOf("1", "мин", "30", "с", "отдыха"), words.words.map { it.text })
    assertEquals(listOf(true, false, true, false, false), words.words.map { it.number })
    assertEquals(
      listOf(DoseJoint.NumberUnit, DoseJoint.Pair, DoseJoint.NumberUnit, DoseJoint.UnitWord),
      words.joints,
    )
  }

  @Test
  fun `unit first and qualifier words join their pair`() {
    val words = DosePart("7", "RPE", unitFirst = true, qualifier = "per set").words()
    assertEquals(listOf("RPE", "7", "per", "set"), words.words.map { it.text })
    assertEquals(
      listOf(DoseJoint.NumberUnit, DoseJoint.UnitWord, DoseJoint.UnitWord),
      words.joints,
    )
  }

  @Test
  fun `a text that fits one line keeps every plain space`() {
    assertEquals(listOf(false, false, false, false), keptJoints(rest.words()) { _, _ -> true })
  }

  @Test
  fun `pairs that fit break only between pairs`() {
    val kept = keptJoints(rest.words(), fitsWidth(maxWords = 3))
    assertEquals(listOf(true, false, true, true), kept)
    assertEquals(
      "1${NO_BREAK_SPACE}мин 30${NO_BREAK_SPACE}с${NO_BREAK_SPACE}отдыха",
      rest.words().drawn(kept, SpanStyle()).text,
    )
  }

  @Test
  fun `a pair wider than the line breaks between its unit words`() {
    val kept = keptJoints(rest.words(), fitsWidth(maxWords = 2))
    // "1 мин" fits whole; in "30 с отдыха" only the number keeps its first unit word.
    assertEquals(listOf(true, false, true, false), kept)
  }

  @Test
  fun `a number parts from its unit only when the two are wider than the line`() {
    val kept = keptJoints(DosePart("10", "повторений").words(), fitsWidth(maxWords = 1))
    assertEquals(listOf(false), kept)
  }

  /** A line holds at most [maxWords] words, whatever they are. */
  private fun fitsWidth(maxWords: Int): (Int, Int) -> Boolean = { from, to ->
    to - from + 1 <= maxWords
  }
}
