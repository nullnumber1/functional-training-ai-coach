package com.nullnumber1.aifit.core.ui

import com.nullnumber1.aifit.core.ui.component.formatClock
import com.nullnumber1.aifit.core.ui.label.ClockParts
import com.nullnumber1.aifit.core.ui.label.clockParts
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class ClockFormatTest {

  @Test fun `zero duration`() = assertEquals("00:00", formatClock(Duration.ZERO))

  @Test fun `seconds under a minute`() = assertEquals("00:09", formatClock(9.seconds))

  @Test
  fun `minutes and seconds are padded`() = assertEquals("05:09", formatClock(5.minutes + 9.seconds))

  @Test
  fun `fractional seconds round up`() =
    assertEquals("00:10", formatClock(9.seconds + 900.milliseconds))

  @Test
  fun `a fraction of a second still counts`() = assertEquals("00:01", formatClock(400.milliseconds))

  @Test fun `negative duration is shown as zero`() = assertEquals("00:00", formatClock(-3.seconds))

  @Test
  fun `minutes stop at fifty nine fifty nine`() =
    assertEquals("59:59", formatClock(2.hours + 5.minutes + 30.seconds))

  @Test
  fun `clock parts split minutes and seconds`() =
    assertEquals(ClockParts(1, 15), clockParts(75.seconds))

  @Test
  fun `clock parts round a fraction up`() =
    assertEquals(ClockParts(0, 10), clockParts(9.seconds + 900.milliseconds))
}
