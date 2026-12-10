package com.nullnumber1.aifit.core.ui.label

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ClockPartsTest {

  @Test fun `zero elapsed reads zero`() = assertElapsed(Duration.ZERO, 0, 0)

  @Test fun `four hundred milliseconds read zero`() = assertElapsed(400.milliseconds, 0, 0)

  @Test
  fun `nine hundred ninety nine milliseconds read zero`() = assertElapsed(999.milliseconds, 0, 0)

  @Test fun `one second reads one second`() = assertElapsed(1.seconds, 0, 1)

  @Test
  fun `fifty nine point nine seconds read fifty nine seconds`() =
    assertElapsed(59.seconds + 900.milliseconds, 0, 59)

  @Test fun `ten minutes read ten whole minutes`() = assertElapsed(10.minutes, 10, 0)

  @Test fun `negative elapsed reads zero`() = assertElapsed(-1.seconds, 0, 0)

  @Test fun `long elapsed stops at fifty nine fifty nine`() = assertElapsed(1.hours, 59, 59)

  private fun assertElapsed(elapsed: Duration, minutes: Int, seconds: Int) =
    assertEquals(ClockParts(minutes, seconds), elapsedClockParts(elapsed))
}
