package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.features.workout.model.BlockUi

/** Which exercise, if any, the run hero can name for the current block. */
internal object RunHeroMapping {

  /**
   * Whether the hero can name the exercise being done now. Sets always have a position (the next
   * item with sets left) and EMOM follows its interval, so both show the card. Any other format
   * knows its exercise only when the block has a single item: AMRAP, For Time, Flow, Intervals and
   * Tabata run at their own pace or have no item order per interval, so a multi-item block has no
   * current exercise to name.
   */
  fun heroShowsExercise(block: BlockUi): Boolean =
    when {
      block.format == BlockFormat.Sets || block.format == BlockFormat.Emom -> true
      else -> block.items.size == 1
    }
}
