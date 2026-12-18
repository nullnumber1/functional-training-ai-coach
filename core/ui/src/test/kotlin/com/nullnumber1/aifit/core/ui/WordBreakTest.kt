package com.nullnumber1.aifit.core.ui

import com.nullnumber1.aifit.core.ui.component.breaksWord
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The word-character rule shared by the layout helpers that switch on a mid-word break. */
class WordBreakTest {

  @Test
  fun `break inside digits is a word break`() {
    assertTrue(breaksWord("123", 1))
    assertTrue(breaksWord("123", 2))
  }

  @Test
  fun `break inside a time is a word break`() {
    assertTrue(breaksWord("12:30", 1))
    assertTrue(breaksWord("12:30", 2))
    assertTrue(breaksWord("12:30", 3))
    assertTrue(breaksWord("12:30", 4))
  }

  @Test
  fun `break inside a decimal separator is a word break`() {
    assertTrue(breaksWord("2,5", 1))
    assertTrue(breaksWord("2,5", 2))
    assertTrue(breaksWord("2.5", 1))
    assertTrue(breaksWord("2.5", 2))
  }

  @Test
  fun `break between a digit and a letter is a word break`() {
    assertTrue(breaksWord("3x", 1))
    assertTrue(breaksWord("x3", 1))
  }

  @Test
  fun `break after a space is allowed`() {
    assertFalse(breaksWord("ab cd", 2))
    assertFalse(breaksWord("ab cd", 3))
    assertFalse(breaksWord("12 kg", 2))
  }

  @Test
  fun `break after a hyphen is allowed`() {
    assertFalse(breaksWord("ab-cd", 3))
    assertFalse(breaksWord("up-to-date", 3))
    assertFalse(breaksWord("up-to-date", 6))
  }

  @Test
  fun `separator without digits on both sides is not a word character`() {
    assertFalse(breaksWord("12.kg", 3))
    assertFalse(breaksWord("kg:12", 3))
  }
}
