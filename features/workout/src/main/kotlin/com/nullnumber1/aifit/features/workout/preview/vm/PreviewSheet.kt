package com.nullnumber1.aifit.features.workout.preview.vm

import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.TimerEditEvent
import com.nullnumber1.aifit.features.workout.edit.TimerEditState

/**
 * Transient state of the sheet opened from the preview (F5, F6). The ViewModel owns it so a config
 * change does not lose a draft; the Route only renders it.
 */
sealed interface PreviewSheet {
  data class ItemEdit(val block: Int, val item: Int, val draft: ItemEditState) : PreviewSheet

  /**
   * Technique of one exercise. A plan row leaves [returnTo] null and Edit returns to the item sheet
   * of the same position; a draft or a picker row keeps that sheet in [returnTo] so dismissing the
   * technique returns to the same draft and query. [draft] is set only when the technique was
   * opened from the item sheet, whose exercise and dose the sheet then shows.
   */
  data class Technique(
    val block: Int,
    val item: Int,
    val content: TechniqueContent,
    val returnTo: PreviewSheet? = null,
    val draft: ItemEditState? = null,
  ) : PreviewSheet

  /** @param original the timer of the plan that the draft was made for. */
  data class TimerEdit(
    val block: Int,
    val draft: TimerEditState,
    val original: TimerSpec = draft.timer,
  ) : PreviewSheet

  /**
   * @param item the item whose draft receives the choice, or null when adding a new position.
   * @param draft the item sheet to return to after replacing an exercise.
   */
  data class ExercisePicker(
    val block: Int,
    val item: Int?,
    val draft: ItemEditState?,
    val options: List<ExerciseOption>,
    val query: String = "",
  ) : PreviewSheet
}

/** User actions on the preview; the ViewModel turns them into drafts, edits or dictation. */
sealed interface PreviewSheetEvent {
  /** Dictation controls of the feedback field (F11). */
  sealed interface Dictation : PreviewSheetEvent {
    data object Toggle : Dictation

    data object PermissionDenied : Dictation

    data object PermissionDeniedPermanently : Dictation

    data object Download : Dictation

    data object DismissDownload : Dictation
  }

  data class OpenItem(val block: Int, val item: Int) : PreviewSheetEvent

  /** Any plan row opens the technique sheet, even without catalog content. */
  data class OpenTechnique(val block: Int, val item: Int) : PreviewSheetEvent

  data class OpenTimer(val block: Int) : PreviewSheetEvent

  /**
   * Opening the picker from the preview adds a new position; from an item sheet it replaces one.
   */
  data class OpenPicker(val block: Int) : PreviewSheetEvent

  data object OpenPickerFromItem : PreviewSheetEvent

  /** Technique of the exercise in the item draft, without discarding that draft. */
  data object OpenTechniqueFromItem : PreviewSheetEvent

  /** Technique of one picker row, without discarding the picker or its query. */
  data class OpenTechniqueFromOption(val option: ExerciseOption) : PreviewSheetEvent

  data class Query(val text: String) : PreviewSheetEvent

  data class PickExercise(val option: ExerciseOption) : PreviewSheetEvent

  data class ItemEdit(val event: ItemEditEvent) : PreviewSheetEvent

  data class TimerEdit(val event: TimerEditEvent) : PreviewSheetEvent

  /** Stops the in-flight rework from the feedback strip, keeping the typed feedback. */
  data object CancelRework : PreviewSheetEvent

  data object Dismiss : PreviewSheetEvent
}

/** Builds the sheet draft from a stored item; the catalog pattern selects its editable fields. */
internal fun itemEditDraft(item: Item, name: String, pattern: MovementPattern?): ItemEditState =
  ItemEditState(
    exerciseId = item.exerciseId,
    exerciseName = name,
    pattern = pattern,
    sets = item.sets,
    reps = item.reps,
    kg = item.load?.kg,
    calories = item.calories,
    distanceM = item.distanceM,
    timeSec = item.timeSec,
    restSec = item.restSec,
    original = item,
  )
