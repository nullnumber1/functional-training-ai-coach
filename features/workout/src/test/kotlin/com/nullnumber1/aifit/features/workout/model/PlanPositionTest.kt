package com.nullnumber1.aifit.features.workout.model

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.addItem
import com.nullnumber1.aifit.core.model.removeItem
import com.nullnumber1.aifit.core.model.withItem
import com.nullnumber1.aifit.core.model.withTimer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Finding an exercise or a block again after the plan changed (#685). */
class PlanPositionTest {
  private val before =
    plan(
      block(BlockFormat.Sets, "squat", "row", "plank"),
      block(BlockFormat.Flow, "stretch"),
      block(BlockFormat.ForTime, "burpee", "lunge"),
    )

  @Test
  fun `an unchanged plan keeps every position`() {
    assertEquals(PlanPosition(0, 1), before.locate(before, PlanPosition(0, 1)))
    assertEquals(PlanPosition(2, null), before.locate(before, PlanPosition(2, null)))
  }

  @Test
  fun `an exercise is followed when one before it is removed`() {
    val after = before.removeItem(0, 0)

    assertEquals(PlanPosition(0, 0), after.locate(before, PlanPosition(0, 1)))
    assertEquals(PlanPosition(0, 1), after.locate(before, PlanPosition(0, 2)))
    assertNull(after.locate(before, PlanPosition(0, 0)))
  }

  @Test
  fun `an exercise keeps its place when one after it is removed or added`() {
    val removed = before.removeItem(0, 2)
    assertEquals(PlanPosition(0, 0), removed.locate(before, PlanPosition(0, 0)))

    val added = before.addItem(0, item("lunge"))
    assertEquals(PlanPosition(0, 2), added.locate(before, PlanPosition(0, 2)))
  }

  @Test
  fun `later blocks are followed when an emptied block is removed`() {
    val after = before.removeItem(1, 0)

    assertEquals(PlanPosition(0, 0), after.locate(before, PlanPosition(0, 0)))
    assertNull(after.locate(before, PlanPosition(1, null)))
    assertEquals(PlanPosition(1, 1), after.locate(before, PlanPosition(2, 1)))
    assertEquals(PlanPosition(1, null), after.locate(before, PlanPosition(2, null)))
  }

  @Test
  fun `a replaced or edited exercise is not the one that was opened`() {
    assertNull(before.withItem(0, 0, item("lunge")).locate(before, PlanPosition(0, 0)))
    val heavier = before.withItem(0, 0, item("squat").copy(sets = 5))
    assertNull(heavier.locate(before, PlanPosition(0, 0)))
    assertEquals(PlanPosition(0, null), heavier.locate(before, PlanPosition(0, null)))
  }

  @Test
  fun `a timer edit keeps the block and its exercises`() {
    val after = before.withTimer(2, TimerSpec(null, 300, null, null, null, null))

    assertEquals(PlanPosition(2, 1), after.locate(before, PlanPosition(2, 1)))
  }

  @Test
  fun `a rewritten block is another block`() {
    val rewritten = before.copy(blocks = before.blocks.take(2) + block(BlockFormat.ForTime, "run"))
    assertNull(rewritten.locate(before, PlanPosition(2, null)))

    val shorter = plan(block(BlockFormat.Sets, "deadlift"))
    assertNull(shorter.locate(before, PlanPosition(0, 0)))
  }

  @Test
  fun `a block inserted before the opened one does not take its place`() {
    val inserted = before.blocks[0].copy(note = "inserted")
    val after = before.copy(blocks = listOf(inserted) + before.blocks)

    assertNull(after.locate(before, PlanPosition(0, 0)))
  }

  @Test
  fun `equal neighbours are not guessed after a removal`() {
    val twins = plan(block(BlockFormat.Sets, "squat", "squat", "row"))
    val after = twins.removeItem(0, 0)

    assertNull(after.locate(twins, PlanPosition(0, 0)))
    assertNull(after.locate(twins, PlanPosition(0, 1)))
    assertEquals(PlanPosition(0, 1), after.locate(twins, PlanPosition(0, 2)))
  }

  private fun plan(vararg blocks: Block) = WorkoutPlan("Plan", "Because", 45, blocks.toList())

  private fun block(format: BlockFormat, vararg exercises: String) =
    Block(
      BlockKind.Strength,
      format,
      TimerSpec(null, null, null, null, null, null),
      exercises.map(::item),
      null,
    )

  private fun item(id: String) = Item(id, null, 3, 10, null, null, null, null, null, null)
}
