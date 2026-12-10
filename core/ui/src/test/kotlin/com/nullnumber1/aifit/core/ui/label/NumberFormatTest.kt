package com.nullnumber1.aifit.core.ui.label

import kotlin.test.Test
import kotlin.test.assertEquals

class NumberFormatTest {

  @Test fun `whole number drops the trailing zero`() = assertEquals("60", formatNumber(60.0))

  @Test fun `fraction keeps significant digits`() = assertEquals("62.5", formatNumber(62.5))

  @Test
  fun `fractional part with trailing zeros is dropped`() = assertEquals("7", formatNumber(7.0))

  @Test fun `small fraction keeps the dot`() = assertEquals("0.125", formatNumber(0.125))

  @Test fun `zero`() = assertEquals("0", formatNumber(0.0))
}
