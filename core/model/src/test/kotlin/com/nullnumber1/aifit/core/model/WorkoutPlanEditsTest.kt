package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WorkoutPlanEditsTest {

  private val noTimer = TimerSpec(null, null, null, null, null, null)

  private fun item(id: String? = "air_squat", new: NewExercise? = null, reps: Int? = 10): Item =
    Item(id, new, 3, reps, null, null, null, Load(20.0, null, null), 60, null)

  private fun block(items: List<Item>, timer: TimerSpec = noTimer) =
    Block(BlockKind.Strength, BlockFormat.Sets, timer, items, null)

  /** Two blocks with two items each; block 0 item 0 has a proposed exercise. */
  private fun plan(): WorkoutPlan {
    val proposal =
      NewExercise("Crawl", MovementPattern.Locomotion, listOf(Equipment.Bodyweight), "Floor crawl")
    return WorkoutPlan(
      title = "Session",
      rationale = "Because.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          block(listOf(item(id = null, new = proposal), item("row", reps = 12))),
          block(listOf(item("push_up"), item("plank"))),
        ),
    )
  }

  private fun singleItemBlocks(): WorkoutPlan =
    plan().copy(blocks = listOf(block(listOf(item("air_squat"))), block(listOf(item("row")))))

  private fun singleBlock(): WorkoutPlan =
    plan().copy(blocks = listOf(block(listOf(item("air_squat")))))

  @Test
  fun `replaceExercise confirms proposal and keeps dose`() {
    val before = plan()

    val after = before.replaceExercise(0, 0, "air_squat")
    val changed = after.blocks[0].items[0]

    assertEquals("air_squat", changed.exerciseId)
    assertEquals(null, changed.newExercise)
    assertEquals(3, changed.sets)
    assertEquals(10, changed.reps)
    assertEquals(Load(20.0, null, null), changed.load)
    assertEquals(60, changed.restSec)
    assertEquals(before.blocks[0].items[1], after.blocks[0].items[1])
    assertEquals(before.blocks[1], after.blocks[1])
    assertEquals("Session", after.title)
    assertNotSame(before, after)
    assertEquals(plan(), before)
  }

  @Test
  fun `withItem replaces one item only`() {
    val before = plan()
    val replacement = item("dip", reps = 8)

    val after = before.withItem(1, 1, replacement)

    assertEquals(replacement, after.blocks[1].items[1])
    assertEquals(before.blocks[1].items[0], after.blocks[1].items[0])
    assertEquals(before.blocks[0], after.blocks[0])
    assertNotSame(before, after)
    assertEquals(plan(), before)
  }

  @Test
  fun `addItem appends to the end of the block`() {
    val before = plan()
    val added = item("burpee")

    val after = before.addItem(0, added)

    assertEquals(
      listOf(before.blocks[0].items[0], before.blocks[0].items[1], added),
      after.blocks[0].items,
    )
    assertEquals(before.blocks[1], after.blocks[1])
    assertNotSame(before, after)
    assertEquals(plan(), before)
  }

  @Test
  fun `removeItem drops one item and keeps the block`() {
    val before = plan()

    val after = before.removeItem(0, 0)

    assertEquals(listOf(before.blocks[0].items[1]), after.blocks[0].items)
    assertEquals(before.blocks[1], after.blocks[1])
    assertNotSame(before, after)
    assertEquals(plan(), before)
  }

  @Test
  fun `removeItem removes the block when its last item goes`() {
    val before = singleItemBlocks()

    val after = before.removeItem(1, 0)

    assertEquals(1, after.blocks.size)
    assertEquals(before.blocks[0], after.blocks[0])
    assertNotSame(before, after)
    assertEquals(singleItemBlocks(), before)
  }

  @Test
  fun `removeItem refuses to drop the last block`() {
    val before = singleBlock()

    val failure = assertFailsWith<IllegalArgumentException> { before.removeItem(0, 0) }

    assertTrue("blocks[0]" in failure.message.orEmpty(), failure.message)
    assertEquals(singleBlock(), before)
  }

  @Test
  fun `withTimer replaces the timer of one block`() {
    val before = plan()
    val timer = noTimer.copy(durationSec = 600)

    val after = before.withTimer(1, timer)

    assertEquals(timer, after.blocks[1].timer)
    assertEquals(before.blocks[1].items, after.blocks[1].items)
    assertEquals(before.blocks[0], after.blocks[0])
    assertNotSame(before, after)
    assertEquals(plan(), before)
  }

  @Test
  fun `removeBlock drops one block and keeps the rest`() {
    val before = plan()

    assertEquals(listOf(before.blocks[1]), before.removeBlock(0).blocks)
    assertEquals(listOf(before.blocks[0]), before.removeBlock(1).blocks)
    assertEquals(plan(), before)
  }

  @Test
  fun `removeBlock refuses the last remaining block`() {
    val failure = assertFailsWith<IllegalArgumentException> { singleBlock().removeBlock(0) }

    assertTrue("blocks[0]" in failure.message.orEmpty(), failure.message)
  }

  @Test
  fun `invalid block index is rejected with its path`() {
    val before = plan()

    val tooLarge = assertFailsWith<IllegalArgumentException> { before.withTimer(2, noTimer) }
    assertTrue("blocks[2]" in tooLarge.message.orEmpty(), tooLarge.message)
    val negative = assertFailsWith<IllegalArgumentException> { before.addItem(-1, item()) }
    assertTrue("blocks[-1]" in negative.message.orEmpty(), negative.message)
    assertFailsWith<IllegalArgumentException> { before.removeBlock(2) }
    assertFailsWith<IllegalArgumentException> { before.removeItem(2, 0) }
    assertEquals(plan(), before)
  }

  @Test
  fun `invalid item index is rejected with the full path`() {
    val before = plan()

    val tooLarge = assertFailsWith<IllegalArgumentException> { before.withItem(1, 2, item()) }
    assertTrue("blocks[1].items[2]" in tooLarge.message.orEmpty(), tooLarge.message)
    val negative = assertFailsWith<IllegalArgumentException> { before.replaceExercise(0, -1, "x") }
    assertTrue("blocks[0].items[-1]" in negative.message.orEmpty(), negative.message)
    val onRemoval = assertFailsWith<IllegalArgumentException> { before.removeItem(0, 5) }
    assertTrue("blocks[0].items[5]" in onRemoval.message.orEmpty(), onRemoval.message)
    assertEquals(plan(), before)
  }

  @Test
  fun `withFrozenBlocks takes frozen blocks from the original plan`() {
    val original = plan()
    val reworked =
      original.copy(
        title = "Reworked",
        blocks =
          listOf(
            original.blocks[0].copy(items = listOf(item("deadlift"))),
            original.blocks[1].copy(timer = noTimer.copy(durationSec = 600)),
          ),
      )

    val result = reworked.withFrozenBlocks(original, setOf(0))

    assertEquals("Reworked", result?.title)
    assertEquals(original.blocks[0], result?.blocks?.get(0))
    assertEquals(reworked.blocks[1], result?.blocks?.get(1))
    assertNotSame(reworked, result)
    assertEquals(plan(), original)
  }

  @Test
  fun `withFrozenBlocks can freeze every block`() {
    val original = plan()
    val reworked =
      original.copy(
        title = "Reworked",
        blocks = original.blocks.map { it.copy(items = emptyList()) },
      )

    val result = reworked.withFrozenBlocks(original, setOf(0, 1))

    assertEquals(original.blocks, result?.blocks)
    assertEquals("Reworked", result?.title)
    assertEquals(plan(), original)
  }

  @Test
  fun `withFrozenBlocks with no frozen indices returns a copy`() {
    val reworked = plan().copy(title = "Reworked")

    val result = reworked.withFrozenBlocks(plan(), emptySet())

    assertEquals(reworked, result)
    assertNotSame(reworked, result)
  }

  @Test
  fun `withFrozenBlocks returns null when an index is outside either plan`() {
    val original = plan()
    val shorter = original.copy(blocks = listOf(original.blocks[0]))

    assertNull(shorter.withFrozenBlocks(original, setOf(1)))
    assertNull(original.withFrozenBlocks(shorter, setOf(1)))
    assertNull(original.withFrozenBlocks(original, setOf(-1)))
  }

  @Test
  fun `withFrozenBlocks rejects a frozen index equal to the size of either plan`() {
    val original = plan()
    val reworked = original.copy(blocks = listOf(block(listOf(item("deadlift")))))

    assertNull(reworked.withFrozenBlocks(original, setOf(1)))
    assertNull(original.withFrozenBlocks(reworked, setOf(1)))
    assertNull(original.withFrozenBlocks(original, setOf(2)))
    assertNull(singleBlock().withFrozenBlocks(singleBlock(), setOf(1)))
  }

  @Test
  fun `withFrozenBlocks keeps the original block at the last valid index`() {
    val original = plan()
    val reworked =
      original.copy(
        title = "Reworked",
        blocks = listOf(block(listOf(item("deadlift"))), block(listOf(item("press")))),
      )

    val result = reworked.withFrozenBlocks(original, setOf(1))

    assertEquals("Reworked", result?.title)
    assertEquals(reworked.blocks[0], result?.blocks?.get(0))
    assertEquals(original.blocks[1], result?.blocks?.get(1))
    assertEquals(2, result?.blocks?.size)
    assertEquals(plan(), original)
  }

  @Test
  fun `withFrozenBlocks matches by index and cannot repair a shifted structure`() {
    val original = plan()
    val reworked = original.copy(blocks = listOf(original.blocks[1], original.blocks[0]))

    val result = reworked.withFrozenBlocks(original, setOf(1))

    // Index matching keeps the frozen block but leaves the shift at block 0 in place.
    assertEquals(reworked.blocks[0], result?.blocks?.get(0))
    assertEquals(original.blocks[1], result?.blocks?.get(1))
    assertEquals(plan(), original)
  }
}
