package com.nullnumber1.aifit.core.ui.label

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Run time and pace with unit words in the Russian locale (#66, Clarification 4). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class RunTimePartRuTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `under a minute reads in seconds`() = assertTime(45, "45 с")

  @Test fun `whole minutes drop the seconds`() = assertTime(2_700, "45 мин")

  @Test fun `last second before an hour stays in minutes`() = assertTime(3_599, "59 мин 59 с")

  @Test fun `one hour reads in hours`() = assertTime(3_600, "1 ч 00 мин")

  @Test fun `sixty two minutes read as one hour two minutes`() = assertTime(3_720, "1 ч 02 мин")

  @Test fun `hours minutes and seconds`() = assertTime(3_725, "1 ч 02 мин 05 с")

  @Test
  fun `pace reads minutes and seconds per kilometre`() {
    var spoken = ""
    compose.setContent { spoken = pacePart(328, "на км").spoken() }
    assertEquals("5 мин 28 с на км", spoken)
  }

  @Test
  fun `pace under a minute keeps the zero minutes`() {
    var spoken = ""
    compose.setContent { spoken = pacePart(45, "на км").spoken() }
    assertEquals("0 мин 45 с на км", spoken)
  }

  private fun assertTime(seconds: Int, expected: String) {
    var spoken = ""
    compose.setContent { spoken = runTimePart(seconds).spoken() }
    assertEquals(expected, spoken)
  }
}
