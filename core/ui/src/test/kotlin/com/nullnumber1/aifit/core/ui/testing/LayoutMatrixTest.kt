package com.nullnumber1.aifit.core.ui.testing

import kotlin.test.assertFailsWith
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LayoutMatrixTest {
  @Test
  fun `the full matrix covers every font scale, locale and width`() =
    withMode(LayoutMatrix.FULL_MODE) {
      val cases = LayoutMatrix.cases()
      assertEquals(30, cases.size)
      assertEquals(1.0f, cases.first()[0])
      assertEquals("en", cases.first()[1])
      assertEquals(320, cases.first()[2])
      assertEquals(2.0f, cases.last()[0])
      assertEquals("en-XA", cases.last()[1])
      assertEquals(412, cases.last()[2])
    }

  @Test
  fun `the fast matrix has exactly the narrow and large text points`() =
    withMode(LayoutMatrix.FAST_MODE) {
      assertEquals(FAST_CASES, LayoutMatrix.cases().map { it.toList() })
    }

  @Test
  fun `an unset property selects the fast matrix`() =
    withMode(null) {
      assertEquals(FAST_CASES, LayoutMatrix.cases().map { it.toList() })
    }

  @Test
  fun `every fast point is part of the full matrix`() {
    val full = withMode(LayoutMatrix.FULL_MODE) { LayoutMatrix.cases().map { it.toList() } }
    val fast = withMode(LayoutMatrix.FAST_MODE) { LayoutMatrix.cases().map { it.toList() } }
    assertTrue(fast.all { it in full })
  }

  @Test
  fun `an unknown mode is rejected with the allowed values`() =
    withMode("unknown") {
      val error = assertFailsWith<IllegalArgumentException> { LayoutMatrix.cases() }
      val message = requireNotNull(error.message)
      assertTrue(message.contains(LayoutMatrix.FAST_MODE))
      assertTrue(message.contains(LayoutMatrix.FULL_MODE))
    }

  private fun <T> withMode(mode: String?, block: () -> T): T {
    val previous = System.getProperty(LayoutMatrix.MATRIX_PROPERTY)
    return try {
      if (mode == null) System.clearProperty(LayoutMatrix.MATRIX_PROPERTY)
      else System.setProperty(LayoutMatrix.MATRIX_PROPERTY, mode)
      block()
    } finally {
      if (previous == null) System.clearProperty(LayoutMatrix.MATRIX_PROPERTY)
      else System.setProperty(LayoutMatrix.MATRIX_PROPERTY, previous)
    }
  }

  companion object {
    private val FAST_CASES = listOf(listOf<Any>(2.0f, "ru", 320), listOf<Any>(1.0f, "en", 412))
  }
}
