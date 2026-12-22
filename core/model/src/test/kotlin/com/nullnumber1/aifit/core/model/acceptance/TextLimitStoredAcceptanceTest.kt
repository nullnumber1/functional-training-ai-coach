package com.nullnumber1.aifit.core.model.acceptance

import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.core.model.limitInventoryNote
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Acceptance tests of #702: a stored text over the limit is cut before a character that does not
 * fit whole. The limits are written out, as the user sees them in the counters.
 */
class TextLimitStoredAcceptanceTest {

  @Test fun `a simple emoji is cut whole`() = assertCutWhole("\uD83D\uDE00")

  @Test fun `a flag is cut whole`() = assertCutWhole("\uD83C\uDDEB\uD83C\uDDEE")

  @Test fun `an emoji with a skin tone is cut whole`() = assertCutWhole("\uD83D\uDC4D\uD83C\uDFFD")

  @Test
  fun `a family is cut whole`() = assertCutWhole("\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67")

  @Test fun `a letter with a separate accent is cut whole`() = assertCutWhole("e\u0301")

  @Test
  fun `of two flags the one that fits stays`() {
    val flag = "\uD83C\uDDEB\uD83C\uDDEE"

    assertEquals("x".repeat(294) + flag, ("x".repeat(294) + flag + flag).limitInventoryNote())
    assertEquals("x".repeat(1_994) + flag, ("x".repeat(1_994) + flag + flag).limitFreeText())
  }

  @Test
  fun `plain text is cut at the limit and a shorter one is not changed`() {
    assertEquals("x".repeat(300), "x".repeat(305).limitInventoryNote())
    assertEquals("x".repeat(2_000), "x".repeat(2_005).limitFreeText())
    assertEquals("note", "note".limitInventoryNote())
    assertEquals("", "".limitFreeText())
  }

  /** The character is tried at every place where only a part of it fits, and where it fits. */
  private fun assertCutWhole(character: String) {
    (1 until character.length).forEach { room ->
      val note = "x".repeat(300 - room)
      assertEquals(note, (note + character).limitInventoryNote(), "a note with room for $room")
      val text = "x".repeat(2_000 - room)
      assertEquals(text, (text + character).limitFreeText(), "a text with room for $room")
    }
    val fits = "x".repeat(300 - character.length) + character
    assertEquals(fits, (fits + "yz").limitInventoryNote(), "a note where it fits")
  }
}
