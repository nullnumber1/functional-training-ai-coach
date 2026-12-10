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
}
