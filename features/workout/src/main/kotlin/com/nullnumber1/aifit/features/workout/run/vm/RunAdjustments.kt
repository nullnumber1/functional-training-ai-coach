package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.TimerEditEvent
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.preview.ReworkErrorKind

/**
 * Draft of the in-workout Adjust sheet (F6). Blocks are the ones with no recorded fact, so both the
 * feedback rework and manual edits may change them; the current block position is untouched.
 */
data class RunAdjustments(
  val blocks: List<BlockUi> = emptyList(),
  val feedback: String = "",
  val reworking: Boolean = false,
  val error: ReworkErrorKind? = null,
  /** Null when the host did not supply a dictation engine: the feedback field has no microphone. */
  val dictationButton: DictationButtonState? = null,
  val modelDownloadMb: Pair<Int, Int>? = null,
  val modelDownloadDialog: Boolean = false,
)

/**
 * Every action routed to the run ViewModel: the Adjust sheet owns drafts, writes and plan
 * replacement, and the header menu adds the two lifecycle actions (#372).
 */
sealed interface RunAdjustEvent {
  /** Dictation controls of the feedback field (F11). */
  sealed interface Dictation : RunAdjustEvent {
    data object Toggle : Dictation

    data object PermissionDenied : Dictation

    data object PermissionDeniedPermanently : Dictation

    data object Download : Dictation

    data object DismissDownload : Dictation
  }

  /** Starts the current item's planned rest without writing a fact (F8). */
  data object Rest : RunAdjustEvent

  data object Open : RunAdjustEvent

  /** F12 hint of the current exercise; routed here like the other run sheets. */
  data object OpenTechnique : RunAdjustEvent

  /** Any position row opens the technique of that item, not only the current one. */
  data class OpenTechniqueItem(val block: Int, val item: Int) : RunAdjustEvent

  data class FeedbackChange(val text: String) : RunAdjustEvent

  data object Rework : RunAdjustEvent

  data class OpenItem(val block: Int, val item: Int) : RunAdjustEvent

  data class OpenTimer(val block: Int) : RunAdjustEvent

  data class OpenPicker(val block: Int) : RunAdjustEvent

  data object OpenPickerFromItem : RunAdjustEvent

  /** Technique of the exercise in the item draft, without discarding that draft. */
  data object OpenTechniqueFromItem : RunAdjustEvent

  /** Technique of one picker row, without discarding the picker or its query. */
  data class OpenTechniqueFromOption(val option: ExerciseOption) : RunAdjustEvent

  data class Query(val text: String) : RunAdjustEvent

  data class PickExercise(val option: ExerciseOption) : RunAdjustEvent

  data class ItemEdit(val event: ItemEditEvent) : RunAdjustEvent

  data class TimerEdit(val event: TimerEditEvent) : RunAdjustEvent

  data class SaveItem(val block: Int, val item: Int, val value: Item) : RunAdjustEvent

  data class DeleteItem(val block: Int, val item: Int) : RunAdjustEvent

  data class SaveTimer(val block: Int, val timer: TimerSpec) : RunAdjustEvent

  /** Closes the Adjust sheet and any nested editor. */
  data object Dismiss : RunAdjustEvent

  /** Closes only the current logging or nested sheet and returns to Adjust if it is open. */
  data object DismissSheet : RunAdjustEvent

  /** Header menu: reopen the workout at block 0 without its logged facts. */
  data object Restart : RunAdjustEvent

  /** Header menu: cancel the workout and leave the run. */
  data object CancelWorkout : RunAdjustEvent
}
