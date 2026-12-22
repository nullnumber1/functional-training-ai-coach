package com.nullnumber1.aifit.features.workout.preview.vm

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.core.ui.technique.techniqueContentFor
import com.nullnumber1.aifit.core.ui.technique.techniqueOf
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.TimerEditState
import com.nullnumber1.aifit.features.workout.edit.exerciseInfo
import com.nullnumber1.aifit.features.workout.edit.pickerOptions
import com.nullnumber1.aifit.features.workout.model.PlanEditor
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.ExercisePicker
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.ItemEdit
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.Technique
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.TimerEdit
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Builds the sheets of the preview from the stored plan and the catalog, and turns the open one
 * into the text kept in saved state and back. A sheet that the plan does not allow is null.
 */
internal class PreviewSheetStore(
  private val catalog: CatalogRepository,
  private val editor: PlanEditor,
) {
  suspend fun itemSheet(record: WorkoutRecord, block: Int, item: Int): ItemEdit? {
    val source = record.plan.blocks.getOrNull(block)?.items?.getOrNull(item)
    if (source == null || !canEdit(record, block)) return null
    val info = source.exerciseId?.let { catalog.exerciseInfo(it) }
    // A proposed exercise has no catalog id, so its own name is the one the sheet shows.
    val name = info?.first ?: source.newExercise?.name.orEmpty()
    return ItemEdit(block, item, itemEditDraft(source, name, info?.second))
  }

  fun timerSheet(record: WorkoutRecord, block: Int): TimerEdit? =
    record.plan.blocks
      .getOrNull(block)
      ?.takeIf { canEdit(record, block) }
      ?.let { TimerEdit(block, TimerEditState(it.format, it.timer), original = it.timer) }

  /** The exercise choice of a new position. */
  suspend fun pickerSheet(record: WorkoutRecord, block: Int): ExercisePicker? =
    if (record.status != WorkoutStatus.InProgress && editor.canRestructure(record, block)) {
      ExercisePicker(block, item = null, draft = null, catalog.pickerOptions())
    } else {
      null
    }

  /**
   * Every plan row opens a sheet, including a NewExercise or an id with no catalog entry. The name
   * and the steps come from `techniqueContent`, the single localization point (F12). A failed
   * catalog read leaves the sheet closed, as in the run screen.
   */
  suspend fun techniqueSheet(record: WorkoutRecord, block: Int, item: Int): Technique? =
    record.plan.blocks
      .getOrNull(block)
      ?.items
      ?.getOrNull(item)
      ?.let { catalog.techniqueOf(it) }
      ?.let { Technique(block, item, it) }

  /** Technique of the draft's exercise; the draft stays in [Technique.returnTo] until dismissal. */
  suspend fun techniqueOver(sheet: ItemEdit): Technique? =
    catalog.techniqueContentFor(sheet.draft.exerciseId, sheet.draft.exerciseName)?.let {
      Technique(sheet.block, sheet.item, it, returnTo = sheet, draft = sheet.draft)
    }

  /**
   * The saved text is the kind of the sheet and its position, then the entered values as JSON. The
   * values carry the item or the timer they were made for, so [restore] can tell whether they still
   * belong to the plan. A technique of a picker row is saved as the picker under it.
   */
  fun encode(sheet: PreviewSheet?, plan: WorkoutPlan?): String? =
    when (sheet) {
      null -> null
      is ItemEdit -> "$ITEM:${sheet.block}:${sheet.item}" + json(plan, sheet.block, sheet.draft)
      is TimerEdit ->
        "$TIMER:${sheet.block}" +
          SavedValues(
              timer = SavedTimer(sheet.original, sheet.draft.format, sheet.draft.timer),
              blocks = plan?.blocks?.size ?: 0,
            )
            .toJson()
      is ExercisePicker ->
        "$PICKER:${sheet.block}:${sheet.item ?: -1}" +
          json(plan, sheet.block, sheet.draft, sheet.query.limitFreeText())
      is Technique ->
        when (val under = sheet.returnTo) {
          is ExercisePicker -> encode(under, plan)
          else ->
            "$TECHNIQUE:${sheet.block}:${sheet.item}" +
              sheet.draft?.let { json(plan, sheet.block, it) }.orEmpty()
        }
    }

  private fun json(
    plan: WorkoutPlan?,
    block: Int,
    draft: ItemEditState?,
    query: String = "",
  ): String =
    SavedValues(
        item = draft?.toSaved(),
        query = query,
        blocks = plan?.blocks?.size ?: 0,
        items = plan?.blocks?.getOrNull(block)?.items?.size ?: 0,
      )
      .toJson()

  /**
   * The saved sheet over the current plan. Values that are missing, damaged or made for another
   * item or timer are replaced by those of the plan. Null when the plan has no such position any
   * more, or when it lost an exercise or a block and another one has moved to the position.
   */
  suspend fun restore(encoded: String, record: WorkoutRecord): PreviewSheet? {
    val saved = savedValues(encoded)
    val parts = encoded.substringBefore(JSON_START).split(':')
    val block = parts.getOrNull(1)?.toIntOrNull() ?: return null
    val item = parts.getOrNull(2)?.toIntOrNull()
    return when (parts[0]) {
      ITEM -> item?.let { restoreItem(record, block, it, saved) }
      TIMER -> restoreTimer(record, block, saved)
      PICKER -> restorePicker(record, block, item, saved)
      TECHNIQUE -> item?.let { restoreTechnique(record, block, it, saved) }
      else -> null
    }
  }

  private suspend fun restoreItem(
    record: WorkoutRecord,
    block: Int,
    item: Int,
    saved: SavedValues?,
  ): ItemEdit? {
    val planned = itemSheet(record, block, item)
    val values = saved?.item
    return when {
      planned == null || values == null -> planned
      values.original == planned.draft.original ->
        planned.copy(draft = restoreDraft(values, planned.draft))
      record.plan.isShorterThan(saved, block) -> null
      else -> planned
    }
  }

  /** The name follows the current language; the saved one serves an id the catalog lacks. */
  private suspend fun restoreDraft(saved: SavedItem, planned: ItemEditState): ItemEditState {
    val chosen =
      if (saved.exerciseId == null || saved.exerciseId == planned.exerciseId) {
        planned
      } else {
        val (name, pattern) = catalog.exerciseInfo(saved.exerciseId)
        planned.copy(
          exerciseId = saved.exerciseId,
          exerciseName = if (pattern == null) saved.exerciseName else name,
          pattern = pattern ?: saved.pattern,
        )
      }
    return chosen.copy(
      sets = saved.sets,
      reps = saved.reps,
      kg = saved.kg,
      calories = saved.calories,
      distanceM = saved.distanceM,
      timeSec = saved.timeSec,
      restSec = saved.restSec,
    )
  }

  /** Equal timers are common, so after a lost block nothing tells whose timer this one is. */
  private fun restoreTimer(record: WorkoutRecord, block: Int, saved: SavedValues?): TimerEdit? {
    val planned = timerSheet(record, block)
    val values = saved?.timer
    return when {
      planned == null || values == null -> planned
      record.plan.isShorterThan(saved, block) -> null
      values.original == planned.original && values.format == planned.draft.format ->
        planned.copy(draft = planned.draft.copy(timer = values.timer))
      else -> planned
    }
  }

  /** A picker from an item sheet replaces that item's exercise, so it needs the draft as well. */
  private suspend fun restorePicker(
    record: WorkoutRecord,
    block: Int,
    item: Int?,
    saved: SavedValues?,
  ): ExercisePicker? =
    if (item == null || item < 0) {
      pickerSheet(record, block)?.copy(query = saved?.query.orEmpty())
    } else {
      restoreItem(record, block, item, saved)?.let { sheet ->
        val sameItem = saved?.item?.original == sheet.draft.original
        ExercisePicker(
          block,
          item,
          sheet.draft,
          catalog.pickerOptions(),
          query = if (sameItem) saved.query else "",
        )
      }
    }

  private suspend fun restoreTechnique(
    record: WorkoutRecord,
    block: Int,
    item: Int,
    saved: SavedValues?,
  ): PreviewSheet? =
    if (saved?.item == null) {
      techniqueSheet(record, block, item)
    } else {
      restoreItem(record, block, item, saved)?.let { techniqueOver(it) ?: it }
    }

  private fun canEdit(record: WorkoutRecord, block: Int): Boolean =
    record.status != WorkoutStatus.InProgress && editor.canEdit(record, block)

  private companion object {
    const val ITEM = "ITEM"
    const val TIMER = "TIMER"
    const val PICKER = "PICKER"
    const val TECHNIQUE = "TECHNIQUE"
  }
}

/** True while the plan still has the very item or timer this sheet was opened for. */
internal fun PreviewSheet.isMadeFor(plan: WorkoutPlan): Boolean =
  when (this) {
    is ItemEdit -> plan.itemAt(block, item) == draft.original
    is TimerEdit ->
      plan.blocks.getOrNull(block)?.let { it.timer == original && it.format == draft.format } ==
        true
    is ExercisePicker -> item == null || plan.itemAt(block, item) == draft?.original
    is Technique -> true
  }

/**
 * The sheet that a dismissal of this one returns to: the sheet a technique was opened over, or the
 * editor a picker was opened from. A draft whose item left the [plan] has no editor any more.
 */
internal fun PreviewSheet.sheetBelow(plan: WorkoutPlan?): PreviewSheet? =
  when (this) {
    is Technique -> returnTo
    is ExercisePicker -> {
      val gone = plan != null && !isMadeFor(plan)
      if (item == null || draft == null || gone) null else ItemEdit(block, item, draft)
    }
    is ItemEdit,
    is TimerEdit -> null
  }

private fun WorkoutPlan.itemAt(block: Int, item: Int): Item? =
  blocks.getOrNull(block)?.items?.getOrNull(item)

private const val JSON_START = '{'

private val SheetJson = Json { ignoreUnknownKeys = true }

/** Entered values of the open sheet; [blocks] and [items] are the sizes of the plan they saw. */
@Serializable
private data class SavedValues(
  val item: SavedItem? = null,
  val timer: SavedTimer? = null,
  val query: String = "",
  val blocks: Int = 0,
  val items: Int = 0,
) {
  fun toJson(): String = SheetJson.encodeToString(this)
}

private fun WorkoutPlan.isShorterThan(saved: SavedValues?, block: Int): Boolean =
  saved != null && (blocks.size < saved.blocks || blocks[block].items.size < saved.items)

@Serializable
private data class SavedItem(
  val original: Item,
  val exerciseId: String?,
  val exerciseName: String,
  val pattern: MovementPattern?,
  val sets: Int?,
  val reps: Int?,
  val kg: Double?,
  val calories: Int?,
  val distanceM: Int?,
  val timeSec: Int?,
  val restSec: Int?,
)

@Serializable
private data class SavedTimer(
  val original: TimerSpec,
  val format: BlockFormat,
  val timer: TimerSpec,
)

private fun ItemEditState.toSaved() =
  SavedItem(
    original = original,
    exerciseId = exerciseId,
    exerciseName = exerciseName,
    pattern = pattern,
    sets = sets,
    reps = reps,
    kg = kg,
    calories = calories,
    distanceM = distanceM,
    timeSec = timeSec,
    restSec = restSec,
  )

/** Null for a state saved by an older version, which has no values, and for a damaged one. */
private fun savedValues(encoded: String): SavedValues? {
  val start = encoded.indexOf(JSON_START)
  return if (start < 0) {
    null
  } else {
    try {
      SheetJson.decodeFromString<SavedValues>(encoded.substring(start))
    } catch (_: IllegalArgumentException) {
      null
    }
  }
}
