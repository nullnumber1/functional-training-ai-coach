package com.nullnumber1.aifit.features.workout.preview.vm

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.catalog.localizedNames
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.history.lockedBlocks
import com.nullnumber1.aifit.core.model.limitFreeText
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.DictationView
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.technique.techniqueContentFor
import com.nullnumber1.aifit.core.ui.technique.techniqueOf
import com.nullnumber1.aifit.features.workout.edit.ExerciseOption
import com.nullnumber1.aifit.features.workout.edit.ItemEditEvent
import com.nullnumber1.aifit.features.workout.edit.ItemEditReducer
import com.nullnumber1.aifit.features.workout.edit.ItemEditState
import com.nullnumber1.aifit.features.workout.edit.TimerEditReducer
import com.nullnumber1.aifit.features.workout.edit.TimerEditState
import com.nullnumber1.aifit.features.workout.edit.exerciseInfo
import com.nullnumber1.aifit.features.workout.edit.pickerOptions
import com.nullnumber1.aifit.features.workout.model.PlanEditor
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.ReworkErrorKind
import com.nullnumber1.aifit.features.workout.preview.toReworkError
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.ExercisePicker
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.ItemEdit
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.Technique
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewSheet.TimerEdit
import java.time.ZoneId
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val KEY_FEEDBACK = "feedback"
internal const val KEY_SHEET = "sheet"

/** One-off navigation from the preview; a status change moves the screen to the run (F7, F9). */
sealed interface PreviewEvent {
  data class OpenRun(val id: String) : PreviewEvent
}

private data class Progress(
  val feedback: String = "",
  val reworking: Boolean = false,
  val error: ReworkErrorKind? = null,
  val confirmError: Boolean = false,
  val dictationButton: DictationButtonState = DictationButtonState.Idle,
  val modelDownloadMb: Pair<Int, Int>? = null,
  val modelDownloadDialog: Boolean = false,
)

/**
 * Hosts the F4/F5/F6 preview: reads the plan and the catalog, saves manual edits as Manual edits,
 * reworks from one feedback line and keeps sheet drafts across recomposition. All collaborators are
 * interfaces supplied by the host; no DI annotations here.
 */
class WorkoutPreviewViewModel(
  private val workoutId: String,
  private val workouts: WorkoutRepository,
  private val catalog: CatalogRepository,
  private val reworker: WorkoutReworker,
  private val confirmer: NewExerciseConfirmer,
  private val clock: Clock,
  zone: ZoneId,
  private val appScope: CoroutineScope,
  private val dictation: Dictation,
  private val speechModels: SpeechModelManager,
  // The default serves previews and tests; production passes a registry-backed handle.
  private val savedState: SavedStateHandle = @Suppress("VisibleForTests") SavedStateHandle(),
) : ViewModel() {

  private val editor = PlanEditor(workouts, clock)
  /** Serializes preview edits so a repeated tap never applies the same stale plan snapshot. */
  private val writes = Mutex()
  /**
   * The one owner of the feedback text: the screen edits it directly, and the rework, the dictation
   * and the clearing read and write it here. [state] and the saved state only follow it (#688).
   */
  val feedbackField: TextFieldState =
    TextFieldState(savedState.get<String>(KEY_FEEDBACK)?.limitFreeText().orEmpty())
  private val progress = MutableStateFlow(Progress(feedback = feedbackText()))
  private val mutableSheet = MutableStateFlow<PreviewSheet?>(null)
  private val navigation = Channel<PreviewEvent>(Channel.BUFFERED)
  private val messages = Channel<PreviewMessage>(Channel.BUFFERED)
  private var confirmationAttempt = 0
  /** A second tap while a confirmation is in flight is ignored; the first one owns the write. */
  private var confirming = false
  private val dictationOwner = DictationOwner(dictation)
  private var dictationView: DictationView = DictationView.Free
  private var modelBusy = false
  private var modelDownloadMb: Pair<Int, Int>? = null
  private var downloadRequested = false
  /** The one in-flight rework, kept so the strip can cancel it (F6). */
  private var reworkJob: Job? = null

  val state: StateFlow<PreviewUiState> =
    combine(
        workouts.observe(workoutId),
        catalog.observeAll(),
        catalog.observeTexts(),
        progress,
        otherInProgress(),
      ) { record, exercises, texts, p, otherInProgress ->
        if (record == null) {
          PreviewUiState.NotFound
        } else {
          val (names, englishNames) = localizedNames(exercises, texts)
          PreviewUiState.Content(
            title = record.plan.title,
            isRunSession = record.isRunSession(),
            rationale = record.plan.rationale,
            estimatedMinutes = record.plan.estimatedMinutes,
            blocks =
              PlanUiMapper.map(
                record.plan,
                names,
                record.completedBlocks,
                record.lockedBlocks(),
                englishNames,
              ),
            feedback = p.feedback,
            reworking = p.reworking,
            reworkError = p.error,
            confirmError = p.confirmError,
            dictationButton = p.dictationButton,
            modelDownloadMb = p.modelDownloadMb,
            modelDownloadDialog = p.modelDownloadDialog,
            inProgress = record.status == WorkoutStatus.InProgress,
            startBlocked = otherInProgress && record.status == WorkoutStatus.Generated,
          )
        }
      }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(RETRY_STOP_TIMEOUT_MS),
        initialValue = PreviewUiState.Loading,
      )

  val sheet: StateFlow<PreviewSheet?> = mutableSheet.asStateFlow()

  val events: Flow<PreviewEvent> = navigation.receiveAsFlow()

  val messageEvents: Flow<PreviewMessage> = messages.receiveAsFlow()

  init {
    // Capture before the persistence collector writes its initial null over the saved descriptor.
    val savedSheet = savedState.get<String>(KEY_SHEET)
    val storedFeedback = savedState.get<String>(KEY_FEEDBACK)
    if (storedFeedback != null && storedFeedback != progress.value.feedback) {
      savedState[KEY_FEEDBACK] = progress.value.feedback
    }
    val restoreResolved = AtomicBoolean(savedSheet == null)
    viewModelScope.launch {
      mutableSheet.collect { sheet ->
        if (restoreResolved.get()) savedState[KEY_SHEET] = encodeSheet(sheet)
      }
    }
    if (savedSheet != null) {
      viewModelScope.launch {
        restoreSheet(savedSheet)
        restoreResolved.set(true)
        // A failed restore keeps its descriptor: another process death may retry with a newer plan.
        mutableSheet.value?.let { savedState[KEY_SHEET] = encodeSheet(it) }
      }
    }
    // A plan replaced outside this screen can invalidate the indices a sheet was opened for.
    viewModelScope.launch {
      workouts.observe(workoutId).collect { record ->
        val plan = record?.plan
        if (plan != null && mutableSheet.value?.isStale(plan) == true) {
          mutableSheet.value = null
        }
      }
    }
    viewModelScope.launch { snapshotFlow { feedbackText() }.collect(::onFeedbackText) }
    viewModelScope.launch { dictationOwner.state.collect(::onDictationState) }
    viewModelScope.launch { speechModels.state.collect(::onModelState) }
  }

  private fun feedbackText(): String = feedbackField.text.toString()

  /** Replaces the whole line; free text kept in saved state obeys the shared cap (#14). */
  fun onFeedbackChange(text: String) {
    feedbackField.setTextAndPlaceCursorAtEnd(text.limitFreeText())
    progress.update { it.copy(error = null) }
    onFeedbackText(feedbackText())
  }

  /** Copies an edit of the field to the UI state and the saved state; it hides the old error. */
  private fun onFeedbackText(text: String) {
    if (text == progress.value.feedback) return
    progress.update { it.copy(feedback = text, error = null) }
    savedState[KEY_FEEDBACK] = text
  }

  /** All preview interactions travel through one event so the Route holds no draft state. */
  fun onSheetEvent(event: PreviewSheetEvent) {
    when (event) {
      is PreviewSheetEvent.Dictation -> onDictationEvent(event)
      PreviewSheetEvent.CancelRework -> cancelRework()
      is PreviewSheetEvent.OpenItem,
      is PreviewSheetEvent.OpenTechnique,
      is PreviewSheetEvent.OpenTimer -> openPosition(event)
      is PreviewSheetEvent.OpenPicker -> openPicker(event.block, draft = null, item = null)
      PreviewSheetEvent.OpenPickerFromItem -> openPickerFromItem()
      else -> onSheetContentEvent(event)
    }
  }

  /** Draft, query and dismissal events of the sheet already open. */
  private fun onSheetContentEvent(event: PreviewSheetEvent) {
    when (event) {
      PreviewSheetEvent.OpenTechniqueFromItem -> openTechniqueFromItem()
      is PreviewSheetEvent.OpenTechniqueFromOption -> openTechniqueFromOption(event.option)
      is PreviewSheetEvent.Query ->
        mutableSheet.update { current ->
          (current as? ExercisePicker)?.copy(query = event.text) ?: current
        }
      is PreviewSheetEvent.PickExercise -> viewModelScope.launch { selectExercise(event.option) }
      is PreviewSheetEvent.ItemEdit ->
        mutableSheet.update { current ->
          val sheet = current as? ItemEdit ?: return@update current
          sheet.copy(draft = ItemEditReducer.reduce(sheet.draft, event.event))
        }
      is PreviewSheetEvent.TimerEdit ->
        mutableSheet.update { current ->
          val sheet = current as? TimerEdit ?: return@update current
          sheet.copy(draft = TimerEditReducer.reduce(sheet.draft, event.event))
        }
      // Closing a technique opened over a draft or the picker returns to that very sheet.
      PreviewSheetEvent.Dismiss ->
        mutableSheet.update { current -> (current as? Technique)?.returnTo }
      else -> Unit
    }
  }

  /** The three ways to open a plan position's sheet: technique, item edit or timer edit. */
  private fun openPosition(event: PreviewSheetEvent) =
    when (event) {
      is PreviewSheetEvent.OpenItem -> openItem(event.block, event.item)
      is PreviewSheetEvent.OpenTechnique -> openTechnique(event.block, event.item)
      is PreviewSheetEvent.OpenTimer -> openTimer(event.block)
      else -> Unit
    }

  private fun onDictationEvent(event: PreviewSheetEvent.Dictation) {
    when (event) {
      PreviewSheetEvent.Dictation.Toggle -> onDictate()
      PreviewSheetEvent.Dictation.PermissionDenied -> messages.trySend(PreviewMessage.Microphone)
      PreviewSheetEvent.Dictation.PermissionDeniedPermanently ->
        messages.trySend(PreviewMessage.MicrophonePermanentlyDenied)
      PreviewSheetEvent.Dictation.Download -> downloadModel()
      PreviewSheetEvent.Dictation.DismissDownload -> dismissModelDownload()
    }
  }

  /** Saves the sheet item as a new snapshot; frozen blocks ignore the request (F6, D19). */
  fun saveItem(block: Int, item: Int, value: Item) {
    viewModelScope.launch {
      edit(
        stillOpen = {
          val open = mutableSheet.value as? ItemEdit
          open != null && open.block == block && open.item == item
        },
        action = {
          val record = workouts.observe(workoutId).first()
          if (record != null && record.status != WorkoutStatus.InProgress) {
            editor.saveItem(workoutId, record, block, item, value)
          } else {
            false
          }
        },
      )
    }
  }

  /** Removing an item can shift later indices, so only restructurable blocks accept it. */
  fun deleteItem(block: Int, item: Int) {
    viewModelScope.launch {
      edit(
        stillOpen = {
          val open = mutableSheet.value as? ItemEdit
          open != null && open.block == block && open.item == item
        },
        action = {
          val record = workouts.observe(workoutId).first()
          if (record != null && record.status != WorkoutStatus.InProgress) {
            editor.deleteItem(workoutId, record, block, item)
          } else {
            false
          }
        },
      )
    }
  }

  /** A new position carries the standard dose; the rest of the fields stay unset (F5). */
  fun addItem(block: Int, exerciseId: String) {
    viewModelScope.launch {
      edit(
        stillOpen = {
          val open = mutableSheet.value as? ExercisePicker
          open != null && open.block == block && open.item == null
        },
        action = {
          val record = workouts.observe(workoutId).first()
          if (record != null && record.status != WorkoutStatus.InProgress) {
            editor.addItem(workoutId, record, block, exerciseId)
          } else {
            false
          }
        },
      )
    }
  }

  fun saveTimer(block: Int, timer: TimerSpec) {
    viewModelScope.launch {
      edit(
        stillOpen = { (mutableSheet.value as? TimerEdit)?.block == block },
        action = {
          val record = workouts.observe(workoutId).first()
          if (record != null && record.status != WorkoutStatus.InProgress) {
            editor.saveTimer(workoutId, record, block, timer)
          } else {
            false
          }
        },
      )
    }
  }

  /**
   * One write at a time. The sheet is checked again under the lock: a queued tap from a sheet the
   * first tap already closed must not apply the same draft to the new plan (a second delete would
   * remove a different item). The record is read under the lock as well, and the sheet closes in
   * the same critical section as the successful write. A stale edit is reported, not thrown.
   */
  private suspend fun edit(stillOpen: () -> Boolean, action: suspend () -> Boolean) {
    writes.withLock {
      try {
        if (stillOpen() && action()) mutableSheet.value = null
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        messages.trySend(PreviewMessage.EditRejected)
      }
    }
  }

  /**
   * One feedback line rewrites the unfinished blocks; a success clears the field (F6). The busy
   * flag is set in the tap itself, before the record is read, so a second tap starts no second
   * request.
   */
  fun rework() {
    // The field, not the state that follows it: the tap may come right after the last letter.
    val feedback = feedbackText()
    onFeedbackText(feedback)
    if (progress.value.reworking || feedback.isBlank()) return
    // A rework replaces the feedback field, so our recording for it must not survive (F6, F11).
    dictationOwner.release()
    progress.update {
      it.copy(reworking = true, error = null, dictationButton = DictationButtonState.Busy)
    }
    // Undispatched: a cancel before the first dispatch would skip the finally that clears the flag.
    reworkJob =
      viewModelScope.launch(start = CoroutineStart.UNDISPATCHED) {
        try {
          val outcome = requestRework(feedback)
          if (outcome == ReworkOutcome.Reworked) {
            // Text typed after the tap was not sent, so it stays.
            if (feedbackText() == feedback) feedbackField.clearText()
            onFeedbackText(feedbackText())
            progress.update {
              it.copy(
                reworking = false,
                error = null,
                confirmError = false,
                dictationButton = DictationButtonState.Busy,
              )
            }
            // The new plan makes every open draft stale; discarding it is safer than saving it.
            mutableSheet.value = null
          } else if (outcome != null) {
            progress.update { it.copy(reworking = false, error = outcome.toReworkError()) }
          }
        } finally {
          // Cancellation skips the outcome branch; the indicator still clears and the feedback is
          // kept, so the athlete can retry the same request (F4, F6).
          progress.update { it.copy(reworking = false) }
          updateDictationButton()
          reworkJob = null
        }
      }
  }

  /**
   * Null when nothing was sent: a started workout keeps its plan, it is changed from the run screen
   * and not from the preview.
   */
  private suspend fun requestRework(feedback: String): ReworkOutcome? =
    try {
      if (workouts.observe(workoutId).first()?.status == WorkoutStatus.InProgress) null
      else reworker.rework(workoutId, feedback)
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      // A broken transport must not leave the field stuck in progress (F4, F6).
      ReworkOutcome.Failed(AiFailureKind.Server, emptyList())
    }

  /** Stops the in-flight rework request without discarding the typed feedback (F6). */
  private fun cancelRework() {
    if (!progress.value.reworking) return
    reworkJob?.cancel()
    reworkJob = null
  }

  /** A rejected confirmation stays visible until the next attempt or an explicit dismissal (F5). */
  fun confirmSuggestion(block: Int, item: Int) {
    if (confirming) return
    confirming = true
    val attempt = ++confirmationAttempt
    progress.update { it.copy(confirmError = false) }
    viewModelScope.launch {
      try {
        // Confirming replaces the proposed item with its catalog id: a plan change, not allowed
        // while the workout runs.
        if (workouts.observe(workoutId).first()?.status != WorkoutStatus.InProgress) {
          confirmer.confirm(workoutId, block, item)
        }
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        // A slower earlier attempt must not overwrite a newer result or a dismissal.
        if (attempt == confirmationAttempt) {
          progress.update { it.copy(confirmError = true) }
        }
      } finally {
        confirming = false
      }
    }
  }

  fun dismissConfirmError() {
    confirmationAttempt++
    progress.update { it.copy(confirmError = false) }
  }

  /** The run screen starts the workout; it is not opened while another one is in progress (F7). */
  fun start() {
    viewModelScope.launch {
      // The shown state may be older than the tap. A failed read is reported by the run screen.
      val generated =
        workouts.observe(workoutId).catch { emit(null) }.first()?.status == WorkoutStatus.Generated
      if (!generated || !otherInProgress().first()) {
        navigation.send(PreviewEvent.OpenRun(workoutId))
      }
    }
  }

  /** A failed read must not hide the plan: the storage refuses a second start by itself. */
  private fun otherInProgress(): Flow<Boolean> =
    workouts
      .observeNext()
      .map { next -> next?.status == WorkoutStatus.InProgress && next.id != workoutId }
      .distinctUntilChanged()
      .catch { emit(false) }

  override fun onCleared() {
    dictationOwner.release()
  }

  private fun onDictate() {
    when (progress.value.dictationButton) {
      DictationButtonState.Idle -> dictationOwner.start()
      DictationButtonState.Recording -> dictationOwner.stop()
      DictationButtonState.Busy -> Unit
    }
  }

  private fun downloadModel() {
    progress.update { it.copy(modelDownloadDialog = false) }
    downloadRequested = true
    // The download outlives this screen: it is tied to the app, not to the preview.
    SpeechDownloads.start(speechModels, appScope)
  }

  private fun dismissModelDownload() {
    progress.update { it.copy(modelDownloadDialog = false) }
  }

  private fun onDictationState(view: DictationView) {
    dictationView = view
    when (view) {
      is DictationView.Own -> {
        val state = view.state
        when (state) {
          is DictationState.Recognized -> {
            appendRecognized(state.text)
            dictationOwner.consume()
          }
          is DictationState.Failed -> {
            reportFailure(state.reason)
            dictationOwner.consume()
          }
          else -> updateDictationButton()
        }
      }
      DictationView.Free -> updateDictationButton()
      DictationView.Foreign -> updateDictationButton()
    }
  }

  /** Dictated text follows the same rule as a typed edit (F6, F11). */
  private fun appendRecognized(text: String) {
    val existing = feedbackText()
    val appended = if (existing.isBlank()) text else "${existing.trimEnd()} $text"
    onFeedbackChange(appended)
  }

  private fun reportFailure(reason: DictationFailure) {
    when (reason) {
      DictationFailure.ModelMissing -> progress.update { it.copy(modelDownloadDialog = true) }
      DictationFailure.Microphone -> messages.trySend(PreviewMessage.Microphone)
      DictationFailure.NoSpeech -> messages.trySend(PreviewMessage.NoSpeech)
      DictationFailure.Recognition -> messages.trySend(PreviewMessage.RecognitionFailed)
    }
  }

  private fun onModelState(value: SpeechModelState) {
    modelBusy = value is SpeechModelState.Downloading || value is SpeechModelState.Installing
    modelDownloadMb =
      if (value is SpeechModelState.Downloading) {
        value.downloadedBytes.toMb() to value.totalBytes.toMb()
      } else {
        null
      }
    progress.update { it.copy(modelDownloadMb = modelDownloadMb) }
    updateDictationButton()
    // A StateFlow replays its last failure; only a failure of our own download is worth reporting.
    if (value is SpeechModelState.Failed && downloadRequested) {
      downloadRequested = false
      messages.trySend(PreviewMessage.ModelDownloadFailed)
    }
  }

  private fun updateDictationButton() {
    val button =
      when {
        progress.value.reworking || modelBusy -> DictationButtonState.Busy
        else -> {
          val current = dictationView
          when (current) {
            DictationView.Foreign -> DictationButtonState.Busy
            DictationView.Free -> DictationButtonState.Idle
            is DictationView.Own -> {
              val state = current.state
              when (state) {
                is DictationState.Recording -> DictationButtonState.Recording
                is DictationState.Recognizing -> DictationButtonState.Busy
                else -> DictationButtonState.Idle
              }
            }
          }
        }
      }
    progress.update { it.copy(dictationButton = button) }
  }

  private fun openItem(block: Int, item: Int) {
    viewModelScope.launch {
      val record = workouts.observe(workoutId).first() ?: return@launch
      if (record.status == WorkoutStatus.InProgress || !editor.canEdit(record, block)) {
        return@launch
      }
      val source = record.plan.blocks[block].items.getOrNull(item) ?: return@launch
      val info = source.exerciseId?.let { catalog.exerciseInfo(it) }
      // A proposed exercise has no catalog id, so its own name is the one the sheet shows.
      val name = info?.first ?: source.newExercise?.name.orEmpty()
      mutableSheet.value = ItemEdit(block, item, itemEditDraft(source, name, info?.second))
    }
  }

  /**
   * Every plan row opens a sheet, including a NewExercise or an id with no catalog entry. The name
   * and the steps come from [techniqueContent], the single localization point (F12).
   */
  private fun openTechnique(block: Int, item: Int) {
    viewModelScope.launch {
      val record = workouts.observe(workoutId).first() ?: return@launch
      val source = record.plan.blocks.getOrNull(block)?.items?.getOrNull(item) ?: return@launch
      // A failed catalog read leaves the sheet closed, as in the run screen.
      val content = catalog.techniqueOf(source) ?: return@launch
      mutableSheet.value = PreviewSheet.Technique(block, item, content)
    }
  }

  private fun openTimer(block: Int) {
    viewModelScope.launch {
      val record = workouts.observe(workoutId).first() ?: return@launch
      if (record.status == WorkoutStatus.InProgress || !editor.canEdit(record, block)) {
        return@launch
      }
      val source = record.plan.blocks[block]
      mutableSheet.value = TimerEdit(block, TimerEditState(source.format, source.timer))
    }
  }

  private fun openPicker(block: Int, draft: ItemEditState?, item: Int?) {
    viewModelScope.launch {
      val record = workouts.observe(workoutId).first() ?: return@launch
      if (record.status == WorkoutStatus.InProgress) return@launch
      if (draft == null && !editor.canRestructure(record, block)) return@launch
      mutableSheet.value = ExercisePicker(block, item, draft, catalog.pickerOptions())
    }
  }

  private fun openPickerFromItem() {
    val source = mutableSheet.value as? ItemEdit ?: return
    openPicker(source.block, source.draft, source.item)
  }

  /** Technique of the draft's exercise; the draft stays in [Technique.returnTo] until dismissal. */
  private fun openTechniqueFromItem() {
    val source = mutableSheet.value as? ItemEdit ?: return
    viewModelScope.launch {
      val content =
        catalog.techniqueContentFor(source.draft.exerciseId, source.draft.exerciseName)
          ?: return@launch
      mutableSheet.update { current ->
        if (current == source) {
          Technique(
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
  }

  /** Technique of one picker row; the picker and its query stay in [Technique.returnTo]. */
  private fun openTechniqueFromOption(option: ExerciseOption) {
    val source = mutableSheet.value as? ExercisePicker ?: return
    viewModelScope.launch {
      val content = catalog.techniqueContentFor(option.id, option.name) ?: return@launch
      mutableSheet.update { current ->
        if (current == source) {
          Technique(source.block, source.item ?: -1, content, returnTo = source)
        } else {
          current
        }
      }
    }
  }

  private suspend fun selectExercise(option: ExerciseOption) {
    val source = mutableSheet.value as? ExercisePicker ?: return
    if (source.draft == null) {
      addItem(source.block, option.id)
    } else {
      mutableSheet.value =
        ItemEdit(
          source.block,
          checkNotNull(source.item),
          ItemEditReducer.reduce(source.draft, ItemEditEvent.Exercise(option)),
        )
    }
  }

  /**
   * Only the sheet identity reaches saved state. Its draft is rebuilt from the current plan and
   * catalog on restore, so a draft made for an older plan cannot be saved onto a newer one.
   */
  private fun encodeSheet(sheet: PreviewSheet?): String? =
    when (sheet) {
      null -> null
      is ItemEdit -> "ITEM:${sheet.block}:${sheet.item}"
      is Technique -> "TECHNIQUE:${sheet.block}:${sheet.item}"
      is TimerEdit -> "TIMER:${sheet.block}"
      is ExercisePicker -> "PICKER:${sheet.block}:${sheet.item ?: -1}"
    }

  private suspend fun restoreSheet(encoded: String) {
    val parts = encoded.split(':')
    val block = parts.getOrNull(1)?.toIntOrNull()
    if (block != null) {
      val item = parts.getOrNull(2)?.toIntOrNull()
      when (parts[0]) {
        "ITEM" -> item?.let { openItem(block, it) }
        "TECHNIQUE" -> item?.let { openTechnique(block, it) }
        "TIMER" -> openTimer(block)
        "PICKER" -> restorePicker(block, item)
      }
    }
  }

  /** A picker from an item sheet replaces that item's exercise, so its draft must be rebuilt. */
  private suspend fun restorePicker(block: Int, item: Int?) {
    if (item == null || item < 0) {
      openPicker(block, draft = null, item = null)
      return
    }
    val source =
      workouts.observe(workoutId).first()?.plan?.blocks?.getOrNull(block)?.items?.getOrNull(item)
    val info = source?.exerciseId?.let { catalog.exerciseInfo(it) }
    if (source != null) {
      val name = info?.first ?: source.newExercise?.name.orEmpty()
      openPicker(block, itemEditDraft(source, name, info?.second), item)
    }
  }

  private companion object {
    const val RETRY_STOP_TIMEOUT_MS = 5_000L
  }
}

private const val BYTES_PER_MB = 1_000_000.0

private fun Long.toMb(): Int = (this / BYTES_PER_MB).roundToInt()

/** A sheet whose block or item no longer exists must not survive a plan replacement. */
private fun PreviewSheet.isStale(plan: WorkoutPlan): Boolean {
  // A technique opened over another sheet belongs to that sheet's position, including a picker
  // that has no plan item yet.
  val returnTarget = (this as? Technique)?.returnTo
  if (returnTarget != null) return returnTarget.isStale(plan)
  val block =
    when (this) {
      is ItemEdit -> block
      is Technique -> block
      is TimerEdit -> block
      is ExercisePicker -> block
    }
  return block !in plan.blocks.indices ||
    when (this) {
      is ItemEdit -> item !in plan.blocks[block].items.indices
      is Technique -> item !in plan.blocks[block].items.indices
      is ExercisePicker -> item != null && item !in plan.blocks[block].items.indices
      is TimerEdit -> false
    }
}
