package com.nullnumber1.aifit.core.ui.testing

import org.junit.Assert.assertEquals
import org.junit.Test

class LayoutMatrixTest {
  @Test
  fun `the matrix covers every font scale, locale and width`() {
    val cases = LayoutMatrix.cases()
    assertEquals(30, cases.size)
    assertEquals(1.0f, cases.first()[0])
    assertEquals("en", cases.first()[1])
    assertEquals(320, cases.first()[2])
    assertEquals(2.0f, cases.last()[0])
    assertEquals("en-XA", cases.last()[1])
    assertEquals(412, cases.last()[2])
  }
}
