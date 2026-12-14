package com.nullnumber1.aifit.features.workout.preview

import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.withConnectivity
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class ReworkErrorMappingTest {
  @Test
  fun `a timeout without a validated connection shows the no connection text`() {
    val outcome =
      ReworkOutcome.Failed(AiFailureKind.Timeout.withConnectivity(online = false), emptyList())
    val kind = outcome.toReworkError()

    assertEquals(ReworkErrorKind.Offline, kind)
    assertEquals(R.string.preview_error_offline, kind.bodyRes())
    assertNotEquals(R.string.preview_error_timeout, kind.bodyRes())
  }

  @Test
  fun `a timeout with a validated connection keeps the taking too long text`() {
    val outcome =
      ReworkOutcome.Failed(AiFailureKind.Timeout.withConnectivity(online = true), emptyList())
    val kind = outcome.toReworkError()

    assertEquals(ReworkErrorKind.Timeout, kind)
    assertEquals(R.string.preview_error_timeout, kind.bodyRes())
  }
}
