package com.nullnumber1.aifit.features.workout.log

import com.nullnumber1.aifit.features.workout.log.MetconResultEvent.CappedOutChanged
import com.nullnumber1.aifit.features.workout.log.MetconResultEvent.ExtraRepsChanged
import com.nullnumber1.aifit.features.workout.log.MetconResultEvent.MinutesAdjusted
import com.nullnumber1.aifit.features.workout.log.MetconResultEvent.RoundsChanged
import com.nullnumber1.aifit.features.workout.log.MetconResultEvent.SecondsAdjusted
import com.nullnumber1.aifit.features.workout.log.MetconResultEvent.TimeChanged
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame

class MetconResultReducerTest {

  private val state =
    MetconResultState(
      blockIndex = 1,
      mode = MetconInputMode.Time,
      timeCapSec = 600,
      rounds = 3,
      extraReps = 7,
      timeSec = 0,
      cappedOut = false,
    )

  @Test
  fun `rounds and extra reps clamp to the allowed range`() {
    assertEquals(4, MetconResultReducer.reduce(state, RoundsChanged(4)).rounds)
    assertEquals(100, MetconResultReducer.reduce(state, RoundsChanged(101)).rounds)
    assertEquals(0, MetconResultReducer.reduce(state, RoundsChanged(-1)).rounds)
    assertEquals(100, MetconResultReducer.reduce(state, ExtraRepsChanged(200)).extraReps)
    assertEquals(0, MetconResultReducer.reduce(state, ExtraRepsChanged(-5)).extraReps)
  }

  @Test
  fun `minutes and seconds step the shared clock`() {
    val twoMinutes = MetconResultReducer.reduce(state, MinutesAdjusted(2))
    val withSeconds = MetconResultReducer.reduce(twoMinutes, SecondsAdjusted(5))

    assertEquals(120, twoMinutes.timeSec)
    assertEquals(125, withSeconds.timeSec)
    assertEquals(120, MetconResultReducer.reduce(withSeconds, SecondsAdjusted(-5)).timeSec)
    assertEquals(0, MetconResultReducer.reduce(state, MinutesAdjusted(-1)).timeSec)
  }

  @Test
  fun `clock stops at 59 minutes 59 seconds`() {
    val max = MetconResultReducer.reduce(state, TimeChanged(4_000))

    assertEquals(MetconResultState.MAX_TIME_SEC, max.timeSec)
    assertEquals(
      MetconResultState.MAX_TIME_SEC,
      MetconResultReducer.reduce(max, SecondsAdjusted(1)).timeSec,
    )
    assertEquals(0, MetconResultReducer.reduce(state, TimeChanged(-1)).timeSec)
  }

  @Test
  fun `time cap toggle survives other edits`() {
    val capped = MetconResultReducer.reduce(state, CappedOutChanged(true))

    assertEquals(true, capped.cappedOut)
    assertEquals(true, MetconResultReducer.reduce(capped, MinutesAdjusted(1)).cappedOut)
    assertEquals(false, MetconResultReducer.reduce(capped, CappedOutChanged(false)).cappedOut)
  }

  @Test
  fun `reducer leaves the previous state untouched`() {
    val next = MetconResultReducer.reduce(state, RoundsChanged(9))

    assertNotSame(state, next)
    assertEquals(3, state.rounds)
    assertEquals(0, state.timeSec)
  }
}
