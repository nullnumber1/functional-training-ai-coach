package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

class FreeTextTest {
  @Test
  fun `short text is left alone`() {
    assertEquals("short", "short".limitFreeText())
  }

  @Test
  fun `text over the cap is cut to the cap`() {
    val cut = "x".repeat(FREE_TEXT_MAX_LENGTH + 1).limitFreeText()

    assertEquals(FREE_TEXT_MAX_LENGTH, cut.length)
    assertEquals("x".repeat(FREE_TEXT_MAX_LENGTH), cut)
  }

  @Test
  fun `a cut does not leave half of an emoji`() {
    val cut = ("x".repeat(FREE_TEXT_MAX_LENGTH - 1) + "\uD83D\uDE00").limitFreeText()

    assertEquals(FREE_TEXT_MAX_LENGTH - 1, cut.length)
    assertEquals("x".repeat(FREE_TEXT_MAX_LENGTH - 1), cut)
  }

  @Test
  fun `a cut at the end keeps a joined character whole or drops it`() {
    listOf(FLAG, TONED_HAND, FAMILY, KEYCAP, ACCENTED, CONJUNCT).forEach { symbol ->
      val fits = "x".repeat(INVENTORY_NOTE_MAX_LENGTH - symbol.length)

      assertEquals(fits + symbol, (fits + symbol + "y").limitInventoryNote())
      assertEquals(fits + "x", (fits + "x" + symbol).limitInventoryNote())
    }
  }

  private companion object {
    const val FLAG = "\uD83C\uDDE6\uD83C\uDDFA"
    const val KEYCAP = "1\uFE0F\u20E3"
    const val ACCENTED = "e\u0301"
    const val CONJUNCT = "\u0915\u094D\u0937"
    const val TONED_HAND = "\uD83D\uDC4D\uD83C\uDFFD"
    const val FAMILY = "\uD83D\uDC68\u200D\uD83D\uDC69\u200D\uD83D\uDC67"
  }
}
