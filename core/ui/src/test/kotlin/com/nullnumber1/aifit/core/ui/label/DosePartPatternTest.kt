package com.nullnumber1.aifit.core.ui.label

import kotlin.test.Test
import kotlin.test.assertEquals

class DosePartPatternTest {

  @Test
  fun `spoken follows the word order of the supplied resource pattern`() {
    assertEquals("kg 65", DosePart("65", "kg").spoken("%2${'$'}s %1${'$'}s"))
    assertEquals("RPE 7", DosePart("7", "RPE", unitFirst = true).spoken("%1${'$'}s %2${'$'}s"))
  }
}
