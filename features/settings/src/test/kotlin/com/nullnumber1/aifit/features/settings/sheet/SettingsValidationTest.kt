package com.nullnumber1.aifit.features.settings.sheet

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsValidationTest {

  @Test
  fun `base url errors are classified before saving`() {
    assertEquals(BaseUrlError.Empty, validateBaseUrl(""))
    assertEquals(BaseUrlError.Empty, validateBaseUrl("   "))
    assertNull(validateBaseUrl("https://api.example.com"))
    assertNull(validateBaseUrl(" HTTPS://api.example.com/v1 "))
    assertNull(validateBaseUrl("https://localhost:8443/v1"))
    assertEquals(BaseUrlError.NotHttps, validateBaseUrl("http://api.example.com"))
    assertEquals(BaseUrlError.NotHttps, validateBaseUrl("ftp://api.example.com"))
    assertEquals(BaseUrlError.Malformed, validateBaseUrl("api.example.com"))
    assertEquals(BaseUrlError.Malformed, validateBaseUrl("https://"))
    assertEquals(BaseUrlError.Malformed, validateBaseUrl("https://api example.com"))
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
