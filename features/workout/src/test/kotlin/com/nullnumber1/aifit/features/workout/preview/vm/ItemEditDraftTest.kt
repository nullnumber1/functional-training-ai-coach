package com.nullnumber1.aifit.features.workout.preview.vm

import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ItemEditDraftTest {
  @Test
  fun `draft keeps the catalog pattern and the dose values of the item`() {
    val item =
      Item(
        exerciseId = "farmer_carry",
        newExercise = null,
        sets = 3,
        reps = null,
        timeSec = null,
        distanceM = 40,
        calories = null,
        load = Load(kg = 32.0, rpe = null, percent1rm = null),
        restSec = 60,
        note = "keep",
      )
    val draft = itemEditDraft(item, "Farmer carry", MovementPattern.Carry)

    assertEquals(MovementPattern.Carry, draft.pattern)
    assertEquals(40, draft.distanceM)
    assertEquals(32.0, draft.kg)
    assertEquals(3, draft.sets)
    assertEquals(item, draft.toItem())
  }

  @Test
  fun `an exercise outside the catalog has no pattern`() {
    val item = Item("hip-stretch", null, 3, null, 60, null, 12, null, null, null)
    val draft = itemEditDraft(item, "hip-stretch", null)

    assertNull(draft.pattern)
    assertEquals(12, draft.calories)
    assertEquals(60, draft.timeSec)
    assertEquals(item, draft.toItem())
  }
}
