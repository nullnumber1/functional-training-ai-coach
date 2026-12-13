package com.nullnumber1.aifit.core.ui.label

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.R
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Logged run facts as dose parts in English and Russian (#191). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunFactPartsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `whole kilometre with time reads distance time and pace`() =
    assertFact(1_000.0, 330, { wholeKmFact() })

  @Test
  fun `partial kilometre rounds the pace down to whole seconds`() =
    assertFact(400.0, 90, { partialKmFact() })

  @Test fun `distance without time has no pace`() = assertFact(1_500.0, null, { metresOnlyFact() })

  @Test fun `zero time has neither time nor pace`() = assertFact(1_000.0, 0, { kmOnlyFact() })

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `Russian whole kilometre with time reads distance time and pace`() =
    assertFact(1_000.0, 330, { wholeKmFact() })

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `Russian partial kilometre rounds the pace down to whole seconds`() =
    assertFact(400.0, 90, { partialKmFact() })

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `Russian distance without time has no pace`() =
    assertFact(1_500.0, null, { metresOnlyFact() })

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `Russian zero time has neither time nor pace`() = assertFact(1_000.0, 0, { kmOnlyFact() })

  private fun assertFact(
    distanceM: Double?,
    timeSec: Int?,
    expected: @Composable () -> List<DosePart>,
  ) {
    compose.setContent { assertEquals(expected(), runFactParts(distanceM, timeSec)) }
  }

  @Composable
  private fun wholeKmFact() =
    listOf(
      DosePart("1", stringResource(R.string.dose_unit_km)),
      timedPart("5", "30"),
      timedPart("5", "30", qualifier = stringResource(R.string.dose_unit_per_km)),
    )

  @Composable
  private fun partialKmFact() =
    listOf(
      DosePart("400", stringResource(R.string.dose_unit_meters)),
      timedPart("1", "30"),
      timedPart("3", "45", qualifier = stringResource(R.string.dose_unit_per_km)),
    )

  @Composable
  private fun metresOnlyFact() = listOf(DosePart("1500", stringResource(R.string.dose_unit_meters)))

  @Composable
  private fun kmOnlyFact() = listOf(DosePart("1", stringResource(R.string.dose_unit_km)))

  @Composable
  private fun timedPart(minutes: String, seconds: String, qualifier: String = "") =
    DosePart(
      minutes,
      stringResource(R.string.dose_unit_minutes),
      followers = listOf(DoseSegment(seconds, stringResource(R.string.dose_unit_seconds))),
      qualifier = qualifier,
    )
}
