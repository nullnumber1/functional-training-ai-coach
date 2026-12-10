package com.nullnumber1.aifit.features.workout.log

import com.nullnumber1.aifit.features.workout.log.SetEditEvent.KgDecremented
import com.nullnumber1.aifit.features.workout.log.SetEditEvent.KgIncremented
import com.nullnumber1.aifit.features.workout.log.SetEditEvent.RepsDecremented
import com.nullnumber1.aifit.features.workout.log.SetEditEvent.RepsIncremented
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame

class SetEditReducerTest {

  @Test
  fun `weight steps by two point five and snaps to the step`() {
    val state = SetEditState(60.0, 5)

    assertEquals(62.5, SetEditReducer.reduce(state, KgIncremented).kg)
    assertEquals(57.5, SetEditReducer.reduce(state, KgDecremented).kg)
    assertEquals(12.5, SetEditReducer.reduce(state, SetEditEvent.KgChanged(11.3)).kg)
    assertEquals(10.0, SetEditReducer.reduce(state, SetEditEvent.KgChanged(10.1)).kg)
  }

  @Test
  fun `weight is clamped to the allowed range`() {
    assertEquals(300.0, SetEditReducer.reduce(SetEditState(300.0, 5), KgIncremented).kg)
    assertEquals(0.0, SetEditReducer.reduce(SetEditState(0.0, 5), KgDecremented).kg)
    assertEquals(
      300.0,
      SetEditReducer.reduce(SetEditState(null, null), SetEditEvent.KgChanged(301.0)).kg,
    )
    assertEquals(
      0.0,
      SetEditReducer.reduce(SetEditState(null, null), SetEditEvent.KgChanged(-2.5)).kg,
    )
  }

  @Test
  fun `missing values step from zero`() {
    val state = SetEditState(null, null)

    assertEquals(2.5, SetEditReducer.reduce(state, KgIncremented).kg)
    assertEquals(0.0, SetEditReducer.reduce(state, KgDecremented).kg)
    assertEquals(1, SetEditReducer.reduce(state, RepsIncremented).reps)
    assertEquals(0, SetEditReducer.reduce(state, RepsDecremented).reps)
  }

  @Test
  fun `reps step by one and clamp to the allowed range`() {
    val state = SetEditState(60.0, 5)

    assertEquals(6, SetEditReducer.reduce(state, RepsIncremented).reps)
    assertEquals(4, SetEditReducer.reduce(state, RepsDecremented).reps)
    assertEquals(100, SetEditReducer.reduce(SetEditState(60.0, 100), RepsIncremented).reps)
    assertEquals(0, SetEditReducer.reduce(SetEditState(60.0, 0), RepsDecremented).reps)
    assertEquals(100, SetEditReducer.reduce(state, SetEditEvent.RepsChanged(101)).reps)
    assertEquals(0, SetEditReducer.reduce(state, SetEditEvent.RepsChanged(-3)).reps)
  }

  @Test
  fun `reducer leaves the previous state untouched`() {
    val state = SetEditState(60.0, 5)
    val next = SetEditReducer.reduce(state, KgIncremented)

    assertNotSame(state, next)
    assertEquals(60.0, state.kg)
    assertEquals(5, state.reps)
  }
}
