package com.nullnumber1.aifit.features.history.detail

import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Test

/** The rating pill yields when it splits a label or costs it an extra line. */
class HistoryBlockHeaderBadgePlacementTest {

  @Test
  fun `extra line without a word break moves the pill below`() {
    val trailing =
      HeaderProbe().apply {
        kindLines = 2
        formatLines = 1
      }
    val fullWidth =
      HeaderProbe().apply {
        kindLines = 1
        formatLines = 1
      }
    assertTrue(headerBadgeBelow(trailing, fullWidth))
  }

  @Test
  fun `matching line counts keep the pill trailing`() {
    val trailing =
      HeaderProbe().apply {
        kindLines = 1
        formatLines = 1
      }
    assertFalse(headerBadgeBelow(trailing, trailing))
  }

  @Test
  fun `a word break still moves the pill below`() {
    val trailing = HeaderProbe().apply { kindBreaksWord = true }
    assertTrue(headerBadgeBelow(trailing, HeaderProbe()))
  }
}
