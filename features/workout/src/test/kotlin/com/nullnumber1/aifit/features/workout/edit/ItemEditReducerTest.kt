package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.WorkoutValidator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class ItemEditReducerTest {
  private val limits = WorkoutValidator.Limits()

  private val original =
    Item(
      exerciseId = "old",
      newExercise = null,
      sets = 3,
      reps = 10,
      timeSec = 60,
      distanceM = 200,
      calories = null,
      load = Load(kg = null, rpe = 7.0, percent1rm = null),
      restSec = 60,
      note = "keep",
    )

  private fun state(
    sets: Int? = 3,
    reps: Int? = 10,
    kg: Double? = null,
    calories: Int? = original.calories,
    distanceM: Int? = original.distanceM,
    timeSec: Int? = 60,
    restSec: Int? = 60,
    exerciseId: String? = "old",
    pattern: MovementPattern? = MovementPattern.Squat,
  ) =
    ItemEditState(
      exerciseId = exerciseId,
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

  private fun reduce(state: ItemEditState, event: ItemEditEvent) =
    ItemEditReducer.reduce(state, event)

  @Test
  fun `sets move by one and stop at validator limits`() {
    assertEquals(4, reduce(state(), ItemEditEvent.SetsDelta(1)).sets)
    assertEquals(2, reduce(state(), ItemEditEvent.SetsDelta(-1)).sets)
    assertEquals(
      limits.maxSets,
      reduce(state(sets = limits.maxSets), ItemEditEvent.SetsDelta(1)).sets,
    )
    assertEquals(
      limits.maxSets - 1,
      reduce(state(sets = limits.maxSets), ItemEditEvent.SetsDelta(-1)).sets,
    )
    assertEquals(1, reduce(state(sets = 1), ItemEditEvent.SetsDelta(-1)).sets)
  }

  @Test
  fun `unset integer fields start at the minimum`() {
    assertEquals(1, reduce(state(sets = null), ItemEditEvent.SetsDelta(1)).sets)
    assertEquals(1, reduce(state(sets = null), ItemEditEvent.SetsDelta(-1)).sets)
    assertEquals(1, reduce(state(reps = null), ItemEditEvent.RepsDelta(1)).reps)
    assertEquals(SECOND_STEP, reduce(state(timeSec = null), ItemEditEvent.TimeDelta(1)).timeSec)
    assertEquals(0, reduce(state(restSec = null), ItemEditEvent.RestDelta(1)).restSec)
  }

  @Test
  fun `reps move by the step and stop at the UI cap`() {
    assertEquals(15, reduce(state(), ItemEditEvent.RepsDelta(5)).reps)
    assertEquals(5, reduce(state(), ItemEditEvent.RepsDelta(-5)).reps)
    assertEquals(100, reduce(state(reps = 100), ItemEditEvent.RepsDelta(1)).reps)
    assertEquals(1, reduce(state(reps = 1), ItemEditEvent.RepsDelta(-1)).reps)
    // The validator does not bound reps: a planned 150 stays and steps down by one.
    assertEquals(149, reduce(state(reps = 150), ItemEditEvent.RepsDelta(-1)).reps)
    assertEquals(150, reduce(state(reps = 150), ItemEditEvent.RepsDelta(1)).reps)
  }

  @Test
  fun `kilograms move by 2 and a half within validator limits`() {
    assertEquals(2.5, reduce(state(), ItemEditEvent.KgDelta(2.5)).kg)
    assertEquals(5.0, reduce(state(kg = 2.5), ItemEditEvent.KgDelta(2.5)).kg)
    assertEquals(2.5, reduce(state(kg = 5.0), ItemEditEvent.KgDelta(-2.5)).kg)
    assertEquals(2.5, reduce(state(kg = 2.5), ItemEditEvent.KgDelta(-2.5)).kg)
    assertEquals(limits.maxKg, reduce(state(kg = limits.maxKg), ItemEditEvent.KgDelta(2.5)).kg)
    assertEquals(347.5, reduce(state(kg = 350.0), ItemEditEvent.KgDelta(-2.5)).kg)
    assertEquals(limits.maxKg, reduce(state(kg = 500.0), ItemEditEvent.KgDelta(-2.5)).kg)
    // A valid planned 1 kg never jumps up on minus; off-grid weights snap to the 2.5 grid.
    assertEquals(1.0, reduce(state(kg = 1.0), ItemEditEvent.KgDelta(-2.5)).kg)
    assertEquals(2.5, reduce(state(kg = 1.0), ItemEditEvent.KgDelta(2.5)).kg)
    assertEquals(102.5, reduce(state(kg = 101.3), ItemEditEvent.KgDelta(2.5)).kg)
    assertEquals(100.0, reduce(state(kg = 101.3), ItemEditEvent.KgDelta(-2.5)).kg)
  }

  @Test
  fun `manual kilograms accept comma and dot within validator limits`() {
    assertEquals(62.5, reduce(state(), ItemEditEvent.KgText("62,5")).kg)
    assertEquals(62.5, reduce(state(), ItemEditEvent.KgText("62.5")).kg)
    assertEquals(1.0, reduce(state(), ItemEditEvent.KgText("1")).kg)
    assertEquals(42.0, reduce(state(), ItemEditEvent.KgText(" 42, ")).kg)
    assertNull(reduce(state(), ItemEditEvent.KgText("")).kg)
    assertEquals(5.0, reduce(state(kg = 5.0), ItemEditEvent.KgText("401")).kg)
    assertEquals(5.0, reduce(state(kg = 5.0), ItemEditEvent.KgText("0")).kg)
    assertEquals(5.0, reduce(state(kg = 5.0), ItemEditEvent.KgText("-1")).kg)
    assertEquals(5.0, reduce(state(kg = 5.0), ItemEditEvent.KgText("12,5,5")).kg)
  }

  @Test
  fun `invalid kilogram text is flagged before saving`() {
    assertFalse(ItemEditReducer.isKgTextInvalid(""))
    assertFalse(ItemEditReducer.isKgTextInvalid("62,5"))
    assertFalse(ItemEditReducer.isKgTextInvalid("1"))
    assertFalse(ItemEditReducer.isKgTextInvalid("400"))
    assertTrue(ItemEditReducer.isKgTextInvalid("401"))
    assertTrue(ItemEditReducer.isKgTextInvalid("0"))
    assertTrue(ItemEditReducer.isKgTextInvalid("-1"))
    assertTrue(ItemEditReducer.isKgTextInvalid("12,5,5"))
    assertTrue(ItemEditReducer.isKgTextInvalid("abc"))
    assertFalse(ItemEditReducer.isKgTextInvalid("350"))
  }

  @Test
  fun `seconds move by the step and stop at validator limits`() {
    assertEquals(75, reduce(state(), ItemEditEvent.TimeDelta(15)).timeSec)
    assertEquals(45, reduce(state(), ItemEditEvent.TimeDelta(-15)).timeSec)
    assertEquals(10, reduce(state(timeSec = 10), ItemEditEvent.TimeDelta(-15)).timeSec)
    assertEquals(15, reduce(state(timeSec = 10), ItemEditEvent.TimeDelta(15)).timeSec)
    assertEquals(3990, reduce(state(timeSec = 4000), ItemEditEvent.TimeDelta(-15)).timeSec)
    assertEquals(4000, reduce(state(timeSec = 4000), ItemEditEvent.TimeDelta(15)).timeSec)
    assertEquals(
      limits.maxBlockSeconds,
      reduce(state(timeSec = limits.maxBlockSeconds), ItemEditEvent.TimeDelta(15)).timeSec,
    )
    assertEquals(75, reduce(state(), ItemEditEvent.RestDelta(15)).restSec)
    assertEquals(45, reduce(state(), ItemEditEvent.RestDelta(-15)).restSec)
    assertEquals(0, reduce(state(restSec = 0), ItemEditEvent.RestDelta(-15)).restSec)
    assertEquals(
      limits.maxRestSeconds,
      reduce(state(restSec = limits.maxRestSeconds), ItemEditEvent.RestDelta(15)).restSec,
    )
    assertEquals(
      limits.maxRestSeconds,
      reduce(state(restSec = 601), ItemEditEvent.RestDelta(-15)).restSec,
    )
  }

  @Test
  fun `calories step by one and stop at the validator limit`() {
    assertEquals(13, reduce(state(calories = 12), ItemEditEvent.CaloriesDelta(1)).calories)
    assertEquals(11, reduce(state(calories = 12), ItemEditEvent.CaloriesDelta(-1)).calories)
    assertEquals(
      MIN_CALORIES,
      reduce(state(calories = null), ItemEditEvent.CaloriesDelta(1)).calories,
    )
    assertEquals(
      MIN_CALORIES,
      reduce(state(calories = null), ItemEditEvent.CaloriesDelta(-1)).calories,
    )
    assertEquals(
      editLimits.maxCalories,
      reduce(state(calories = 300), ItemEditEvent.CaloriesDelta(1)).calories,
    )
    assertEquals(
      editLimits.maxCalories - 1,
      reduce(state(calories = 300), ItemEditEvent.CaloriesDelta(-1)).calories,
    )
  }

  @Test
  fun `distance steps by ten and stops at five kilometers`() {
    assertEquals(50, reduce(state(distanceM = 40), ItemEditEvent.DistanceDelta(10)).distanceM)
    assertEquals(30, reduce(state(distanceM = 40), ItemEditEvent.DistanceDelta(-10)).distanceM)
    assertEquals(
      MIN_DISTANCE_M,
      reduce(state(distanceM = null), ItemEditEvent.DistanceDelta(10)).distanceM,
    )
    assertEquals(
      MIN_DISTANCE_M,
      reduce(state(distanceM = null), ItemEditEvent.DistanceDelta(-10)).distanceM,
    )
    assertEquals(
      MAX_EDIT_DISTANCE_M,
      reduce(state(distanceM = 5_000), ItemEditEvent.DistanceDelta(10)).distanceM,
    )
    assertEquals(
      MAX_EDIT_DISTANCE_M - 10,
      reduce(state(distanceM = 5_000), ItemEditEvent.DistanceDelta(-10)).distanceM,
    )
    // A planned distance above the editor cap is not silently cut down by a single press.
    assertEquals(
      7_990,
      reduce(state(distanceM = 8_000), ItemEditEvent.DistanceDelta(-10)).distanceM,
    )
    assertEquals(8_000, reduce(state(distanceM = 8_000), ItemEditEvent.DistanceDelta(10)).distanceM)
    assertEquals(
      emptyList(),
      validate(reduce(state(distanceM = 8_000), ItemEditEvent.DistanceDelta(-10)).toItem()),
    )
  }

  @Test
  fun `calorie and distance edits land in the item without changing the load`() {
    val item =
      reduce(
          state(calories = 12, distanceM = null, kg = null, pattern = MovementPattern.Cardio),
          ItemEditEvent.CaloriesDelta(1),
        )
        .toItem()
    assertEquals(13, item.calories)
    assertNull(item.distanceM)
    assertEquals(Load(kg = null, rpe = 7.0, percent1rm = null), item.load)
    assertEquals(
      50,
      reduce(state(distanceM = 40), ItemEditEvent.DistanceDelta(10)).toItem().distanceM,
    )
  }

  @Test
  fun `exercise event replaces the pattern and keeps every dose value`() {
    val option = ExerciseOption("row-1", "Row for calories", MovementPattern.Cardio)
    val result =
      reduce(
        state(sets = 4, reps = 6, pattern = MovementPattern.Hinge),
        ItemEditEvent.Exercise(option),
      )
    assertEquals("row-1", result.exerciseId)
    assertEquals("Row for calories", result.exerciseName)
    assertEquals(MovementPattern.Cardio, result.pattern)
    assertEquals(4, result.sets)
    assertEquals(6, result.reps)
    assertEquals(12, reduce(state(calories = 12), ItemEditEvent.Exercise(option)).calories)
  }

  @Test
  fun `rejected edit returns the same state`() {
    val state = state(sets = limits.maxSets)
    assertSame(state, reduce(state, ItemEditEvent.SetsDelta(1)))
  }

  @Test
  fun `toItem keeps undisplayed fields and the RPE load`() {
    val result = state(sets = 5, reps = 12, timeSec = 90, restSec = 90).toItem()
    assertEquals(
      Item(
        exerciseId = "old",
        newExercise = null,
        sets = 5,
        reps = 12,
        timeSec = 90,
        distanceM = 200,
        calories = null,
        load = Load(kg = null, rpe = 7.0, percent1rm = null),
        restSec = 90,
        note = "keep",
      ),
      result,
    )
  }

  @Test
  fun `toItem replaces the load only when kilograms are set`() {
    assertEquals(Load(kg = 60.0, rpe = null, percent1rm = null), state(kg = 60.0).toItem().load)
  }

  @Test
  fun `toItem keeps a new exercise until a catalog option is picked`() {
    val newExercise =
      NewExercise("Thruster", MovementPattern.Squat, listOf(Equipment.Barbell), "Squat to press")
    val draft = state(exerciseId = null).copy(original = original.copy(newExercise = newExercise))
    assertEquals(newExercise, draft.toItem().newExercise)
    val picked =
      reduce(draft, ItemEditEvent.Exercise(ExerciseOption("id", "Name", MovementPattern.Squat)))
        .toItem()
    assertEquals("id", picked.exerciseId)
    assertNull(picked.newExercise)
  }

  @Test
  fun `toItem output is accepted by WorkoutValidator at the limits`() {
    val item =
      state(
          sets = limits.maxSets,
          kg = limits.maxKg,
          timeSec = limits.maxBlockSeconds,
          restSec = limits.maxRestSeconds,
        )
        .toItem()
    val block =
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(item),
        null,
      )
    val plan = WorkoutPlan("Plan", "Because", 60, listOf(block))
    val validator =
      WorkoutValidator(mapOf("old" to listOf(listOf(Equipment.Bodyweight))), emptySet())
    assertEquals(emptyList<String>(), validator.validate(plan, null))
  }

  @Test
  fun `every press from an item at the validator limits stays accepted by WorkoutValidator`() {
    val extremes =
      listOf(
        state(sets = limits.maxSets, kg = limits.maxKg, restSec = limits.maxRestSeconds),
        state(sets = 1, reps = 1, kg = 0.5, timeSec = 1, restSec = 0),
      )
    val presses =
      listOf(
        ItemEditEvent.SetsDelta(1),
        ItemEditEvent.SetsDelta(-1),
        ItemEditEvent.RepsDelta(1),
        ItemEditEvent.RepsDelta(-1),
        ItemEditEvent.KgDelta(2.5),
        ItemEditEvent.KgDelta(-2.5),
        ItemEditEvent.CaloriesDelta(1),
        ItemEditEvent.CaloriesDelta(-1),
        ItemEditEvent.DistanceDelta(10),
        ItemEditEvent.DistanceDelta(-10),
        ItemEditEvent.TimeDelta(15),
        ItemEditEvent.TimeDelta(-15),
        ItemEditEvent.RestDelta(15),
        ItemEditEvent.RestDelta(-15),
      )
    for (start in extremes) {
      assertEquals(emptyList(), validate(start.toItem()), "$start")
      for (press in presses) {
        val item = reduce(start, press).toItem()
        assertEquals(emptyList(), validate(item), "$press from $start")
      }
    }
  }

  private fun validate(item: Item): List<String> {
    val block =
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(item),
        null,
      )
    val plan = WorkoutPlan("Plan", "Because", 60, listOf(block))
    return WorkoutValidator(mapOf("old" to listOf(listOf(Equipment.Bodyweight))), emptySet())
      .validate(plan, null)
  }
}
