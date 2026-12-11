package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.TimerEditState
import com.nullnumber1.aifit.features.workout.log.MetconResultState
import com.nullnumber1.aifit.features.workout.log.RunLogState
import com.nullnumber1.aifit.features.workout.log.SetEditState
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import com.nullnumber1.aifit.features.workout.technique.TechniqueContent

/** Bottom sheet open over the run screen; drafts live here so the Route stays stateless. */
sealed interface RunSheet {
  data class SetEdit(val row: SetRowUi, val draft: SetEditState) : RunSheet

  data class Metcon(val draft: MetconResultState) : RunSheet

  /** Long press on a run round: the draft keeps the raw distance and clock text. */
  data class RunEdit(val row: SetRowUi, val draft: RunLogState) : RunSheet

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

  /** F12 technique sheet of one position; opening it never touches the timer. */
  data class Technique(
    val block: Int,
    val item: Int,
    val content: TechniqueContent,
  ) : RunSheet
}
