package com.nullnumber1.aifit.core.ui.label

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class DosePartsTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `empty dose has no parts`() = assertDose(item(), emptyList())

  @Test
  fun `dose summary uses the same parts as the chips`() {
    var text: String? = "unset"
    compose.setContent { text = doseText(item(sets = 4, reps = 6, calories = 12)) }
    assertEquals("4 sets, 6 reps, 12 cal", text)
  }

  @Test
  fun `dose summary is null without a dose`() {
    var text: String? = "unset"
    compose.setContent { text = doseText(item()) }
    assertEquals(null, text)
  }

  @Test
  fun `sets and reps are two parts with unit words`() =
    assertDose(item(sets = 3, reps = 8), listOf("3 sets", "8 reps"))

  @Test fun `singular units`() = assertDose(item(sets = 1, reps = 1), listOf("1 set", "1 rep"))

  @Test fun `whole minutes read as minutes`() = assertDose(item(timeSec = 600), listOf("10 min"))

  @Test
  fun `an hour or more reads in hours`() = assertDose(item(timeSec = 3_720), listOf("1 h 02 min"))

  @Test fun `short duration reads as seconds`() = assertDose(item(timeSec = 40), listOf("40 s"))

  @Test
  fun `partial minutes stay one part with one spoken phrase`() {
    var parts = emptyList<DosePart>()
    compose.setContent { parts = doseParts(item(timeSec = 90)) }
    assertEquals(1, parts.size)
    assertEquals("1 min 30 s", parts.single().spoken())
  }

  @Test
  fun `full dose in reading order`() =
    assertDose(
      item(sets = 5, reps = 5, load = Load(60.0, null, null), restSec = 90),
      listOf("5 sets", "5 reps", "60 kg", "1 min 30 s rest"),
    )

  @Test
  fun `rpe puts the unit first`() = assertDose(item(load = Load(null, 7.0, null)), listOf("RPE 7"))

  @Test
  fun `distance and calories`() =
    assertDose(item(distanceM = 400, calories = 15), listOf("400 m", "15 cal"))

  @Test fun `one calorie`() = assertDose(item(calories = 1), listOf("1 cal"))

  @Test
  fun `one logged set is two parts`() {
    var parts = emptyList<DosePart>()
    compose.setContent { parts = doseParts(62.5, 1) }
    assertEquals(listOf("62.5 kg", "1 rep"), parts.map { it.spoken() })
  }

  @Test
  fun `bodyweight-only logged set has reps only`() {
    var parts = emptyList<DosePart>()
    compose.setContent { parts = doseParts(null, 12) }
    assertEquals(listOf("12 reps"), parts.map { it.spoken() })
  }

  @Test
  fun `set fact reads weight then reps then time`() =
    assertSetFact(
      kg = 62.5,
      reps = 5,
      timeSec = 240,
      expected = listOf("62.5 kg", "5 reps", "4 min"),
    )

  @Test
  fun `partial minute of a set fact stays in seconds without a clock`() =
    assertSetFact(timeSec = 255, expected = listOf("255 s"))

  @Test
  fun `exact minutes of a set fact read as minutes`() =
    assertSetFact(timeSec = 240, expected = listOf("4 min"))

  @Test
  fun `fractional weight keeps its decimal`() =
    assertSetFact(kg = 62.5, expected = listOf("62.5 kg"))

  @Test
  fun `whole weight drops trailing zero`() = assertSetFact(kg = 60.0, expected = listOf("60 kg"))

  @Test fun `single rep is singular`() = assertSetFact(reps = 1, expected = listOf("1 rep"))

  @Test fun `empty set fact has no parts`() = assertSetFact(expected = emptyList())

  @Test
  fun `sets format has no timer parts`() =
    assertTimer(BlockFormat.Sets, TimerSpec(600, null, null, null, null, null), emptyList())

  @Test
  fun `flow format has no timer parts`() =
    assertTimer(BlockFormat.Flow, TimerSpec(600, null, null, null, null, null), emptyList())

  @Test
  fun `emom timer`() =
    assertTimer(
      BlockFormat.Emom,
      TimerSpec(null, null, intervalSec = 60, null, null, rounds = 10),
      listOf("10 rounds", "1 min each"),
    )

  @Test
  fun `emom timer singular round and partial interval`() =
    assertTimer(
      BlockFormat.Emom,
      TimerSpec(null, null, intervalSec = 90, null, null, rounds = 1),
      listOf("1 round", "1 min 30 s each"),
    )

  @Test
  fun `emom timer with an interval in seconds`() =
    assertTimer(
      BlockFormat.Emom,
      TimerSpec(null, null, intervalSec = 40, null, null, rounds = 10),
      listOf("10 rounds", "40 s each"),
    )

  @Test
  fun `amrap timer`() =
    assertTimer(BlockFormat.Amrap, TimerSpec(720, null, null, null, null, null), listOf("12 min"))

  @Test
  fun `amrap timer with partial minutes`() =
    assertTimer(
      BlockFormat.Amrap,
      TimerSpec(90, null, null, null, null, null),
      listOf("1 min 30 s"),
    )

  @Test
  fun `for time cap`() =
    assertTimer(
      BlockFormat.ForTime,
      TimerSpec(null, 1200, null, null, null, null),
      listOf("20 min cap"),
    )

  @Test
  fun `for time cap with seconds`() =
    assertTimer(
      BlockFormat.ForTime,
      TimerSpec(null, 40, null, null, null, null),
      listOf("40 s cap"),
    )

  @Test
  fun `intervals timer`() =
    assertTimer(
      BlockFormat.Intervals,
      TimerSpec(null, null, null, workSec = 40, restSec = 20, rounds = 8),
      listOf("8 rounds", "40 s work", "20 s rest"),
    )

  @Test
  fun `tabata timer with singular round`() =
    assertTimer(
      BlockFormat.Tabata,
      TimerSpec(null, null, null, workSec = 20, restSec = 10, rounds = 1),
      listOf("1 round", "20 s work", "10 s rest"),
    )

  @Test
  fun `intervals timer with partial minutes`() =
    assertTimer(
      BlockFormat.Intervals,
      TimerSpec(null, null, null, workSec = 90, restSec = 75, rounds = 2),
      listOf("2 rounds", "1 min 30 s work", "1 min 15 s rest"),
    )

  @Test
  fun `incomplete timers show only the fields that are present`() {
    val results = mutableMapOf<BlockFormat, List<String>>()
    compose.setContent {
      results[BlockFormat.Amrap] =
        timerParts(BlockFormat.Amrap, TimerSpec(null, null, null, null, null, null)).spoken()
      results[BlockFormat.Emom] =
        timerParts(BlockFormat.Emom, TimerSpec(null, null, null, null, null, rounds = 10)).spoken()
      results[BlockFormat.ForTime] =
        timerParts(BlockFormat.ForTime, TimerSpec(null, null, null, null, null, null)).spoken()
      results[BlockFormat.Intervals] =
        timerParts(
            BlockFormat.Intervals,
            TimerSpec(null, null, null, workSec = 40, restSec = null, rounds = 8),
          )
          .spoken()
      results[BlockFormat.Tabata] =
        timerParts(
            BlockFormat.Tabata,
            TimerSpec(null, null, null, workSec = null, restSec = 10, rounds = 8),
          )
          .spoken()
    }
    assertEquals(emptyList<String>(), results[BlockFormat.Amrap])
    assertEquals(listOf("10 rounds"), results[BlockFormat.Emom])
    assertEquals(emptyList<String>(), results[BlockFormat.ForTime])
    assertEquals(listOf("8 rounds", "40 s work"), results[BlockFormat.Intervals])
    assertEquals(listOf("8 rounds", "10 s rest"), results[BlockFormat.Tabata])
  }

  @Test
  fun `set dose keeps kg and reps as separate unit parts`() {
    var parts = emptyList<DosePart>()
    compose.setContent { parts = doseParts(62.5, 5) }
    assertEquals(listOf("62.5 kg", "5 reps"), parts.map { it.spoken() })
  }

  @Test
  fun `bodyweight set has only the reps part`() {
    var parts = emptyList<DosePart>()
    compose.setContent { parts = doseParts(null, 12) }
    assertEquals(listOf("12 reps"), parts.map { it.spoken() })
  }

  @Test
  fun `no part contains a multiplication sign slash or colon`() {
    var parts = emptyList<DosePart>()
    compose.setContent {
      parts =
        doseParts(
          item(sets = 5, reps = 5, timeSec = 95, load = Load(62.5, null, null), restSec = 75),
        )
    }
    parts.forEach { part -> listOf("×", "/", ":").forEach { assert(it !in part.spoken()) } }
  }

  @Test
  fun `elapsed parts drop a fraction of a second`() {
    var parts = emptyList<DosePart>()
    compose.setContent { parts = elapsedParts(400.milliseconds) }
    assertEquals(listOf("0 sec"), parts.map { it.spoken() })
  }

  @Test
  fun `elapsed spoken drops a fraction of a second`() {
    var spoken = ""
    compose.setContent { spoken = elapsedSpoken(400.milliseconds) }
    assertEquals("0 seconds elapsed", spoken)
  }

  private fun List<DosePart>.spoken() = map { it.spoken() }

  private fun assertSetFact(
    kg: Double? = null,
    reps: Int? = null,
    timeSec: Int? = null,
    expected: List<String>,
  ) {
    var parts = emptyList<DosePart>()
    compose.setContent { parts = setFactParts(kg, reps, timeSec) }
    assertEquals(expected, parts.map { it.spoken() })
  }

  private fun assertDose(item: Item, expected: List<String>) {
    var result = emptyList<DosePart>()
    compose.setContent { result = doseParts(item) }
    assertEquals(expected, result.map { it.spoken() })
  }

  private fun assertTimer(format: BlockFormat, timer: TimerSpec, expected: List<String>) {
    var result = emptyList<DosePart>()
    compose.setContent { result = timerParts(format, timer) }
    assertEquals(expected, result.map { it.spoken() })
  }

  private fun item(
    sets: Int? = null,
    reps: Int? = null,
    timeSec: Int? = null,
    distanceM: Int? = null,
    calories: Int? = null,
    load: Load? = null,
    restSec: Int? = null,
  ) =
    Item(
      exerciseId = null,
      newExercise = null,
      sets = sets,
      reps = reps,
      timeSec = timeSec,
      distanceM = distanceM,
      calories = calories,
      load = load,
      restSec = restSec,
      note = null,
    )
}
