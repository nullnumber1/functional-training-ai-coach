package com.nullnumber1.aifit.core.data.settings

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AiBaseUrlTest {
  @Test
  fun `validation is case insensitive and normalization changes only the scheme`() {
    assertEquals(AiBaseUrlError.NotHttps, validateAiBaseUrl("HTTP://api.example.com"))
    assertNull(validateAiBaseUrl("HtTpS://api.example.com/v1?Key=Value"))

    assertEquals(
      "https://api.example.com/v1?Key=Value",
      normalizeAiBaseUrl(" HtTpS://api.example.com/v1?Key=Value "),
    )
    assertEquals("https://localhost:8443/v1", normalizeAiBaseUrl("https://localhost:8443/v1"))
  }
}
