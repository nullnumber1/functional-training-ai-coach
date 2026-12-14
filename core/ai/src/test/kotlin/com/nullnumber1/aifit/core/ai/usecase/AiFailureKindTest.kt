package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.structured.StructuredFailureReason
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

private val errorCases =
  listOf(
    AiError.Network("connection lost") to AiFailureKind.Offline,
    AiError.Timeout to AiFailureKind.Timeout,
    AiError.Http(401, "unauthorized") to AiFailureKind.Unauthorized,
    AiError.Http(403, "forbidden") to AiFailureKind.Unauthorized,
    AiError.Http(500, "boom") to AiFailureKind.Server,
    AiError.Http(503, "unavailable") to AiFailureKind.Server,
    AiError.Http(400, "bad request") to AiFailureKind.Rejected,
    AiError.Http(404, "not found") to AiFailureKind.Rejected,
    AiError.Http(429, "too many") to AiFailureKind.Rejected,
    AiError.RateLimited(30) to AiFailureKind.RateLimited,
    AiError.RateLimited(null) to AiFailureKind.RateLimited,
    AiError.InvalidResponse("bad json") to AiFailureKind.InvalidAnswer,
    AiError.Refused to AiFailureKind.InvalidAnswer,
    AiError.Truncated to AiFailureKind.InvalidAnswer,
  )

class AiFailureKindTest {
  @Test
  fun `client errors map to failure kinds`() {
    errorCases.forEach { (error, expected) ->
      assertEquals(expected, error.failureKind(), "$error")
    }
  }

  @Test
  fun `timeout is never reported as a network failure`() {
    assertEquals(AiFailureKind.Timeout, AiError.Timeout.failureKind())
    assertEquals(AiFailureKind.Offline, AiError.Network("synthetic").failureKind())
    assertNotEquals(AiFailureKind.Offline, AiError.Timeout.failureKind())
  }

  @Test
  fun `a timeout without a validated connection is reported as offline`() {
    assertEquals(AiFailureKind.Offline, AiFailureKind.Timeout.withConnectivity(false))
    assertEquals(AiFailureKind.Timeout, AiFailureKind.Timeout.withConnectivity(true))
    assertEquals(AiFailureKind.Offline, AiError.Timeout.failureKind().withConnectivity(false))
    assertEquals(AiFailureKind.Server, AiFailureKind.Server.withConnectivity(false))
  }

  @Test
  fun `a structured client error keeps the kind of its client error`() {
    errorCases.forEach { (error, expected) ->
      assertEquals(expected, StructuredFailureReason.ClientError(error).failureKind(), "$error")
    }
  }

  @Test
  fun `exhausted repairs are an invalid answer`() {
    assertEquals(
      AiFailureKind.InvalidAnswer,
      StructuredFailureReason.RetriesExhausted.failureKind(),
    )
  }
}
