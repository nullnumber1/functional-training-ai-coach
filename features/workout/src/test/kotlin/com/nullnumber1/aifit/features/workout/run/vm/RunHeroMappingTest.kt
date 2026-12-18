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

  @Test
  fun `the hero names an exercise only when the position is known`() {
    // Sets and EMOM always have a position: sets left, or the interval.
    assertTrue(shows(BlockFormat.Sets, 2))
    assertTrue(shows(BlockFormat.Emom, 2))
    // A single item is known whatever the format.
    BlockFormat.entries.forEach { format -> assertTrue(shows(format, 1), format.name) }
    // Multi-item complexes and interval formats have no defined current exercise.
    listOf(
        BlockFormat.Amrap,
        BlockFormat.ForTime,
        BlockFormat.Flow,
        BlockFormat.Intervals,
        BlockFormat.Tabata,
      )
      .forEach { format -> assertFalse(shows(format, 2), format.name) }
  }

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
