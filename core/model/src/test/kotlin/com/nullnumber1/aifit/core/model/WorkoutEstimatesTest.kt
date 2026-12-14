package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

/** Rough wall-clock estimates of untimed sets and flow blocks. */
class WorkoutEstimatesTest {
  private val noTimer = TimerSpec(null, null, null, null, null, null)

  private fun item(
    reps: Int? = null,
    sets: Int? = null,
    timeSec: Int? = null,
    distanceM: Int? = null,
    calories: Int? = null,
    restSec: Int? = null,
  ) = Item("synthetic", null, sets, reps, timeSec, distanceM, calories, null, restSec, null)

  private fun flow(vararg items: Item) =
    Block(BlockKind.Warmup, BlockFormat.Flow, noTimer, items.toList(), null)

  @Test
  fun `a calorie only item costs five seconds per calorie plus a transition`() {
    assertEquals(75, flow(item(calories = 12)).estimatedSeconds())
  }

  @Test
  fun `a distance only item costs three tenths of a second per meter plus a transition`() {
    assertEquals(315, flow(item(distanceM = 1_000)).estimatedSeconds())
    assertEquals(1_515, flow(item(distanceM = 5_000)).estimatedSeconds())
  }

  @Test
  fun `a rep item costs three seconds per rep per set plus a transition per set`() {
    assertEquals(135, flow(item(reps = 10, sets = 3)).estimatedSeconds())
  }

  @Test
  fun `a timed item uses its time instead of the other doses and still gets a transition`() {
    val block = flow(item(reps = 6, timeSec = 120, distanceM = 500, calories = 30, sets = 2))
    assertEquals(270, block.estimatedSeconds())
  }

  @Test
  fun `transitions are charged once per set of every item`() {
    val block = flow(item(reps = 10, sets = 3), item(timeSec = 60))
    // 3 × (30 + 15) + 1 × (60 + 15) = 210 s.
    assertEquals(210, block.estimatedSeconds())
  }

  @Test
  fun `the five item warmup block of the hinge and press plan takes 237 seconds`() {
    // Row 12 kcal, cat-cow 10 reps, hip hinge 8 reps, band pull-apart 8 reps, scapular row 24 s.
    val block =
      flow(
        item(calories = 12),
        item(reps = 10),
        item(reps = 8),
        item(reps = 8),
        item(timeSec = 24),
      )
    assertEquals(237, block.estimatedSeconds())
  }
}
