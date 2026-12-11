package com.nullnumber1.aifit.features.workout.log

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
  fun `prefill of a planned hour keeps all sixty minutes`() {
    val row =
      SetRowUi(0, 0, "Outdoor run", null, null, null, null, false, true, plannedTimeSec = 3_600)

    assertEquals("60:00", RunLogState.from(row).timeInput)
    assertEquals(3_600, RunLogState.from(row).timeSec)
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
