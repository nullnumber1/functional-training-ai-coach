package com.nullnumber1.aifit.core.ai.context

import kotlin.test.Test
import kotlin.test.assertEquals

class TokenEstimatorTest {
  @Test
  fun `estimate rounds up to three characters per token`() {
    assertEquals(0, TokenEstimator.estimate(""))
    assertEquals(1, TokenEstimator.estimate("a"))
    assertEquals(1, TokenEstimator.estimate("abc"))
    assertEquals(2, TokenEstimator.estimate("abcd"))
    assertEquals(2, TokenEstimator.estimate("abcdef"))
    assertEquals(3, TokenEstimator.estimate("abcdefg"))
    assertEquals(2, TokenEstimator.estimateLength(4))
  }
}
