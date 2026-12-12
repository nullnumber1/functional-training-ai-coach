package com.nullnumber1.aifit.core.ui.label

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Run time and pace with unit words in the English locale (#66, Clarification 4). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunTimePartEnTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `under a minute reads in seconds`() = assertTime(45, "45 s")

  @Test fun `whole minutes drop the seconds`() = assertTime(2_700, "45 min")

  @Test fun `last second before an hour stays in minutes`() = assertTime(3_599, "59 min 59 s")

  @Test fun `one hour reads in hours`() = assertTime(3_600, "1 h 00 min")

  @Test fun `sixty two minutes read as one hour two minutes`() = assertTime(3_720, "1 h 02 min")

  @Test fun `hours minutes and seconds`() = assertTime(3_725, "1 h 02 min 05 s")

  @Test
  fun `plain chart labels use the same words as the time parts`() {
    compose.setContent {
      assertEquals("45 s", runTimeLabel(45, "h", "min", "s"))
      assertEquals("27 min 40 s", runTimeLabel(1_660, "h", "min", "s"))
      assertEquals("1 h 02 min 05 s", runTimeLabel(3_725, "h", "min", "s"))
    }
  }

  @Test
  fun `pace reads minutes and seconds per kilometre`() {
    var spoken = ""
    compose.setContent { spoken = pacePart(328, "per km").spoken() }
    assertEquals("5 min 28 s per km", spoken)
  }

  @Test
  fun `pace under a minute keeps the zero minutes`() {
    var spoken = ""
    compose.setContent { spoken = pacePart(45, "per km").spoken() }
    assertEquals("0 min 45 s per km", spoken)
  }

  private fun assertTime(seconds: Int, expected: String) {
    var spoken = ""
    compose.setContent { spoken = runTimePart(seconds).spoken() }
    assertEquals(expected, spoken)
  }
}
