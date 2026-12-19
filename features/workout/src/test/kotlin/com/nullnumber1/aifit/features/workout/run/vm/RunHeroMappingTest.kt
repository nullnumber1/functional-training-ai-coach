package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The hero names an exercise only where the run knows which one is being done. */
class RunHeroMappingTest {

  // Row: Sets always has a position, the next item with sets left.
  @Test fun `sets with several items shows the exercise`() = assertTrue(shows(BlockFormat.Sets, 2))

  // Row: EMOM follows its interval.
  @Test fun `emom with several items shows the exercise`() = assertTrue(shows(BlockFormat.Emom, 2))

  // Row: a block with exactly one item knows its exercise whatever the format.
  @Test
  fun `a single-item block shows the exercise in every format`() =
    BlockFormat.entries.forEach { format -> assertTrue(shows(format, 1), format.name) }

  // Row: AMRAP, For Time, Flow, Intervals and Tabata with two or more items have no current
  // exercise.
  @Test
  fun `amrap with several items shows no exercise`() = assertFalse(shows(BlockFormat.Amrap, 2))

  @Test
  fun `for time with several items shows no exercise`() = assertFalse(shows(BlockFormat.ForTime, 2))

  @Test fun `flow with several items shows no exercise`() = assertFalse(shows(BlockFormat.Flow, 2))

  @Test
  fun `intervals with several items shows no exercise`() =
    assertFalse(shows(BlockFormat.Intervals, 2))

  @Test
  fun `tabata with several items shows no exercise`() = assertFalse(shows(BlockFormat.Tabata, 2))

  private fun shows(format: BlockFormat, count: Int): Boolean =
    RunHeroMapping.heroShowsExercise(
      BlockUi(
        index = 0,
        kind = BlockKind.Metcon,
        format = format,
        timer = TimerSpec(null, null, null, null, null, null),
        items = List(count) { index -> ItemUi(index, "Item $index", item(), false) },
        note = null,
        completed = false,
        locked = false,
      ),
    )

  private fun item() = Item("air_squat", null, null, 10, null, null, null, null, null, null)
}
