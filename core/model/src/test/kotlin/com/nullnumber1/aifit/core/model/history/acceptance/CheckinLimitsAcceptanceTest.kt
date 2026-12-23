package com.nullnumber1.aifit.core.model.history.acceptance

import com.nullnumber1.aifit.core.model.history.Checkin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/** Acceptance limits of the [Checkin] input contract (#618): energy is 1..5 inclusive. */
class CheckinLimitsAcceptanceTest {

  @Test
  fun `energy at the lower limit is accepted`() {
    assertEquals(1, Checkin(40, 1, emptyList(), null).energy)
  }

  @Test
  fun `energy at the upper limit is accepted`() {
    assertEquals(5, Checkin(60, 5, emptyList(), null).energy)
  }

  @Test
  fun `energy one below the lower limit is rejected`() {
    val failure = assertFailsWith<IllegalArgumentException> { Checkin(40, 0, emptyList(), null) }

    assertTrue("energy" in failure.message.orEmpty(), failure.message)
  }

  @Test
  fun `energy one above the upper limit is rejected`() {
    val failure = assertFailsWith<IllegalArgumentException> { Checkin(40, 6, emptyList(), null) }

    assertTrue("energy" in failure.message.orEmpty(), failure.message)
  }

  @Test
  fun `a partner check-in keeps the flag through a serialization round trip`() {
    val checkin = Checkin(60, 3, emptyList(), null, withPartner = true)

    val decoded = Json.decodeFromString<Checkin>(Json.encodeToString(checkin))

    assertTrue(checkin.withPartner)
    assertTrue(decoded.withPartner)
    assertEquals(checkin, decoded)
  }
}
