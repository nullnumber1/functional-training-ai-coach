package com.nullnumber1.aifit.core.ui.label

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class NumberFormatTest {

  private val russian = Locale.forLanguageTag("ru")

  @Test
  fun `whole number drops the trailing zero`() =
    assertEquals("60", formatNumber(60.0, Locale.ENGLISH))

  @Test
  fun `fraction keeps one significant digit`() =
    assertEquals("62.5", formatNumber(62.5, Locale.ENGLISH))

  @Test
  fun `fractional part with trailing zeros is dropped`() =
    assertEquals("7", formatNumber(7.0, Locale.ENGLISH))

  @Test
  fun `fraction beyond one digit is rounded`() =
    assertEquals("0.1", formatNumber(0.125, Locale.ENGLISH))

  @Test fun `zero`() = assertEquals("0", formatNumber(0.0, Locale.ENGLISH))

  @Test
  fun `Russian locale uses a comma decimal separator`() =
    assertEquals("62,5", formatNumber(62.5, russian))

  @Test
  fun `English locale uses a dot decimal separator`() =
    assertEquals("62.5", formatNumber(62.5, Locale.ENGLISH))

  @Test
  fun `Russian whole number has no fraction`() = assertEquals("60", formatNumber(60.0, russian))

  @Test
  fun `Russian locale keeps numbers compact without grouping`() =
    assertEquals("21100", formatNumber(21_100.0, russian))

  @Test
  fun `editable number keeps every fraction digit in English`() =
    assertEquals("1.23", formatEditableNumber(1.23, Locale.ENGLISH))

  @Test
  fun `editable number keeps every fraction digit in Russian`() =
    assertEquals("1,23", formatEditableNumber(1.23, russian))

  @Test
  fun `editable whole number drops trailing zeros`() =
    assertEquals("60", formatEditableNumber(60.0, russian))
}
