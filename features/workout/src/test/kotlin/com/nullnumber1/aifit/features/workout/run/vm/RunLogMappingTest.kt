package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlin.test.Test
import kotlin.test.assertEquals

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
  fun `a prescribed distance creates a log row outside sets blocks`() {
    val block = runBlock(BlockFormat.Flow, rounds = null, distanceM = 2_100, sets = 1)

    val rows = RunMapping.setRows(block, blockUi(block), 0, emptyList())

    assertEquals(listOf("Outdoor run"), rows.map { it.exerciseName })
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
