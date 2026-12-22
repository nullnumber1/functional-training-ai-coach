package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.catalog.localizedNames
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.lockedBlocks
import com.nullnumber1.aifit.core.ui.technique.techniqueContentFor
import com.nullnumber1.aifit.core.ui.technique.techniqueOf
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.ItemEditReducer
import com.nullnumber1.aifit.features.workout.edit.TimerEditReducer
import com.nullnumber1.aifit.features.workout.edit.TimerEditState
import com.nullnumber1.aifit.features.workout.edit.exerciseInfo
import com.nullnumber1.aifit.features.workout.edit.pickerOptions
import com.nullnumber1.aifit.features.workout.model.PlanEditor
import com.nullnumber1.aifit.features.workout.model.PlanPosition
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import com.nullnumber1.aifit.features.workout.model.locate
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.preview.toReworkError
import com.nullnumber1.aifit.features.workout.preview.vm.itemEditDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Adjust sheet flow of the run screen (F6): feedback rework, manual edits of unfinished blocks and
 * the nested item, timer and exercise-picker sheets, plus the F12 hints routed through the same
 * events. The ViewModel only forwards [RunAdjustEvent]s and publishes [state]; all drafts and
 * writes live here, like F11 in [RunDictationController]. The shared [writes] mutex serializes
 * every write with the run's own fact writes; see [writeFrom] for what happens under it.
 */
internal class RunAdjustController(
  private val scope: CoroutineScope,
  private val editor: PlanEditor,
  private val reworker: WorkoutReworker,
  private val workoutId: String,
  private val record: suspend () -> WorkoutRecord?,
  private val records: Flow<WorkoutRecord?>,
  private val catalog: CatalogRepository,
  private val sheets: MutableStateFlow<RunSheet?>,
  private val dictation: RunDictationController,
  private val writes: Mutex,
  private val currentBlock: () -> Int?,
  /** Applied only when the edit changes the spec of a currently running block (#543). */
  private val onTimerChanged: (Int, TimerSpec) -> Unit,
) {
  private val adjustOpen = MutableStateFlow(false)
  private val adjustDraft = MutableStateFlow(RunAdjustments())
  private val messages = Channel<PreviewMessage>(Channel.BUFFERED)
  /** Tells the user that a sheet was closed without a write, because the plan changed under it. */
  val messageEvents: Flow<PreviewMessage> = messages.receiveAsFlow()
  private var reworkJob: Job? = null
  /** The plan as last read, so a dismissal can check its draft without waiting for a read. */
  private var currentPlan: WorkoutPlan? = null
  /** Counts the sheets opened from Adjust, so a reopened sheet differs from the closed one. */
  private var openings = 0

  /** Open Adjust sheet with the currently editable blocks; null when it is closed. */
  val state: StateFlow<RunAdjustments?> =
    combine(
        // A read failure is shown by [WorkoutRunViewModel.state]; the sheet just stays closed.
        records,
        catalog.observeAll().combine(catalog.observeTexts()) { exercises, texts ->
          exercises to texts
        },
        adjustOpen,
        adjustDraft,
        dictation.state,
      ) { current, catalogData, open, draft, dictationState ->
        if (!open || current == null) {
          null
        } else {
          val (exercises, texts) = catalogData
          val (names, englishNames) = localizedNames(exercises, texts)
          draft.copy(
            blocks =
              PlanUiMapper.map(
                  current.plan,
                  names,
                  current.completedBlocks,
                  current.lockedBlocks(),
                  englishNames,
                )
                .filter { !it.completed && !it.locked },
            dictationButton = dictationState.button,
            modelDownloadMb = dictationState.modelDownloadMb,
            modelWaiting = dictationState.modelWaiting,
            modelDownloadDialog = dictationState.modelDownloadDialog,
          )
        }
      }
      .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = null)

  init {
    scope.launch {
      records.collect { record ->
        currentPlan = record?.plan
        sheets.update { open -> (open as? RunSheet.Technique)?.follow(currentPlan) ?: open }
      }
    }
    // Dictated text follows the same append rule as a typed edit (F6, F11).
    scope.launch {
      dictation.recognizedText.collect { recognized ->
        adjustDraft.update { draft ->
          val existing = draft.feedback
          draft.copy(
            feedback = if (existing.isBlank()) recognized else "${existing.trimEnd()} $recognized",
            error = null,
          )
        }
      }
    }
  }

  /** One event entry point for the Adjust sheet; writes go through [editor] or [reworker]. */
  fun onEvent(event: RunAdjustEvent) {
    when (event) {
      RunAdjustEvent.Open -> openAdjust()
      is RunAdjustEvent.OpenTechniqueItem ->
        scope.launch { publishTechnique(event.block, event.item) }
      RunAdjustEvent.OpenTechniqueFromItem -> scope.launch { openTechniqueFromItem() }
      is RunAdjustEvent.OpenTechniqueFromOption ->
        scope.launch { openTechniqueFromOption(event.option) }
      is RunAdjustEvent.FeedbackChange ->
        adjustDraft.update { it.copy(feedback = event.text, error = null) }
      RunAdjustEvent.Rework -> rework()
      is RunAdjustEvent.Dictation -> dictation.onEvent(event)
      is RunAdjustEvent.OpenItem -> {
        openings++
        openAdjustItem(event.block, event.item)
      }
      is RunAdjustEvent.OpenTimer -> {
        openings++
        openAdjustTimer(event.block)
      }
      RunAdjustEvent.Dismiss -> {
        // Closing Adjust also drops a rework still waiting on the network: its answer must not
        // rewrite the plan or close a sheet opened in the meantime (#543).
        reworkJob?.cancel()
        reworkJob = null
        dictation.cancel()
        adjustOpen.value = false
        sheets.value = null
      }
      RunAdjustEvent.DismissSheet -> dismissSheet()
      else -> onSheetEvent(event)
    }
  }

  private fun openAdjust() {
    adjustOpen.value = true
    sheets.value = null
  }

  /**
   * Publishes the technique of one position; the block position and the timer are left alone. One
   * catalog read, then an atomic publish only if no sheet opened meanwhile, so a sheet opened by
   * another action is never overwritten by this hint. The plan may change during the catalog read,
   * so the position is looked up in the latest one.
   */
  private suspend fun publishTechnique(block: Int, item: Int) {
    val plan = record()?.plan
    val source =
      plan?.blocks?.getOrNull(block)?.items?.getOrNull(item)?.takeIf { sheets.value == null }
        ?: return
    val content = catalog.techniqueOf(source) ?: return
    val technique = RunSheet.Technique(block, item, content, plan = plan)
    sheets.update { open -> open ?: technique.follow(currentPlan) }
  }

  /**
   * Closes the current nested sheet, returning from a technique or from a picker to the sheet it
   * was opened from.
   */
  private fun dismissSheet() {
    sheets.update { open ->
      when (open) {
        is RunSheet.Technique -> open.returnTo
        is RunSheet.ExercisePicker -> open.editorBelow()
        else -> null
      }
    }
  }

  /** The editor with the draft of this picker, unless its exercise left the plan (#685). */
  private fun RunSheet.ExercisePicker.editorBelow(): RunSheet.ItemEdit? {
    val stored = currentPlan
    val gone = stored != null && identity(openings)?.locateIn(stored) == null
    return if (item == null || draft == null || gone) null
    else RunSheet.ItemEdit(block, item, draft, plan)
  }

  /** Technique of the item draft's exercise; the draft stays in [RunSheet.Technique.returnTo]. */
  private suspend fun openTechniqueFromItem() {
    val source = sheets.value as? RunSheet.ItemEdit ?: return
    val content =
      catalog.techniqueContentFor(source.draft.exerciseId, source.draft.exerciseName) ?: return
    sheets.update { current ->
      if (current == source) {
        RunSheet.Technique(
          source.block,
          source.item,
          content,
          returnTo = source,
          draft = source.draft,
        )
      } else {
        current
      }
    }
  }

  /**
   * Technique of one picker row; the picker and its query stay in [RunSheet.Technique.returnTo].
   */
  private suspend fun openTechniqueFromOption(option: ExerciseOption) {
    val source = sheets.value as? RunSheet.ExercisePicker ?: return
    val content = catalog.techniqueContentFor(option.id, option.name) ?: return
    sheets.update { current ->
      if (current == source) {
        RunSheet.Technique(source.block, source.item ?: -1, content, returnTo = source)
      } else {
        current
      }
    }
  }

  /** Opening and navigating the nested picker; drafts stay here across recomposition. */
  private fun onSheetEvent(event: RunAdjustEvent) {
    when (event) {
      is RunAdjustEvent.OpenPicker -> {
        openings++
        scope.launch { openAdjustPicker(event.block) }
      }
      RunAdjustEvent.OpenPickerFromItem -> {
        val source = openSheet() ?: return
        scope.launch { openPickerFromItem(source) }
      }
      is RunAdjustEvent.Query ->
        sheets.update { current ->
          (current as? RunSheet.ExercisePicker)?.copy(query = event.text) ?: current
        }
      is RunAdjustEvent.PickExercise -> selectExercise(event.option)
      else -> onSheetWrite(event)
    }
  }

  /** Draft updates and writes of an open item or timer sheet. */
  private fun onSheetWrite(event: RunAdjustEvent) {
    when (event) {
      is RunAdjustEvent.ItemEdit ->
        sheets.update { current ->
          val open = current as? RunSheet.ItemEdit ?: return@update current
          open.copy(draft = ItemEditReducer.reduce(open.draft, event.event))
        }
      is RunAdjustEvent.TimerEdit ->
        sheets.update { current ->
          val open = current as? RunSheet.TimerEdit ?: return@update current
          open.copy(draft = TimerEditReducer.reduce(open.draft, event.event))
        }
      is RunAdjustEvent.SaveItem -> saveAdjustItem(event.block, event.item, event.value)
      is RunAdjustEvent.DeleteItem -> deleteAdjustItem(event.block, event.item)
      is RunAdjustEvent.SaveTimer -> saveAdjustTimer(event.block, event.timer)
      else -> Unit
    }
  }

  /**
   * One feedback line rewrites the unlocked blocks; the plan arrives through the record flow and
   * the current block position is deliberately left alone (F6, D19). Dismissing Adjust cancels the
   * pending call, and its answer never closes a result or set sheet opened meanwhile (#543).
   */
  private fun rework() {
    if (reworkJob?.isActive == true) return
    reworkJob = scope.launch {
      val draft = adjustDraft.value
      if (draft.reworking || draft.feedback.isBlank()) return@launch
      // A rework replaces the feedback field, so a recording for it must not survive (F6, F11).
      dictation.onReworkingChanged(true)
      adjustDraft.update { it.copy(reworking = true, error = null) }
      try {
        val previousTimer = currentTimerSpec()
        val outcome =
          try {
            reworker.rework(workoutId, draft.feedback)
          } catch (cancellation: CancellationException) {
            throw cancellation
          } catch (_: Exception) {
            ReworkOutcome.Failed(AiFailureKind.Server, emptyList())
          }
        if (outcome == ReworkOutcome.Reworked) {
          adjustOpen.value = false
          adjustDraft.value = RunAdjustments()
          restartChangedTimer(previousTimer)
        } else {
          adjustDraft.update { it.copy(reworking = false, error = outcome.toReworkError()) }
        }
      } finally {
        dictation.onReworkingChanged(false)
        adjustDraft.update { it.copy(reworking = false) }
      }
    }
  }

  /** Timer of the block currently shown, read from the latest plan after a write. */
  private suspend fun currentTimerSpec(): TimerSpec? =
    currentBlock()?.let { block -> record()?.plan?.blocks?.getOrNull(block)?.timer }

  /** Restarts the running timer only when a rewrite changed the spec of its block. */
  private suspend fun restartChangedTimer(previous: TimerSpec?) {
    val block = currentBlock()
    val updated = currentTimerSpec()
    if (block != null && updated != null && previous != updated) {
      onTimerChanged(block, updated)
    }
  }

  private fun openAdjustItem(block: Int, item: Int) {
    scope.launch {
      val record = record() ?: return@launch
      if (!editor.canEdit(record, block)) return@launch
      val source = record.plan.blocks[block].items.getOrNull(item) ?: return@launch
      val info = source.exerciseId?.let { catalog.exerciseInfo(it) }
      // A proposed exercise has no catalog id, so its own name is the one the sheet shows.
      val name = info?.first ?: source.newExercise?.name.orEmpty()
      sheets.value =
        RunSheet.ItemEdit(block, item, itemEditDraft(source, name, info?.second), record.plan)
    }
  }

  private fun openAdjustTimer(block: Int) {
    scope.launch {
      val record = record() ?: return@launch
      if (!editor.canEdit(record, block)) return@launch
      val source = record.plan.blocks[block]
      sheets.value =
        RunSheet.TimerEdit(block, TimerEditState(source.format, source.timer), record.plan)
    }
  }

  private suspend fun openAdjustPicker(block: Int) {
    val record = record() ?: return
    if (!editor.canRestructure(record, block)) return
    sheets.value = RunSheet.ExercisePicker(block, null, null, catalog.pickerOptions(), record.plan)
  }

  /**
   * The exercise choice replaces its own item sheet only: a sheet written or closed while the
   * catalog was read must not come back as a picker (#685).
   */
  private suspend fun openPickerFromItem(source: OpenSheet) {
    val options = catalog.pickerOptions()
    sheets.update { current ->
      if (current is RunSheet.ItemEdit && current.identity(openings) == source) {
        RunSheet.ExercisePicker(current.block, current.item, current.draft, options, current.plan)
      } else {
        current
      }
    }
  }

  private fun selectExercise(option: ExerciseOption) {
    val open = sheets.value as? RunSheet.ExercisePicker ?: return
    if (open.draft == null) {
      val source = openSheet() ?: return
      scope.launch {
        writeFrom(source) { record, at ->
          editor.addItem(workoutId, record, at.block, option.id)
        }
      }
    } else {
      sheets.value =
        RunSheet.ItemEdit(
          open.block,
          checkNotNull(open.item),
          ItemEditReducer.reduce(open.draft, ItemEditEvent.Exercise(option)),
          open.plan,
        )
    }
  }

  private fun saveAdjustItem(block: Int, item: Int, value: Item) {
    val source = openItemSheet(block, item) ?: return
    scope.launch {
      writeFrom(source) { record, at ->
        editor.saveItem(workoutId, record, at.block, checkNotNull(at.item), value)
      }
    }
  }

  private fun deleteAdjustItem(block: Int, item: Int) {
    val source = openItemSheet(block, item) ?: return
    scope.launch {
      writeFrom(source) { record, at ->
        editor.deleteItem(workoutId, record, at.block, checkNotNull(at.item))
      }
    }
  }

  private fun saveAdjustTimer(block: Int, timerSpec: TimerSpec) {
    val open = sheets.value as? RunSheet.TimerEdit
    val source = openSheet().takeIf { open?.block == block } ?: return
    scope.launch {
      var target = block
      val stored =
        writeFrom(source) { record, at ->
          target = at.block
          editor.saveTimer(workoutId, record, at.block, timerSpec)
        }
      // The write is accepted only while the block still has the timer the sheet was opened with.
      val previous = source.plan.blocks[block].timer
      if (stored && currentBlock() == target && previous != timerSpec) {
        onTimerChanged(target, timerSpec)
      }
    }
  }

  private fun openItemSheet(block: Int, item: Int): OpenSheet? {
    val open = sheets.value as? RunSheet.ItemEdit
    return if (open?.block == block && open.item == item) openSheet() else null
  }

  /**
   * One write of the sheet the user tapped in. The record is read and the sheet is checked under
   * the lock: a tap that waited for another write must not apply its draft to the new plan or write
   * from a sheet that was closed (a second delete would remove a different item). The sheet closes
   * in the same critical section, unless the user has already opened another one. A failed write
   * leaves the sheet with its draft.
   *
   * [action] gets the place of the sheet's block or exercise in the stored plan, which may differ
   * from the one the sheet was opened from. When it is gone or changed, nothing is written: the
   * sheet closes with a message, so its draft never lands on another exercise (#685).
   */
  private suspend fun writeFrom(
    source: OpenSheet,
    action: suspend (WorkoutRecord, PlanPosition) -> Boolean,
  ): Boolean = writes.withLock {
    try {
      val record = record()
      val target = record?.let { source.locateIn(it.plan) }
      when {
        record == null || openSheet() != source -> false
        target == null -> {
          close(source)
          messages.trySend(PreviewMessage.EditRejected)
          false
        }
        else -> action(record, target).also { stored -> if (stored) close(source) }
      }
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      false
    }
  }

  /**
   * A technique opened over the written sheet stays, but no longer returns to it. Its place in the
   * plan may now hold another exercise and a picker row never had one, so it gives up the item: it
   * shows its own draft or nothing, never a dose or a note of the plan.
   */
  private fun close(source: OpenSheet) {
    sheets.update { open ->
      when {
        open.identity(openings) != source -> open
        open is RunSheet.Technique -> open.copy(returnTo = null, item = -1)
        else -> null
      }
    }
  }

  private fun openSheet(): OpenSheet? = sheets.value.identity(openings)
}

/**
 * Keeps the technique of a plan row on its exercise in the [stored] plan, so the sheet never shows
 * the dose or the note of the exercise that moved into its place. A changed dose keeps the place.
 */
private fun RunSheet.Technique.follow(stored: WorkoutPlan?): RunSheet.Technique {
  if (plan == null || stored == null || plan == stored) return this
  val position = PlanPosition(block, item)
  val place = stored.locate(plan, position) ?: position.takeIf { stored.hasSameExercise(plan, it) }
  return if (place == null) copy(item = -1, plan = null)
  else copy(block = place.block, item = place.item ?: -1, plan = stored)
}

/** Whether this plan lost no block and no exercise and has the same exercise at [position]. */
private fun WorkoutPlan.hasSameExercise(before: WorkoutPlan, position: PlanPosition): Boolean {
  val index = position.item ?: return false
  val old = before.blocks.getOrNull(position.block)?.items.orEmpty()
  val new = blocks.getOrNull(position.block)?.items.orEmpty()
  val sameSize = blocks.size == before.blocks.size && new.size == old.size
  return sameSize && index in old.indices && new[index].isSameExerciseAs(old[index])
}

private fun Item.isSameExerciseAs(other: Item): Boolean =
  exerciseId == other.exerciseId && newExercise?.name == other.newExercise?.name

/** The sheet that writes, whatever its draft holds now; [opening] tells a reopened one apart. */
private data class OpenSheet(
  val kind: Kind,
  val block: Int,
  val item: Int?,
  val plan: WorkoutPlan,
  val opening: Int,
) {
  /** A changed timer is another one, like a changed exercise: the draft was made from the old. */
  fun locateIn(stored: WorkoutPlan): PlanPosition? =
    stored.locate(plan, PlanPosition(block, item))?.takeIf {
      kind != Kind.Timer || stored.blocks[it.block].timer == plan.blocks[block].timer
    }

  enum class Kind {
    Item,
    Timer,
    Picker,
  }
}

/** A technique or an exercise choice opened from an item sheet still belongs to that sheet. */
private fun RunSheet?.identity(opening: Int): OpenSheet? =
  when (this) {
    null -> null
    is RunSheet.ItemEdit -> OpenSheet(OpenSheet.Kind.Item, block, item, plan, opening)
    is RunSheet.TimerEdit -> OpenSheet(OpenSheet.Kind.Timer, block, null, plan, opening)
    is RunSheet.ExercisePicker ->
      OpenSheet(
        if (draft == null) OpenSheet.Kind.Picker else OpenSheet.Kind.Item,
        block,
        item,
        plan,
        opening,
      )
    is RunSheet.Technique -> returnTo.identity(opening)
  }
