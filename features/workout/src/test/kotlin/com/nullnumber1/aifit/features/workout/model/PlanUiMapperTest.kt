package com.nullnumber1.aifit.features.workout.model

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PlanUiMapperTest {

  private val catCow = item(exerciseId = "cat_cow", sets = 1)
  private val birdDog = item(proposed = "Bird dog", reps = 8)
  private val squat = item(exerciseId = "squat", sets = 5, reps = 5)
  private val plan =
    WorkoutPlan(
      title = "Session",
      rationale = "Rationale",
      estimatedMinutes = 45,
      blocks =
        listOf(
          Block(BlockKind.Warmup, BlockFormat.Flow, timer(), listOf(catCow, birdDog), null),
          Block(BlockKind.Strength, BlockFormat.Sets, timer(), listOf(squat), "Note"),
        ),
    )

  @Test
  fun `catalog names come from the map with an id fallback`() {
    val mapped = PlanUiMapper.map(plan, mapOf("cat_cow" to "Cat cow"), emptySet(), emptySet())

    assertEquals("Cat cow", mapped[0].items[0].name)
    assertEquals("squat", mapped[1].items[0].name)
    assertFalse(mapped[0].items[0].suggestion)
  }

  @Test
  fun `new exercise uses its own name and is a suggestion`() {
    val names = mapOf("cat_cow" to "Cat cow", "Bird dog" to "Catalog name")
    val mapped = PlanUiMapper.map(plan, names, emptySet(), emptySet())

    assertEquals("Bird dog", mapped[0].items[1].name)
    assertTrue(mapped[0].items[1].suggestion)
  }

  @Test
  fun `indices and plan objects are preserved`() {
    val mapped = PlanUiMapper.map(plan, emptyMap(), emptySet(), emptySet())

    assertEquals(listOf(0, 1), mapped.map { it.index })
    assertEquals(listOf(0, 1), mapped[0].items.map { it.index })
    assertEquals(listOf(0), mapped[1].items.map { it.index })
    assertSame(plan.blocks[0].timer, mapped[0].timer)
    assertSame(squat, mapped[1].items[0].item)
    assertEquals("Note", mapped[1].note)
    assertEquals(BlockKind.Strength, mapped[1].kind)
    assertEquals(BlockFormat.Sets, mapped[1].format)
  }

  @Test
  fun `completed and locked are per block`() {
    val mapped = PlanUiMapper.map(plan, emptyMap(), setOf(1), setOf(0, 1))

    assertEquals(false to true, mapped[0].completed to mapped[0].locked)
    assertEquals(true to true, mapped[1].completed to mapped[1].locked)
  }

  @Test
  fun `empty plan maps to no blocks`() {
    val empty = plan.copy(blocks = emptyList())

    assertEquals(emptyList(), PlanUiMapper.map(empty, emptyMap(), emptySet(), emptySet()))
  }

  private fun item(
    exerciseId: String? = null,
    proposed: String? = null,
    sets: Int? = null,
    reps: Int? = null,
  ) =
    Item(
      exerciseId = exerciseId,
      newExercise =
        proposed?.let { NewExercise(it, MovementPattern.Core, emptyList(), "Description") },
      sets = sets,
      reps = reps,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = null,
      restSec = null,
      note = null,
    )

  private fun timer() = TimerSpec(null, null, null, null, null, null)
}
