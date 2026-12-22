package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.catalog.localizedNames
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.lockedBlocks
import com.nullnumber1.aifit.core.ui.technique.techniqueContentFor
import com.nullnumber1.aifit.core.ui.technique.techniqueOf
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.ItemEditReducer
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.TimerEditReducer
import com.nullnumber1.aifit.features.workout.edit.TimerEditState
import com.nullnumber1.aifit.features.workout.model.PlanEditor
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import com.nullnumber1.aifit.features.workout.preview.toReworkError
import com.nullnumber1.aifit.features.workout.preview.vm.itemEditDraft
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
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
  private var reworkJob: Job? = null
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
            modelDownloadDialog = dictationState.modelDownloadDialog,
          )
        }
      }
      .stateIn(scope = scope, started = SharingStarted.Eagerly, initialValue = null)

  init {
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
   * another action is never overwritten by this hint.
   */
  private suspend fun publishTechnique(block: Int, item: Int) {
    val source =
      record()?.plan?.blocks?.getOrNull(block)?.items?.getOrNull(item)?.takeIf {
        sheets.value == null
      } ?: return
    val content = catalog.techniqueOf(source) ?: return
    sheets.update { open -> open ?: RunSheet.Technique(block, item, content) }
  }

  /**
   * Closes the current nested sheet, returning from a technique to the sheet it was opened from.
   */
  private fun dismissSheet() {
    sheets.update { open -> (open as? RunSheet.Technique)?.returnTo }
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
        scope.launch { openAdjustPicker(event.block, null, null) }
      }
      RunAdjustEvent.OpenPickerFromItem -> {
        val source = sheets.value as? RunSheet.ItemEdit ?: return
        scope.launch { openAdjustPicker(source.block, source.draft, source.item) }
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
      val info = source.exerciseId?.let { exerciseInfo(it) }
      // A proposed exercise has no catalog id, so its own name is the one the sheet shows.
      val name = info?.first ?: source.newExercise?.name.orEmpty()
      sheets.value = RunSheet.ItemEdit(block, item, itemEditDraft(source, name, info?.second))
    }
  }

  private fun openAdjustTimer(block: Int) {
    scope.launch {
      val record = record() ?: return@launch
      if (!editor.canEdit(record, block)) return@launch
      val source = record.plan.blocks[block]
      sheets.value = RunSheet.TimerEdit(block, TimerEditState(source.format, source.timer))
    }
  }

  private suspend fun openAdjustPicker(block: Int, draft: ItemEditState?, item: Int?) {
    val record = record() ?: return
    if (draft == null && !editor.canRestructure(record, block)) return
    sheets.value =
      RunSheet.ExercisePicker(
        block,
        item,
        draft,
        catalog.observeAll().first().map { ExerciseOption(it.id.value, it.name, it.pattern) },
      )
  }

  private fun selectExercise(option: ExerciseOption) {
    val open = sheets.value as? RunSheet.ExercisePicker ?: return
    if (open.draft == null) {
      val source = openSheet() ?: return
      scope.launch {
        writeFrom(source) { editor.addItem(workoutId, it, open.block, option.id) }
      }
    } else {
      sheets.value =
        RunSheet.ItemEdit(
          open.block,
          checkNotNull(open.item),
          ItemEditReducer.reduce(open.draft, ItemEditEvent.Exercise(option)),
        )
    }
  }

  private fun saveAdjustItem(block: Int, item: Int, value: Item) {
    val source = openItemSheet(block, item) ?: return
    scope.launch {
      writeFrom(source) { editor.saveItem(workoutId, it, block, item, value) }
    }
  }

  private fun deleteAdjustItem(block: Int, item: Int) {
    val source = openItemSheet(block, item) ?: return
    scope.launch {
      writeFrom(source) { editor.deleteItem(workoutId, it, block, item) }
    }
  }

  private fun saveAdjustTimer(block: Int, timerSpec: TimerSpec) {
    val open = sheets.value as? RunSheet.TimerEdit
    val source = openSheet().takeIf { open?.block == block } ?: return
    scope.launch {
      var previous: TimerSpec? = null
      val stored =
        writeFrom(source) { record ->
          previous = record.plan.blocks.getOrNull(block)?.timer
          editor.saveTimer(workoutId, record, block, timerSpec)
        }
      if (stored && currentBlock() == block && previous != timerSpec) {
        onTimerChanged(block, timerSpec)
      }
    }
  }

  private fun openItemSheet(block: Int, item: Int): OpenSheet? {
    val open = sheets.value as? RunSheet.ItemEdit
    return if (open?.block == block && open.item == item) openSheet() else null
  }

  /** Name and pattern from the same catalog lookup; an unknown id keeps the id and no pattern. */
  private suspend fun exerciseInfo(id: String): Pair<String, MovementPattern?> =
    catalog.observeAll().first().firstOrNull { it.id.value == id }?.let { it.name to it.pattern }
      ?: (id to null)

  /**
   * One write of the sheet the user tapped in. The record is read and the sheet is checked under
   * the lock: a tap that waited for another write must not apply its draft to the new plan or write
   * from a sheet that was closed (a second delete would remove a different item). The sheet closes
   * in the same critical section, unless the user has already opened another one. A failed write
   * leaves the sheet with its draft.
   */
  private suspend fun writeFrom(
    source: OpenSheet,
    action: suspend (WorkoutRecord) -> Boolean,
  ): Boolean = writes.withLock {
    try {
      val record = record()
      val stored = record != null && openSheet() == source && action(record)
      if (stored) close(source)
      stored
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      false
    }
  }

  /** A technique opened over the written sheet stays, but no longer returns to it. */
  private fun close(source: OpenSheet) {
    sheets.update { open ->
      when {
        open.identity(openings) != source -> open
        open is RunSheet.Technique -> open.copy(returnTo = null)
        else -> null
      }
    }
  }

  private fun openSheet(): OpenSheet? = sheets.value.identity(openings)
}

/** The sheet that writes, whatever its draft holds now; [opening] tells a reopened one apart. */
private data class OpenSheet(val kind: Kind, val block: Int, val item: Int?, val opening: Int) {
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
    is RunSheet.ItemEdit -> OpenSheet(OpenSheet.Kind.Item, block, item, opening)
    is RunSheet.TimerEdit -> OpenSheet(OpenSheet.Kind.Timer, block, null, opening)
    is RunSheet.ExercisePicker ->
      OpenSheet(
        if (draft == null) OpenSheet.Kind.Picker else OpenSheet.Kind.Item,
        block,
        item,
        opening,
      )
    is RunSheet.Technique -> returnTo.identity(opening)
  }
