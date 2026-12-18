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
 * writes live here, like F11 in [RunDictationController]. The record is read fresh for every write
 * and the shared [writes] mutex serializes it with the run's own fact writes.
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
  /**
   * Position the hero shows in a block of the given record: the same progress signal and manual
   * page as the hero itself (#439), so the technique button opens the exercise on screen.
   */
  private val heroItem: (WorkoutRecord, Int) -> Int?,
  /** Applied only when the edit changes the spec of a currently running block (#543). */
  private val onTimerChanged: (Int, TimerSpec) -> Unit,
) {
  private val adjustOpen = MutableStateFlow(false)
  private val adjustDraft = MutableStateFlow(RunAdjustments())
  private var reworkJob: Job? = null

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
      RunAdjustEvent.OpenTechnique -> openTechnique()
      is RunAdjustEvent.OpenTechniqueItem ->
        scope.launch { publishTechnique(event.block, event.item) }
      RunAdjustEvent.OpenTechniqueFromItem -> scope.launch { openTechniqueFromItem() }
      is RunAdjustEvent.OpenTechniqueFromOption ->
        scope.launch { openTechniqueFromOption(event.option) }
      is RunAdjustEvent.FeedbackChange ->
        adjustDraft.update { it.copy(feedback = event.text, error = null) }
      RunAdjustEvent.Rework -> rework()
      is RunAdjustEvent.Dictation -> dictation.onEvent(event)
      is RunAdjustEvent.OpenItem -> openAdjustItem(event.block, event.item)
      is RunAdjustEvent.OpenTimer -> openAdjustTimer(event.block)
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

  /** Opens the F12 technique hint of the current exercise from the hero's button. */
  private fun openTechnique() {
    scope.launch {
      if (sheets.value != null) return@launch
      val current = record() ?: return@launch
      val block = currentBlock() ?: return@launch
      if (current.plan.blocks.getOrNull(block) == null) return@launch
      publishTechnique(block, heroItem(current, block) ?: 0)
    }
  }

  /**
   * Publishes the technique of one position, the hero's or any tapped row; the block position and
   * the timer are left alone. One catalog read, then an atomic publish only if no sheet opened
   * meanwhile, so a sheet opened by another action is never overwritten by this hint.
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
      is RunAdjustEvent.OpenPicker -> scope.launch { openAdjustPicker(event.block, null, null) }
      RunAdjustEvent.OpenPickerFromItem -> {
        val source = sheets.value as? RunSheet.ItemEdit ?: return
        scope.launch { openAdjustPicker(source.block, source.draft, source.item) }
      }
      is RunAdjustEvent.Query ->
        sheets.update { current ->
          (current as? RunSheet.ExercisePicker)?.copy(query = event.text) ?: current
        }
      is RunAdjustEvent.PickExercise -> scope.launch { selectExercise(event.option) }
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

  private suspend fun selectExercise(option: ExerciseOption) {
    val source = sheets.value as? RunSheet.ExercisePicker ?: return
    if (source.draft == null) {
      val record = record() ?: return
      if (writeEdit { editor.addItem(workoutId, record, source.block, option.id) }) {
        sheets.value = null
      }
    } else {
      sheets.value =
        RunSheet.ItemEdit(
          source.block,
          checkNotNull(source.item),
          ItemEditReducer.reduce(source.draft, ItemEditEvent.Exercise(option)),
        )
    }
  }

  private fun saveAdjustItem(block: Int, item: Int, value: Item) {
    scope.launch {
      val open = sheets.value as? RunSheet.ItemEdit ?: return@launch
      if (open.block != block || open.item != item) return@launch
      val record = record() ?: return@launch
      if (writeEdit { editor.saveItem(workoutId, record, block, item, value) }) {
        sheets.value = null
      }
    }
  }

  private fun deleteAdjustItem(block: Int, item: Int) {
    scope.launch {
      val open = sheets.value as? RunSheet.ItemEdit ?: return@launch
      if (open.block != block || open.item != item) return@launch
      val record = record() ?: return@launch
      if (writeEdit { editor.deleteItem(workoutId, record, block, item) }) {
        sheets.value = null
      }
    }
  }

  private fun saveAdjustTimer(block: Int, timerSpec: TimerSpec) {
    scope.launch {
      val open = sheets.value as? RunSheet.TimerEdit ?: return@launch
      if (open.block != block) return@launch
      val record = record() ?: return@launch
      val previous = record.plan.blocks.getOrNull(block)?.timer
      if (writeEdit { editor.saveTimer(workoutId, record, block, timerSpec) }) {
        sheets.value = null
        if (currentBlock() == block && previous != null && previous != timerSpec) {
          onTimerChanged(block, timerSpec)
        }
      }
    }
  }

  /** Name and pattern from the same catalog lookup; an unknown id keeps the id and no pattern. */
  private suspend fun exerciseInfo(id: String): Pair<String, MovementPattern?> =
    catalog.observeAll().first().firstOrNull { it.id.value == id }?.let { it.name to it.pattern }
      ?: (id to null)

  /** Same write gate as the run screen, on the mutex it shares with its fact writes. */
  private suspend fun writeEdit(action: suspend () -> Boolean): Boolean = writes.withLock {
    try {
      action()
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      false
    }
  }
}
