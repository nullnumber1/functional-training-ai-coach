package com.nullnumber1.aifit.core.ui.label

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RemainingPartsTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `seconds under a minute are one part`() = assertRemaining(45.seconds, "45 sec")

  @Test fun `partial minutes read as two parts`() = assertRemaining(135.seconds, "2 min", "15 sec")

  @Test fun `whole minutes drop the seconds`() = assertRemaining(180.seconds, "3 min")

  @Test fun `zero reads as zero seconds`() = assertRemaining(Duration.ZERO, "0 sec")

  private fun assertRemaining(remaining: Duration, vararg expected: String) {
    var parts = emptyList<DosePart>()
    compose.setContent { parts = remainingParts(remaining) }
    assertEquals(expected.toList(), parts.map { it.spoken() })
  }
}
