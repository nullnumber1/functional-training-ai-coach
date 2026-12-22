package com.nullnumber1.aifit

import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

class WidgetMidnightRefreshTest {
  @Test
  fun `the next midnight is the start of the next local day`() {
    val moscow = ZoneId.of("Europe/Moscow")

    assertNext("2026-12-06T20:59:59Z", moscow, "2026-12-06T21:00:00Z")
    assertNext("2026-12-06T12:00:00Z", ZoneId.of("UTC"), "2026-12-07T00:00:00Z")
  }

  @Test
  fun `a refresh at midnight moves to the following night`() {
    val moscow = ZoneId.of("Europe/Moscow")

    assertNext("2026-12-06T21:00:00Z", moscow, "2026-12-07T21:00:00Z")
    assertNext("2026-12-06T21:00:01Z", moscow, "2026-12-07T21:00:00Z")
  }

  @Test
  fun `a day that starts at one in the morning is still found`() {
    // Santiago skips from 00:00 to 01:00 on 8 September 2024.
    val santiago = ZoneId.of("America/Santiago")

    assertNext("2024-09-07T16:00:00Z", santiago, "2024-09-08T04:00:00Z")
    assertNext("2024-09-08T04:00:00Z", santiago, "2024-09-09T03:00:00Z")
  }

  private fun assertNext(now: String, zone: ZoneId, expected: String) {
    assertEquals(Instant.parse(expected), nextMidnight(Instant.parse(now), zone))
  }
}
