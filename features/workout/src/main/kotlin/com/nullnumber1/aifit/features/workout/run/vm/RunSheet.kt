package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.TimerEditState

/** Bottom sheet open over the run screen; drafts live here so the Route stays stateless. */
sealed interface RunSheet {
  /** Sheets opened from the Adjust sheet; drafts live in the ViewModel across recomposition. */
  data class ItemEdit(val block: Int, val item: Int, val draft: ItemEditState) : RunSheet

  data class TimerEdit(val block: Int, val draft: TimerEditState) : RunSheet

  data class ExercisePicker(
    val block: Int,
    val item: Int?,
    val draft: ItemEditState?,
    val options: List<ExerciseOption>,
    val query: String = "",
  ) : RunSheet

  /**
   * F12 technique sheet of one exercise; opening it never touches the timer. [returnTo] keeps the
   * sheet a technique was opened from (item draft or picker), so dismissing returns to it with the
   * same draft and query; [draft] is set only for the item sheet's own exercise and dose.
   */
  data class Technique(
    val block: Int,
    val item: Int,
    val content: TechniqueContent,
    val returnTo: RunSheet? = null,
    val draft: ItemEditState? = null,
  ) : RunSheet
}
