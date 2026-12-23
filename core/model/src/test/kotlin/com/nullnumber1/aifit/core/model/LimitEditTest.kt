package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

private const val LIMIT = 10
private const val FULL = "0123456789"

/** The rule of #702. In the expected texts "|" is the cursor. */
class LimitEditTest {
  @Test
  fun `a full text accepts nothing at the start in the middle and at the end`() {
    assertEquals("|0123456789", insert(FULL, 0, "ab"))
    assertEquals("0123|456789", insert(FULL, 4, "ab"))
    assertEquals("0123456789|", insert(FULL, 10, "ab"))
  }

  @Test
  fun `a paste is cut to the room that is left`() {
    assertEquals("abcd|012345", insert("012345", 0, "abcdef"))
    assertEquals("012abcd|345", insert("012345", 3, "abcdef"))
    assertEquals("012345abcd|", insert("012345", 6, "abcdef"))
  }

  @Test
  fun `an edit that fits is not changed`() {
    assertEquals(LimitedEdit.Accepted, limitEdit(EditedText("01234567", 4), "0123ab4567", LIMIT))
    assertEquals(LimitedEdit.Accepted, limitEdit(EditedText(FULL, 4), "012456789", LIMIT))
  }

  @Test
  fun `a replaced selection frees its room first`() {
    assertEquals("01abc|56789", replace(FULL, 2, 5, "abcdef"))
    assertEquals("abcdefghij|", replace(FULL, 0, 10, "abcdefghijkl"))
  }

  @Test
  fun `a paste that repeats letters of the selection is cut at its own end`() {
    assertEquals("012ab|56789", replace(FULL, 2, 5, "2abz4"))
  }

  @Test
  fun `as many characters fit as were deleted`() {
    assertEquals("01abc|56789", insert("0156789", 2, "abcd"))
  }

  @Test
  fun `a character of several code units is typed whole or not at all`() {
    listOf(SMILE, FLAG, TONED_HAND, FAMILY).forEach { symbol ->
      val fits = FULL.take(LIMIT - symbol.length)
      assertEquals("0$symbol|" + fits.drop(1), insert(fits, 1, symbol))
      assertEquals(fits + symbol + "|", insert(fits, fits.length, symbol))

      val tight = FULL.take(LIMIT - symbol.length + 1)
      assertEquals("0|" + tight.drop(1), insert(tight, 1, symbol))
      assertEquals("$tight|", insert(tight, tight.length, symbol))
    }
  }

  @Test
  fun `a paste stops before a character that does not fit whole`() {
    assertEquals("012a|3456", insert("0123456", 3, "a$FLAG"))
  }

  @Test
  fun `a short character after the first one that does not fit is not tried`() {
    assertEquals("01234567|", insert("01234567", 8, "${FLAG}a"))
  }

  @Test
  fun `a skin tone does not join the last character when it does not fit`() {
    assertEquals("01234567$HAND|", insert("01234567$HAND", 10, "\uD83C\uDFFD"))
  }

  @Test
  fun `an inserted flag does not pair with a symbol before the cursor`() {
    val half = "\uD83C\uDDE6"

    assertEquals("0123$half$FLAG|", insert("0123$half", 6, FLAG + FLAG))
    assertEquals("0123$half|67", insert("0123${half}67", 6, FLAG))
  }

  @Test
  fun `a selection stays when nothing of its replacement fits`() {
    val before = EditedText(FULL, 2, 5)

    assertEquals(LimitedEdit.Rejected, limitEdit(before, "01${FLAG}56789", LIMIT))
  }

  @Test
  fun `a word replaced around the cursor keeps the text on both sides`() {
    // The keyboard corrects "wrod" while the cursor stands after it.
    val edit = limitEdit(EditedText("012 wrod 9", 8), "012 world 9", LIMIT)

    assertEquals(LimitedEdit.Cut(7, 8), edit)
    assertEquals("012 word 9", "012 world 9".removeRange(7, 8))
  }

  @Test
  fun `a change away from the cursor does not split an emoji`() {
    // Both faces begin with the same code unit.
    val edit = limitEdit(EditedText("0123${SMILE}6789", 0), "0123\uD83D\uDE01ab6789", LIMIT)

    assertEquals(LimitedEdit.Cut(6, 8), edit)
  }

  @Test
  fun `a moved selection in a text over the limit deletes nothing`() {
    val text = "0123456789ab"

    assertEquals(LimitedEdit.Accepted, limitEdit(EditedText(text, 2, 5), text, LIMIT))
  }

  @Test
  fun `typing in a text over the limit deletes nothing`() {
    assertEquals("0123|456789ab", insert("0123456789ab", 4, "x"))
    assertEquals(
      LimitedEdit.Accepted,
      limitEdit(EditedText("0123456789ab", 4), "012456789ab", LIMIT),
    )
  }

  private fun insert(text: String, at: Int, inserted: String) = replace(text, at, at, inserted)

  private fun replace(text: String, start: Int, end: Int, inserted: String): String {
    val after = text.replaceRange(start, end, inserted)
    return when (val edit = limitEdit(EditedText(text, start, end), after, LIMIT)) {
      LimitedEdit.Accepted -> after.withCursor(start + inserted.length)
      LimitedEdit.Rejected -> text.withCursor(end)
      is LimitedEdit.Cut -> after.removeRange(edit.start, edit.end).withCursor(edit.start)
    }
  }

  private fun String.withCursor(at: Int) = take(at) + "|" + drop(at)

  private companion object {
    const val SMILE = "\uD83D\uDE00"
    const val HAND = "\uD83D\uDC4D"
    const val FLAG = "\uD83C\uDDE6\uD83C\uDDFA"
    const val TONED_HAND = "\uD83D\uDC4D\uD83C\uDFFD"
    const val FAMILY = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
  }
}
