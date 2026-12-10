package com.nullnumber1.aifit.features.checkin.generation

import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.vm.toGenerationErrorKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GenerationErrorKindTest {
  @Test
  fun `timeout failure kind maps to the timeout error`() {
    assertEquals(GenerationErrorKind.Timeout, AiFailureKind.Timeout.toGenerationErrorKind())
  }

  @Test
  fun `timeout message is its own resource and not the network message`() {
    assertEquals(R.string.today_error_timeout, GenerationErrorKind.Timeout.bodyRes())
    assertNotEquals(GenerationErrorKind.Offline.bodyRes(), GenerationErrorKind.Timeout.bodyRes())
  }

  @Test
  fun `catalog refusal maps to its own message and the settings action`() {
    assertEquals(
      GenerationErrorKind.CatalogUnavailable,
      AiFailureKind.CatalogUnavailable.toGenerationErrorKind(),
    )
    assertEquals(
      R.string.today_error_catalog_unavailable,
      GenerationErrorKind.CatalogUnavailable.bodyRes(),
    )
    assertNotEquals(
      GenerationErrorKind.InvalidAnswer.bodyRes(),
      GenerationErrorKind.CatalogUnavailable.bodyRes(),
    )
    assertTrue(GenerationErrorKind.CatalogUnavailable.needsSettings)
  }
}
