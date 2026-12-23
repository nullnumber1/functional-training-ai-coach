package com.nullnumber1.aifit.core.model.acceptance

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.withFrozenBlocks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Acceptance bounds of [withFrozenBlocks] (#618): every frozen index must exist in both plans. */
class FrozenBlocksBoundsAcceptanceTest {

  private fun planOf(vararg exerciseIds: String): WorkoutPlan =
    WorkoutPlan(
      title = "Session",
      rationale = "Because.",
      estimatedMinutes = 40,
      blocks = exerciseIds.map { block(it) },
    )

  private fun block(exerciseId: String): Block =
    Block(
      BlockKind.Strength,
      BlockFormat.Sets,
      TimerSpec(null, null, null, null, null, null),
      listOf(Item(exerciseId, null, 3, 10, null, null, null, null, 60, null)),
      null,
    )

  @Test
  fun `a frozen index equal to the plan size returns null`() {
    val plan = planOf("air_squat", "row")

    assertNull(plan.withFrozenBlocks(plan, setOf(plan.blocks.size)))
  }

  @Test
  fun `a frozen index outside the reworked plan returns null`() {
    val original = planOf("air_squat", "row")
    val reworked = planOf("deadlift")

    assertNull(reworked.withFrozenBlocks(original, setOf(1)))
  }

  @Test
  fun `a frozen index outside the original plan returns null`() {
    val original = planOf("air_squat")
    val reworked = planOf("deadlift", "press")

    assertNull(reworked.withFrozenBlocks(original, setOf(1)))
  }

  @Test
  fun `a negative frozen index returns null`() {
    val plan = planOf("air_squat", "row")

    assertNull(plan.withFrozenBlocks(plan, setOf(-1)))
  }

  @Test
  fun `the last valid index keeps the original block`() {
    val original = planOf("air_squat", "row")
    val reworked = planOf("deadlift", "press")

    val result = reworked.withFrozenBlocks(original, setOf(1))

    assertEquals(original.blocks[1], result?.blocks?.get(1))
    assertEquals(reworked.blocks[0], result?.blocks?.get(0))
  }

  @Test
  fun `every valid index keeps the original block`() {
    val original = planOf("air_squat", "row")
    val reworked = planOf("deadlift", "press")

    val result = reworked.withFrozenBlocks(original, setOf(0, 1))

    assertEquals(original.blocks, result?.blocks)
  }
}
