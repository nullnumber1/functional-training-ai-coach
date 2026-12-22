package com.nullnumber1.aifit.core.ui.label

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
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
    assertParts(result(timeSec = 754), listOf("12 min", "34 s"), BlockFormat.ForTime)

  @Test
  fun `short time uses seconds`() =
    assertParts(result(timeSec = 40), listOf("40 s"), BlockFormat.ForTime)

  @Test
  fun `whole minutes use minutes`() =
    assertParts(result(timeSec = 600), listOf("10 min"), BlockFormat.ForTime)

  @Test
  fun `capped result without a dose has no parts`() =
    assertParts(result(cappedOut = true), emptyList(), capped = true)

  @Test fun `empty result`() = assertParts(result(), emptyList())

  @Test
  fun `a finished for time block shows its time and not zero rounds`() =
    assertParts(result(rounds = 0, timeSec = 14), listOf("14 s"), BlockFormat.ForTime)

  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  @Test
  fun `a finished for time block shows its time in russian`() =
    assertParts(result(rounds = 0, timeSec = 14), listOf("14 с"), BlockFormat.ForTime)

  @Test
  fun `a finished for time block with counted rounds shows only the time`() =
    assertParts(result(rounds = 3, timeSec = 754), listOf("12 min", "34 s"), BlockFormat.ForTime)

  @Test
  fun `a capped for time block with zero rounds has no parts`() =
    assertParts(
      result(rounds = 0, timeSec = 600, cappedOut = true),
      emptyList(),
      BlockFormat.ForTime,
      capped = true,
    )

  @Test
  fun `a capped for time block with rounds shows the rounds and the cap`() =
    assertParts(
      result(rounds = 4, timeSec = 300, cappedOut = true),
      listOf("4 rounds"),
      BlockFormat.ForTime,
      capped = true,
    )

  @Test
  fun `a for time block without a time shows its rounds and extra reps`() =
    assertParts(
      result(rounds = 2, extraReps = 5),
      listOf("2 rounds", "5 reps"),
      BlockFormat.ForTime,
    )

  @Test
  fun `a for time block with extra reps and no rounds shows the extra reps`() =
    assertParts(result(extraReps = 5), listOf("5 reps"), BlockFormat.ForTime)

  @Test
  fun `a for time block without any value has no parts`() =
    assertParts(result(rounds = 0), emptyList(), BlockFormat.ForTime)

  @Test
  fun `an amrap keeps zero rounds as a real result`() =
    assertParts(result(rounds = 0, timeSec = 300), listOf("0 rounds"), BlockFormat.Amrap)

  @Test
  fun `an amrap shows rounds and extra reps instead of the time`() =
    assertParts(
      result(rounds = 5, extraReps = 3, timeSec = 300),
      listOf("5 rounds", "3 reps"),
      BlockFormat.Amrap,
    )

  private fun assertParts(
    result: MetconResult,
    expected: List<String>,
    format: BlockFormat = BlockFormat.Amrap,
    capped: Boolean = false,
  ) {
    var actual = MetconResultParts(listOf(DosePart("sentinel", "")), true)
    compose.setContent { actual = metconResultParts(result, format) }
    assertEquals(expected, actual.parts.map { it.spoken() })
    assertEquals(capped, actual.capped)
    assertEquals(expected.isNotEmpty() || capped, hasMetconResultScore(result, format))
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
