package com.nullnumber1.aifit.core.ui.label

import kotlin.test.Test
import kotlin.test.assertEquals

class ValueFormatTest {

  @Test
  fun `pattern from a resource controls the order of value and unit`() {
    assertEquals("65 kg", formatValueWithUnit("%1${'$'}s %2${'$'}s", "65", "kg"))
    assertEquals("kg 65", formatValueWithUnit("%2${'$'}s %1${'$'}s", "65", "kg"))
  }

  @Test
  fun `unit first pattern takes the unit as its first argument`() {
    assertEquals("RPE 7", formatValueWithUnit("%2${'$'}s %1${'$'}s", "7", "RPE"))
  }
}
