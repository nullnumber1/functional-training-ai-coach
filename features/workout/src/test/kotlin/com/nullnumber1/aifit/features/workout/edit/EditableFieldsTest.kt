package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import kotlin.test.Test
import kotlin.test.assertEquals

class EditableFieldsTest {
  private val original =
    Item(
      exerciseId = "old",
      newExercise = null,
      sets = null,
      reps = null,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = null,
      restSec = null,
      note = null,
    )

  private fun state(
    pattern: MovementPattern?,
    sets: Int? = null,
    reps: Int? = null,
    kg: Double? = null,
    calories: Int? = null,
    distanceM: Int? = null,
    timeSec: Int? = null,
    restSec: Int? = null,
  ) =
    ItemEditState(
      exerciseId = "old",
      exerciseName = "Old movement",
      pattern = pattern,
      sets = sets,
      reps = reps,
      kg = kg,
      calories = calories,
      distanceM = distanceM,
      timeSec = timeSec,
      restSec = restSec,
      original = original,
    )

  @Test
  fun `each catalog pattern uses its own table of fields`() {
    val strength =
      setOf(EditField.Sets, EditField.Reps, EditField.Time, EditField.Kg, EditField.Rest)
    for (pattern in
      listOf(
        MovementPattern.Squat,
        MovementPattern.Hinge,
        MovementPattern.PushHorizontal,
        MovementPattern.PushVertical,
        MovementPattern.PullHorizontal,
        MovementPattern.PullVertical,
        MovementPattern.Core,
        MovementPattern.Olympic,
      )) {
      assertEquals(strength, editableFields(state(pattern)), "$pattern")
    }
    assertEquals(
      setOf(EditField.Calories, EditField.Distance, EditField.Time, EditField.Rest),
      editableFields(state(MovementPattern.Cardio)),
    )
    assertEquals(
      setOf(EditField.Sets, EditField.Distance, EditField.Time, EditField.Kg, EditField.Rest),
      editableFields(state(MovementPattern.Carry)),
    )
    assertEquals(
      setOf(EditField.Distance, EditField.Time, EditField.Rest),
      editableFields(state(MovementPattern.Locomotion)),
    )
    assertEquals(
      setOf(EditField.Sets, EditField.Reps, EditField.Time, EditField.Rest),
      editableFields(state(MovementPattern.Mobility)),
    )
  }

  @Test
  fun `every pattern of the enum has a row in the table`() {
    assertEquals(MovementPattern.entries.toSet(), patternFields.keys)
  }

  @Test
  fun `an exercise outside the catalog shows all fields`() {
    assertEquals(EditField.entries.toSet(), editableFields(state(null)))
  }

  @Test
  fun `a planned value is never hidden by the pattern table`() {
    assertEquals(
      setOf(
        EditField.Sets,
        EditField.Reps,
        EditField.Time,
        EditField.Rest,
        EditField.Calories,
        EditField.Distance,
      ),
      editableFields(state(MovementPattern.Cardio, sets = 4, reps = 10)),
    )
    assertEquals(
      EditField.entries.toSet(),
      editableFields(state(MovementPattern.Cardio, sets = 4, reps = 10, kg = 20.0)),
    )
    assertEquals(
      setOf(
        EditField.Sets,
        EditField.Distance,
        EditField.Time,
        EditField.Kg,
        EditField.Rest,
        EditField.Calories,
      ),
      editableFields(state(MovementPattern.Carry, calories = 15)),
    )
  }

  @Test
  fun `a load without kilograms does not add the weight field to cardio`() {
    val originalWithRpe = original.copy(load = Load(kg = null, rpe = 6.0, percent1rm = null))
    val draft = state(MovementPattern.Cardio, calories = 12).copy(original = originalWithRpe)
    assertEquals(
      setOf(EditField.Calories, EditField.Distance, EditField.Time, EditField.Rest),
      editableFields(draft),
    )
  }
}
