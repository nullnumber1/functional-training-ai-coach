package com.nullnumber1.aifit.features.workout.log

import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pace arithmetic and the draft of the manual run entry sheet (F18). */
class RunLogReducerTest {

  @Test
  fun `pace is whole seconds per kilometre truncated from the measurement`() {
    assertEquals(328L, RunPace.secondsPerKm(2_100.0, 690))
    assertEquals(200L, RunPace.secondsPerKm(400.0, 80))
    assertEquals(300L, RunPace.secondsPerKm(1_000.0, 300))
  }

  @Test
  fun `pace is absent without a positive distance and time`() {
    assertNull(RunPace.secondsPerKm(0.0, 690))
    assertNull(RunPace.secondsPerKm(-100.0, 690))
    assertNull(RunPace.secondsPerKm(2_100.0, 0))
    assertNull(RunPace.secondsPerKm(2_100.0, -5))
  }

  @Test
  fun `prefill of a planned hour reads in hours`() {
    val row =
      SetRowUi(0, 0, "Outdoor run", null, null, null, null, false, true, plannedTimeSec = 3_600)

    assertEquals("1:00:00", RunLogState.from(row, Locale.ENGLISH).timeInput)
    assertEquals(3_600, RunLogState.from(row, Locale.ENGLISH).timeSec)
  }

  @Test
  fun `prefill of a sixty two minute plan is one hour two minutes`() {
    val row =
      SetRowUi(0, 0, "Outdoor run", null, null, null, null, false, true, plannedTimeSec = 3_720)

    assertEquals("1:02:00", RunLogState.from(row, Locale.ENGLISH).timeInput)
    assertEquals(3_720, RunLogState.from(row, Locale.ENGLISH).timeSec)
  }

  @Test
  fun `prefill under an hour keeps minutes and seconds`() {
    val row =
      SetRowUi(0, 0, "Outdoor run", null, null, null, null, false, true, plannedTimeSec = 2_730)

    assertEquals("45:30", RunLogState.from(row, Locale.ENGLISH).timeInput)
  }

  @Test
  fun `time input accepts minutes and seconds and hours minutes and seconds`() {
    fun parsed(text: String) = RunLogState(0, 0, 0, timeInput = text).timeSec

    assertEquals(2_730, parsed("45:30"))
    assertEquals(3_720, parsed("1:02:00"))
    assertEquals(3_725, parsed("1:02:05"))
    assertNull(parsed("1:62:00"))
    assertNull(parsed("1:02:60"))
    assertNull(parsed("1:2:3:4"))
    assertNull(parsed("abc"))
    assertNull(parsed(""))
  }

  @Test
  fun `distance input reads kilometres and metres with either decimal separator`() {
    val km = RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "2.1", "11:30")
    assertEquals(2_100.0, km.distanceM)

    val comma =
      RunLogReducer.reduce(km, RunLogEvent.DistanceChanged("2,5"))
        .copy(unit = RunDistanceUnit.Kilometers)
    assertEquals(2_500.0, comma.distanceM)

    val metres = km.copy(unit = RunDistanceUnit.Meters, distanceInput = "400")
    assertEquals(400.0, metres.distanceM)
  }

  @Test
  fun `planned distance with two fraction digits round-trips through the draft and the saved fact`() {
    val row =
      SetRowUi(
        0,
        0,
        "Outdoor run",
        null,
        null,
        null,
        null,
        false,
        true,
        plannedDistanceM = 1_230.0,
        plannedTimeSec = 690,
      )
    val draft = RunLogState.from(row, Locale.ENGLISH)

    assertEquals(1_230.0, draft.distanceM)
    assertEquals(1_230.0, draft.toLog()?.distanceM)
  }

  @Test
  fun `draft distance is written in the app language when the process default is English`() {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.ENGLISH)
    try {
      val row =
        SetRowUi(
          0,
          0,
          "Outdoor run",
          null,
          null,
          null,
          null,
          false,
          true,
          plannedDistanceM = 1_230.0,
          plannedTimeSec = 690,
        )
      val draft = RunLogState.from(row, Locale.forLanguageTag("ru"))
      val metres = RunLogReducer.reduce(draft, RunLogEvent.UnitChanged(RunDistanceUnit.Meters))
      val back = RunLogReducer.reduce(metres, RunLogEvent.UnitChanged(RunDistanceUnit.Kilometers))

      assertEquals("1,23", draft.distanceInput)
      assertEquals("1230", metres.distanceInput)
      assertEquals("1,23", back.distanceInput)
      assertEquals(1_230.0, back.toLog()?.distanceM)
    } finally {
      Locale.setDefault(previous)
    }
  }

  @Test
  fun `unit switch keeps a distance with two fraction digits`() {
    val km = RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "1.23", "11:30")
    val metres = RunLogReducer.reduce(km, RunLogEvent.UnitChanged(RunDistanceUnit.Meters))

    assertEquals(1_230.0, metres.distanceM)
  }

  @Test
  fun `switching units converts the visible value but keeps the same distance`() {
    val km = RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "2.1", "11:30")
    val metres = RunLogReducer.reduce(km, RunLogEvent.UnitChanged(RunDistanceUnit.Meters))

    assertEquals(RunDistanceUnit.Meters, metres.unit)
    assertEquals("2100", metres.distanceInput)
    assertEquals(km.distanceM, metres.distanceM)
  }

  @Test
  fun `time input reads a clock and whole seconds`() {
    assertEquals(690, RunLogState(0, 0, 0, timeInput = "11:30").timeSec)
    assertEquals(80, RunLogState(0, 0, 0, timeInput = "80").timeSec)
    assertEquals(65, RunLogState(0, 0, 0, timeInput = "1:05").timeSec)
  }

  @Test
  fun `malformed or non-positive input cannot be saved`() {
    assertFalse(RunLogState(0, 0, 0, distanceInput = "2.1", timeInput = "11:70").valid)
    assertFalse(RunLogState(0, 0, 0, distanceInput = "0", timeInput = "11:30").valid)
    assertFalse(RunLogState(0, 0, 0, distanceInput = "abc", timeInput = "11:30").valid)
    assertTrue(RunLogState(0, 0, 0, distanceInput = "2.1", timeInput = "11:30").valid)
    assertNull(
      RunLogState(0, 0, 0, distanceInput = "2.1", timeInput = "11:30")
        .copy(blockIndex = -1)
        .toLog(),
    )
  }
}
