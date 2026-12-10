package com.nullnumber1.aifit.core.ui.label

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.MetconResult
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class MetconResultPartsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `rounds and extra reps are separate parts with the cap as a flag`() =
    assertParts(
      result(rounds = 5, extraReps = 12, cappedOut = true),
      listOf("5 rounds", "12 reps"),
      capped = true,
    )

  @Test
  fun `singular rounds and reps keep their unit words`() =
    assertParts(result(rounds = 1, extraReps = 1), listOf("1 round", "1 rep"))

  @Test
  fun `rounds without extra reps make one part`() =
    assertParts(result(rounds = 3), listOf("3 rounds"))

  @Test
  fun `zero extra reps are omitted`() =
    assertParts(result(rounds = 3, extraReps = 0), listOf("3 rounds"))

  @Test
  fun `partial minute splits into minute and second parts`() =
    assertParts(result(timeSec = 754), listOf("12 min", "34 s"))

  @Test fun `short time uses seconds`() = assertParts(result(timeSec = 40), listOf("40 s"))

  @Test fun `whole minutes use minutes`() = assertParts(result(timeSec = 600), listOf("10 min"))

  @Test
  fun `capped result without a dose has no parts`() =
    assertParts(result(cappedOut = true), emptyList(), capped = true)

  @Test fun `empty result`() = assertParts(result(), emptyList())

  private fun assertParts(result: MetconResult, expected: List<String>, capped: Boolean = false) {
    var actual = MetconResultParts(listOf(DosePart("sentinel", "")), true)
    compose.setContent { actual = metconResultParts(result) }
    assertEquals(expected, actual.parts.map { it.spoken() })
    assertEquals(capped, actual.capped)
  }

  private fun result(
    rounds: Int? = null,
    extraReps: Int? = null,
    timeSec: Int? = null,
    cappedOut: Boolean = false,
  ) =
    MetconResult(
      blockIndex = 0,
      rounds = rounds,
      extraReps = extraReps,
      timeSec = timeSec,
      cappedOut = cappedOut,
    )
}
