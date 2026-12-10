package com.nullnumber1.aifit.features.settings.sheet

import com.nullnumber1.aifit.core.data.settings.AiBaseUrlError
import com.nullnumber1.aifit.core.data.settings.validateAiBaseUrl
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsValidationTest {

  @Test
  fun `base url errors are classified before saving`() {
    assertEquals(AiBaseUrlError.Empty, validateAiBaseUrl(""))
    assertEquals(AiBaseUrlError.Empty, validateAiBaseUrl("   "))
    assertNull(validateAiBaseUrl("https://api.example.com"))
    assertNull(validateAiBaseUrl(" HTTPS://api.example.com/v1 "))
    assertNull(validateAiBaseUrl("https://localhost:8443/v1"))
    assertEquals(AiBaseUrlError.NotHttps, validateAiBaseUrl("http://api.example.com"))
    assertEquals(AiBaseUrlError.NotHttps, validateAiBaseUrl("ftp://api.example.com"))
    assertEquals(AiBaseUrlError.Malformed, validateAiBaseUrl("api.example.com"))
    assertEquals(AiBaseUrlError.Malformed, validateAiBaseUrl("https://"))
    assertEquals(AiBaseUrlError.Malformed, validateAiBaseUrl("https://api example.com"))
  }

  @Test
  fun `token budget moves by thousands and clamps`() {
    assertEquals(17_000, stepBudget(16_000, 1))
    assertEquals(15_000, stepBudget(16_000, -1))
    assertEquals(MIN_TOKEN_BUDGET, stepBudget(MIN_TOKEN_BUDGET, -1))
    assertEquals(MIN_TOKEN_BUDGET + TOKEN_BUDGET_STEP, stepBudget(MIN_TOKEN_BUDGET, 1))
    assertEquals(MAX_TOKEN_BUDGET, stepBudget(MAX_TOKEN_BUDGET, 1))
    assertEquals(MAX_TOKEN_BUDGET - TOKEN_BUDGET_STEP, stepBudget(MAX_TOKEN_BUDGET, -1))
    assertEquals(MAX_TOKEN_BUDGET, stepBudget(Int.MAX_VALUE, 1))
    assertEquals(MIN_TOKEN_BUDGET, stepBudget(Int.MIN_VALUE, -1))
    assertEquals(16_000, stepBudget(16_000, 0))
  }
}
