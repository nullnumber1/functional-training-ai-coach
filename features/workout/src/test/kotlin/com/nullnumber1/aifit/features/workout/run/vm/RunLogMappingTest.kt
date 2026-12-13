package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Log rows of run items: one row per prescribed round, including interval runs (F8, F18). */
class RunLogMappingTest {

  @Test
  fun `an interval run logs one line per round`() {
    val block = runBlock(BlockFormat.Intervals, rounds = 6, distanceM = 400)

    val rows = RunMapping.setRows(block, blockUi(block), 2, emptyList())

    assertEquals((0 until 6).toList(), rows.map { it.setIndex })
    assertEquals(List(6) { "Outdoor run" }, rows.map { it.exerciseName })
  }

  @Test
  fun `a run without a set count still has one log row`() {
    val block = runBlock(BlockFormat.Flow, rounds = null, distanceM = 2_100)

    val rows = RunMapping.setRows(block, blockUi(block), 0, emptyList())

    assertEquals(listOf("Outdoor run"), rows.map { it.exerciseName })
    assertEquals(1, RunMapping.runRounds(block, block.items[0]))
  }

  @Test
  fun `a time-only locomotion item creates a log row through its catalog pattern`() {
    val block =
      Block(
        BlockKind.Warmup,
        BlockFormat.Flow,
        TimerSpec(null, null, null, null, null, null),
        listOf(
          Item("outdoor-run", null, null, null, 600, null, null, null, null, null),
        ),
        null,
      )
    val exercises =
      listOf(
        Exercise(ExerciseId("outdoor-run"), "Outdoor run", MovementPattern.Locomotion, emptyList()),
      )

    val withPattern = RunMapping.setRows(block, blockUi(block), 0, emptyList(), exercises)
    val withoutPattern = RunMapping.setRows(block, blockUi(block), 0, emptyList())

    assertEquals(1, withPattern.size)
    assertTrue(withPattern.single().isRun)
    // Without the catalog pattern the time is not a run: the item still has its own log line.
    assertEquals(1, withoutPattern.size)
    assertTrue(withoutPattern.none { it.isRun })
  }

  @Test
  fun `a run inside a sets block is logged once as a run`() {
    val block = runBlock(BlockFormat.Sets, rounds = null, distanceM = 400, sets = 2)

    val rows = RunMapping.setRows(block, blockUi(block), 0, emptyList())

    assertEquals(listOf(0, 1), rows.map { it.setIndex })
    assertTrue(rows.all { it.isRun })
  }

  private fun runBlock(
    format: BlockFormat,
    rounds: Int?,
    distanceM: Int,
    sets: Int? = null,
  ) =
    Block(
      BlockKind.Metcon,
      format,
      TimerSpec(null, null, null, 60, 90, rounds),
      listOf(
        Item("outdoor-run", null, sets, null, 90, distanceM, null, null, null, null),
      ),
      null,
    )

  private fun blockUi(block: Block) =
    BlockUi(
      index = 0,
      kind = block.kind,
      format = block.format,
      timer = block.timer,
      items =
        block.items.mapIndexed { index, item ->
          ItemUi(index, "Outdoor run", item, suggestion = false)
        },
      note = null,
      completed = false,
      locked = false,
    )
}
