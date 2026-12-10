package com.nullnumber1.aifit.features.checkin.today

import kotlin.test.Test
import kotlin.test.assertEquals

class DayPartTest {

  @Test
  fun `hours map to greetings`() {
    assertEquals(DayPart.Evening, DayPart.at(2))
    assertEquals(DayPart.Morning, DayPart.at(5))
    assertEquals(DayPart.Morning, DayPart.at(11))
    assertEquals(DayPart.Afternoon, DayPart.at(12))
    assertEquals(DayPart.Afternoon, DayPart.at(17))
    assertEquals(DayPart.Evening, DayPart.at(18))
    assertEquals(DayPart.Evening, DayPart.at(23))
  }
}
