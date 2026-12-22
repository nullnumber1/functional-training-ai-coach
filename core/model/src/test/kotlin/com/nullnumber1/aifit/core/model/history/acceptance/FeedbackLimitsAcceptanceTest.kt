package com.nullnumber1.aifit.core.model.history.acceptance

import com.nullnumber1.aifit.core.model.history.Feedback
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

/** Acceptance limits of the [Feedback] input contract (#618): effort is 1..10 inclusive. */
class FeedbackLimitsAcceptanceTest {

  @Test
  fun `effort at the lower limit is accepted`() {
    assertEquals(1, Feedback(1, null, emptyMap()).effort)
  }

  @Test
  fun `effort at the upper limit is accepted`() {
    assertEquals(10, Feedback(10, null, emptyMap()).effort)
  }

  @Test
  fun `effort one below the lower limit is rejected`() {
    val failure = assertFailsWith<IllegalArgumentException> { Feedback(0, null, emptyMap()) }

    assertTrue("effort" in failure.message.orEmpty(), failure.message)
  }

  @Test
  fun `effort one above the upper limit is rejected`() {
    val failure = assertFailsWith<IllegalArgumentException> { Feedback(11, null, emptyMap()) }

    assertTrue("effort" in failure.message.orEmpty(), failure.message)
  }
}
