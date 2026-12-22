package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ai.debrief.MAX_FOLLOW_UPS
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunner
import com.nullnumber1.aifit.core.ai.usecase.DebriefRunnerFactory
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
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
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.DebriefCatalogTexts
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.ReviewTechniqueTexts
import com.nullnumber1.aifit.features.summary.ReviewValues
import com.nullnumber1.aifit.features.summary.SummaryReducer
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.SummaryUiState
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MAX_EFFORT
import com.nullnumber1.aifit.features.summary.SummaryUiState.Companion.MIN_EFFORT
import com.nullnumber1.aifit.features.summary.blockRowIndex
import com.nullnumber1.aifit.features.summary.buildReviewRows
import com.nullnumber1.aifit.features.summary.debriefCatalogTexts
import com.nullnumber1.aifit.features.summary.reviewTechniqueTexts
import com.nullnumber1.aifit.features.summary.setRowIndices
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal const val KEY_EFFORT = "effort"
internal const val KEY_HOW_IT_WENT = "howItWent"
internal const val KEY_BLOCK_RATINGS = "blockRatings"

internal const val BYTES_PER_MB = 1_000_000.0

/** One-shot navigation of the summary screen (F10). */
enum class SummaryNavigation {
  Done,
}

/** One-shot dictation messages the Route shows as a snackbar (F11). */
enum class SummaryMessage {
  Microphone,
  /** The system will not ask for the microphone again; the message offers app settings. */
  MicrophonePermanentlyDenied,
  NoSpeech,
  RecognitionFailed,
  ModelDownloadFailed,
}

/**
 * State of the connected summary screen. [blockKinds] let the Route resolve block labels;
 * [modelDownloadMb] is a downloaded/total pair in whole MB.
 */
sealed interface SummaryVmUiState {
  data object Loading : SummaryVmUiState

  /** Reading the workout failed; [SummaryViewModel.retryLoad] tries again. */
  data object Error : SummaryVmUiState

  data class Ready(
    val summary: SummaryUiState,
    val blockKinds: List<BlockKind>,
    /** Exercises of each plan block in the app language, in the order of [blockKinds] (#627). */
    val blockSheets: List<BlockSheetTarget> = emptyList(),
    /** Both catalog languages, so review titles follow the locale without a new snapshot. */
    val reviewNames: Map<String, ExerciseText> = emptyMap(),
    val saveError: Boolean = false,
    val dictationButton: DictationButtonState = DictationButtonState.Idle,
    val modelDownloadDialog: Boolean = false,
    val modelDownloadMb: Pair<Int, Int>? = null,
  ) : SummaryVmUiState
}

/** The same state with every catalog text of the review and of the block sheets replaced. */
private fun SummaryVmUiState.Ready.withTexts(
  texts: ReviewTechniqueTexts,
  blocks: List<Block>,
): SummaryVmUiState.Ready =
  copy(
    summary = summary.copy(debrief = texts.applyTo(summary.debrief)),
    blockSheets = texts.blockSheets(blocks),
  )

/** Loads and saves one workout (F10) and transcribes dictated notes into "how it went" (F11). */
class SummaryViewModel(
  private val workoutId: String,
  private val workouts: WorkoutRepository,
  private val journal: CoachJournalUpdater,
  private val clock: Clock,
  zone: ZoneId,
  private val savedStateHandle: SavedStateHandle,
  private val appScope: CoroutineScope,
  private val dictation: Dictation,
  private val speechModels: SpeechModelManager,
  /** Null keeps the legacy save path; a factory turns on the voice debrief (F19). */
  private val debriefRunnerFactory: DebriefRunnerFactory? = null,
  /** Resolves exercise ids to the names shown in review and used in follow-up questions (F19). */
  private val catalog: CatalogRepository? = null,
) : ViewModel() {

  private val mutableState = MutableStateFlow<SummaryVmUiState>(SummaryVmUiState.Loading)
  val state: StateFlow<SummaryVmUiState> = mutableState.asStateFlow()

  private val navigation = Channel<SummaryNavigation>(Channel.BUFFERED)
  val events: Flow<SummaryNavigation> = navigation.receiveAsFlow()

  private val messages = Channel<SummaryMessage>(Channel.BUFFERED)
  val messageEvents: Flow<SummaryMessage> = messages.receiveAsFlow()

  private var saving = false
  private var alreadyCompleted = false
  private val dictationOwner = DictationOwner(dictation)
  private var dictationView: DictationView = DictationView.Free
  private var modelBusy = false
  private var modelDownloadMb: Pair<Int, Int>? = null
  private var downloadRequested = false

  private var plan: WorkoutPlan? = null
  /** The loaded workout while the voice debrief is on; null keeps the legacy save path. */
  private var debriefRecord: WorkoutRecord? = null
  private var exchange: DebriefExchange? = null
  private var followUps = 0
  private var debriefFacts: DebriefFacts? = null
  private var techniqueTexts = ReviewTechniqueTexts()
  private var reviewNames: Map<String, ExerciseText> = emptyMap()

  /**
   * Language of the last complete [techniqueTexts] snapshot, or null when no complete read has been
   * applied yet. A failed or partial read leaves an existing complete snapshot and [appLanguage]
   * unchanged, so [followLanguage] retries until a complete snapshot lands.
   */
  private var appLanguage: TextLanguage? = null

  /** Serializes the catalog reads of [load] and [followLanguage] so neither applies stale text. */
  private val languageReads = Mutex()
  private val editedKg = mutableMapOf<String, Double?>()
  private val editedRows = mutableMapOf<String, ReviewValues>()
  private var busy = false

  init {
    viewModelScope.launch { load() }
    viewModelScope.launch { catalog?.observeLanguage()?.collectLatest { followLanguage(it) } }
    viewModelScope.launch { dictationOwner.state.collect(::onDictationState) }
    viewModelScope.launch { speechModels.state.collect(::onModelState) }
  }

  /** Repeats a failed read; ignored in any other state. */
  fun retryLoad() {
    if (mutableState.value != SummaryVmUiState.Error) return
    mutableState.value = SummaryVmUiState.Loading
    viewModelScope.launch { load() }
  }

  /** Applies one user action; the debrief and save actions need a coroutine. */
  fun onEvent(event: Event) {
    if (event in COROUTINE_EVENTS) {
      if (busy) return
      viewModelScope.launch { handleCoroutineEvent(event) }
      return
    }
    if (event is Event.ReviewKgChanged) {
      editedKg[event.key] = event.kg
    }
    if (event is Event.ReviewRowEdited) {
      editedRows[event.key] = event.values
      // The editor is the later action: an earlier inline kg tap must not override it. A tap after
      // this edit writes a fresh inline value and becomes authoritative again.
      if (setRowIndices(event.key) != null) editedKg.remove(event.key)
    }
    val current = mutableState.value
    if (current is SummaryVmUiState.Ready) {
      val updated = current.copy(summary = SummaryReducer.reduce(current.summary, event))
      mutableState.value = updated
      persist(updated.summary)
    }
  }

  private suspend fun handleCoroutineEvent(event: Event) =
    when (event) {
      Event.Save -> save()
      Event.Continue -> continueDebrief()
      Event.SendAnswer -> sendAnswer()
      Event.Enough -> enough()
      Event.Retry -> sendDebrief()
      Event.SaveWithoutDetails -> saveAsPending()
      else -> Unit
    }

  companion object {
    private val COROUTINE_EVENTS =
      setOf<Event>(
        Event.Save,
        Event.Continue,
        Event.SendAnswer,
        Event.Enough,
        Event.Retry,
        Event.SaveWithoutDetails,
      )

    /** Backoff delays between bounded retries after a failed language-switch catalog read. */
    private val LANGUAGE_RETRY_DELAYS_MS = listOf(1_000L, 2_000L, 4_000L)
  }

  fun onDictate() {
    when ((mutableState.value as? SummaryVmUiState.Ready)?.dictationButton ?: return) {
      DictationButtonState.Idle -> dictationOwner.start()
      DictationButtonState.Recording -> dictationOwner.stop()
      DictationButtonState.Busy -> Unit
    }
  }

  fun onDictationPermissionDenied(permanent: Boolean = false) {
    messages.trySend(
      if (permanent) SummaryMessage.MicrophonePermanentlyDenied else SummaryMessage.Microphone,
    )
  }

  fun downloadModel() {
    updateReady { it.copy(modelDownloadDialog = false) }
    downloadRequested = true
    SpeechDownloads.start(speechModels, appScope)
  }

  fun dismissModelDownload() {
    updateReady { it.copy(modelDownloadDialog = false) }
  }

  override fun onCleared() {
    dictationOwner.release()
  }

  private suspend fun load() {
    val record =
      try {
        workouts.get(workoutId)
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        mutableState.value = SummaryVmUiState.Error
        return
      }
    if (record == null || record.status == WorkoutStatus.Cancelled) {
      // A cancelled workout has no feedback to collect; leave at once (F10, #372). The run screen
      // opens this route with the same navigation event it uses after Finish.
      navigation.send(SummaryNavigation.Done)
      return
    }
    alreadyCompleted = record.status == WorkoutStatus.Completed
    plan = record.plan
    val blockKinds = record.plan.blocks.map { it.kind }
    val ratings = decodeRatings(savedStateHandle.get<List<String>>(KEY_BLOCK_RATINGS).orEmpty())
    val savedHowItWent = savedStateHandle.get<String>(KEY_HOW_IT_WENT)
    val howItWent = savedHowItWent.orEmpty().limitFreeText()
    // An inherited oversized draft is clamped in memory; write it back so the next process
    // death cannot put the original text into the bundle again.
    if (savedHowItWent != null && savedHowItWent != howItWent) {
      savedStateHandle[KEY_HOW_IT_WENT] = howItWent
    }
    if (debriefRunnerFactory != null) {
      loadDebriefTexts()
      debriefRecord = record
    }
    mutableState.value =
      SummaryVmUiState.Ready(
        summary =
          SummaryUiState(
            workoutTitle = record.plan.title,
            isRunSession = record.isRunSession(),
            blocks =
              blockKinds.mapIndexed { index, _ ->
                BlockSummary(title = "", rating = ratings[index])
              },
            effort = savedStateHandle.get<Int>(KEY_EFFORT)?.takeIf { it in MIN_EFFORT..MAX_EFFORT },
            howItWent = howItWent,
            debrief = if (debriefRecord != null) DebriefUiState.Idle else null,
          ),
        blockKinds = blockKinds,
        blockSheets = techniqueTexts.blockSheets(record.plan.blocks),
        reviewNames = reviewNames,
        modelDownloadMb = modelDownloadMb,
      )
    // StateFlow collectors may have published dictation or model state while Loading.
    updateDictationButton()
    if (alreadyCompleted) {
      navigation.send(SummaryNavigation.Done)
    }
  }

  /**
   * The app language at the moment of the call, from the same locale source as the catalog, so a
   * change in settings reaches the next opened summary without a restart.
   */
  private fun language(): TextLanguage = catalog?.language() ?: TextLanguage.EN

  /**
   * Reads the review text for the current language. The read shares [languageReads] with
   * [followLanguage]: a switch that arrives meanwhile waits here and is applied after this
   * snapshot, instead of being overwritten by it.
   */
  private suspend fun loadDebriefTexts() = languageReads.withLock {
    val (language, resolved) = readDebriefCatalog()
    reviewNames = resolved.reviewNames
    if (resolved.techniqueComplete) {
      techniqueTexts = resolved.technique
      appLanguage = language
    } else if (appLanguage == null) {
      // No complete snapshot exists yet: keep partial names while leaving appLanguage unset.
      techniqueTexts = resolved.technique
    }
  }

  /**
   * Builds the runner of one request, so the question comes in the app language of this moment with
   * the exercise names of that language. When the catalog text cannot be read, the names of the
   * last snapshot stay. A switch during the read is newer, so the read repeats for the latest
   * language.
   */
  private suspend fun currentRunner(
    record: WorkoutRecord,
    factory: DebriefRunnerFactory,
  ): DebriefRunner {
    var language: TextLanguage
    do {
      language = language()
      applyLanguage(language)
    } while (language != language())
    return factory.create(
      plan = record.plan,
      metconDrafts = record.metconResults.filter { it.source == FactSource.Timer },
      language = language,
      exerciseNames = techniqueTexts.names,
    )
  }

  /**
   * Reads the catalog text for the current language. A switch during the read is newer than the
   * snapshot, so the read repeats once for the latest language: the review text then agrees with
   * the language the user has now.
   */
  private suspend fun readDebriefCatalog(): Pair<TextLanguage, DebriefCatalogTexts> {
    val requested = language()
    val resolved = catalog?.debriefCatalogTexts(requested) ?: DebriefCatalogTexts(emptyMap())
    val latest = language()
    if (latest == requested) return requested to resolved
    val reread = catalog?.debriefCatalogTexts(latest) ?: DebriefCatalogTexts(emptyMap())
    // A failed repeat keeps the last complete snapshot; the pending switch can retry it.
    return if (reread.techniqueComplete) latest to reread else requested to resolved
  }

  /**
   * Keeps the technique text of the review in the app language after a switch in settings. Only the
   * technique is replaced: entered weights, editor results and model notes stay as the user left
   * them. A switch starts no request and does not translate an open question; the next request
   * takes the new language in [currentRunner].
   *
   * A failed catalog read retries a bounded number of times with backoff while this language stays
   * current; a newer emission cancels the pending backoff through `collectLatest`.
   */
  private suspend fun followLanguage(language: TextLanguage) {
    if (applyLanguage(language)) return
    for (backoffMs in LANGUAGE_RETRY_DELAYS_MS) {
      delay(backoffMs)
      if (applyLanguage(language)) return
    }
  }

  /** Applies one complete technique snapshot for [language]; returns false when the read fails. */
  private suspend fun applyLanguage(language: TextLanguage): Boolean = languageReads.withLock {
    if (language == appLanguage) return@withLock true
    val texts = catalog?.reviewTechniqueTexts(language) ?: return@withLock false
    currentCoroutineContext().ensureActive()
    techniqueTexts = texts
    appLanguage = language
    updateReady { it.withTexts(texts, plan?.blocks.orEmpty()) }
    true
  }

  private suspend fun save() {
    val current = mutableState.value
    if (alreadyCompleted || saving) return
    if (current !is SummaryVmUiState.Ready || !canFinish(current)) return
    if (debriefRecord != null) saveExtracted(current) else save(current)
  }

  /** The debrief must reach the review table before extracted facts can be written. */
  private fun canFinish(current: SummaryVmUiState.Ready): Boolean =
    current.summary.canSave &&
      (debriefRecord == null || current.summary.debrief is DebriefUiState.Review)

  /** Starts the bounded exchange from the dictated note (F19). */
  private suspend fun continueDebrief() {
    val current = mutableState.value as? SummaryVmUiState.Ready ?: return
    if (debriefRecord == null || !current.summary.canSave || busy) return
    exchange = DebriefExchange(current.summary.howItWent)
    followUps = 0
    sendDebrief()
  }

  /** Sends the whole exchange again, including every earlier question and answer (F19). */
  private suspend fun sendDebrief() {
    val currentExchange = exchange ?: return
    if (busy) return
    busy = true
    updateDebrief(DebriefUiState.Working)
    val extraction =
      try {
        extract(currentExchange)
      } catch (cancellation: CancellationException) {
        busy = false
        throw cancellation
      } catch (_: Exception) {
        DebriefExtraction.Failed(AiFailureKind.Offline)
      }
    busy = false
    when (extraction) {
      DebriefExtraction.NotConfigured -> saveAsPending()
      is DebriefExtraction.Failed -> updateDebrief(DebriefUiState.Failed(extraction.kind))
      is DebriefExtraction.Extracted -> {
        debriefFacts = extraction.facts
        editedKg.clear()
        editedRows.clear()
        val question = extraction.question?.takeIf { it.isNotBlank() && followUps < MAX_FOLLOW_UPS }
        if (question == null) {
          val currentPlan = debriefRecord?.plan
          if (currentPlan != null) {
            updateDebrief(
              DebriefUiState.Review(
                buildReviewRows(
                  currentPlan,
                  extraction.facts,
                  techniqueTexts.names,
                  techniqueTexts.techniques,
                ),
              ),
            )
          }
        } else {
          updateDebrief(
            DebriefUiState.Question(question, currentExchange.turns, "", followUps),
          )
        }
      }
    }
  }

  /**
   * Runs one request. The note and the app language can change between requests and while the names
   * are read, so both are taken right before the send.
   */
  private suspend fun extract(answered: DebriefExchange): DebriefExtraction {
    val record = checkNotNull(debriefRecord) { "invariant: an exchange requires a loaded workout" }
    val factory = checkNotNull(debriefRunnerFactory) { "invariant: a debrief requires a factory" }
    val runner = currentRunner(record, factory)
    val note = (mutableState.value as? SummaryVmUiState.Ready)?.summary?.howItWent
    return runner(answered.copy(text = note ?: answered.text))
  }

  /** Records one bounded follow-up and resends the whole exchange. */
  private suspend fun sendAnswer() {
    val phase = (mutableState.value as? SummaryVmUiState.Ready)?.summary?.debrief
    if (phase !is DebriefUiState.Question || phase.answer.isBlank() || busy) return
    val previous = exchange ?: return
    exchange = previous.copy(turns = previous.turns + DebriefTurn(phase.text, phase.answer.trim()))
    followUps++
    sendDebrief()
  }

  /** Stops asking and reviews the facts collected so far, even when a question is open. */
  private fun enough() {
    val currentPlan = debriefRecord?.plan
    val facts = debriefFacts
    if (busy || currentPlan == null || facts == null) return
    updateDebrief(
      DebriefUiState.Review(
        buildReviewRows(currentPlan, facts, techniqueTexts.names, techniqueTexts.techniques),
      ),
    )
  }

  /** Writes the reviewed facts first, then completes the workout (F19). */
  private suspend fun saveExtracted(current: SummaryVmUiState.Ready) {
    saving = true
    mutableState.value = current.copy(saveError = false)
    val effort = checkNotNull(current.summary.effort) { "invariant: canSave requires an effort" }
    val feedback =
      Feedback(
        effort = effort,
        howItWent = current.summary.howItWent.ifBlank { null },
        blockRatings = ratings(current.summary),
        followUp = followUpTurns(),
      )
    val facts = factsWithEdits()
    val written =
      try {
        workouts.saveDebriefFacts(workoutId, facts)
        workouts.complete(workoutId, feedback, clock.now())
        true
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        false
      }
    if (!written) {
      saving = false
      updateSaveError(failed = true)
      return
    }
    finish()
  }

  /**
   * Every answered follow-up of the running exchange in storage form. The later extraction reads
   * the same turns the user saw, so a pending debrief loses no answer.
   */
  private fun followUpTurns(): List<FollowUpTurn> =
    exchange?.turns.orEmpty().map { FollowUpTurn(it.question, it.answer) }

  /** No key or an explicit choice to stop: the workout completes with its debrief pending (F19). */
  private suspend fun saveAsPending() {
    val current = mutableState.value
    if (current !is SummaryVmUiState.Ready || alreadyCompleted || saving) return
    saving = true
    val effort = checkNotNull(current.summary.effort) { "invariant: canSave requires an effort" }
    val feedback =
      Feedback(
        effort = effort,
        howItWent = current.summary.howItWent.ifBlank { null },
        blockRatings = ratings(current.summary),
        followUp = followUpTurns(),
      )
    val written =
      try {
        workouts.completePendingDebrief(workoutId, feedback, clock.now())
        true
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        false
      }
    if (!written) {
      saving = false
      updateDebrief(DebriefUiState.Failed(AiFailureKind.Offline))
    } else {
      finish()
    }
  }

  private fun factsWithEdits(): DebriefFacts {
    var facts = debriefFacts ?: DebriefFacts()
    // Row edits replace whole facts, so the direct kg cells must be applied afterwards. Otherwise
    // a tap on the inline cell after an editor save would be erased by the older editor snapshot.
    editedRows.forEach { (key, values) ->
      facts =
        setRowIndices(key)?.let { facts.withSetEdit(it, values) }
          ?: blockRowIndex(key)?.let { facts.withBlockEdit(it, values) }
          ?: facts
    }
    if (editedKg.isNotEmpty()) {
      facts =
        facts.copy(
          setLogs =
            facts.setLogs.map { log ->
              val key = "s:${log.blockIndex}:${log.itemIndex}:${log.setIndex}"
              // A key edited to null must stay cleared; only absent keys keep the extracted value.
              if (key in editedKg) log.copy(kg = editedKg[key]) else log
            },
        )
    }
    return facts
  }

  private fun DebriefFacts.withSetEdit(
    indices: Triple<Int, Int, Int>,
    values: ReviewValues,
  ): DebriefFacts {
    val (block, item, setIndex) = indices
    val log =
      SetLog(
        block,
        item,
        setIndex,
        values.kg,
        values.reps,
        values.timeSec,
        values.done,
        values.distanceM,
      )
    val index = setLogs.indexOfFirst {
      it.blockIndex == block && it.itemIndex == item && it.setIndex == setIndex
    }
    return copy(
      setLogs =
        if (index >= 0) setLogs.mapIndexed { i, old -> if (i == index) log else old }
        else setLogs + log,
    )
  }

  private fun DebriefFacts.withBlockEdit(
    block: Int,
    values: ReviewValues,
  ): DebriefFacts {
    val result =
      MetconResult(
        block,
        values.rounds,
        values.extraReps,
        values.timeSec,
        values.cappedOut == true,
      )
    val index = metconResults.indexOfFirst { it.blockIndex == block }
    return copy(
      metconResults =
        if (index >= 0) metconResults.mapIndexed { i, old -> if (i == index) result else old }
        else metconResults + result,
    )
  }

  private suspend fun finish() {
    appScope.launch {
      try {
        journal.updateIfDue()
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        // F10 ignores the journal outcome; a background failure must not escape appScope.
      }
    }
    navigation.send(SummaryNavigation.Done)
  }

  private fun updateDebrief(phase: DebriefUiState) {
    updateReady { current -> current.copy(summary = current.summary.copy(debrief = phase)) }
  }

  private suspend fun save(current: SummaryVmUiState.Ready) {
    saving = true
    mutableState.value = current.copy(saveError = false)
    val effort = checkNotNull(current.summary.effort) { "invariant: canSave requires an effort" }
    val feedback =
      Feedback(
        effort = effort,
        howItWent = current.summary.howItWent.ifBlank { null },
        blockRatings = ratings(current.summary),
      )
    val written =
      try {
        workouts.complete(workoutId, feedback, clock.now())
        true
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        false
      }
    if (!written) {
      saving = false
      updateSaveError(failed = true)
      return
    }
    // The journal outlives this screen: it must not be tied to viewModelScope.
    appScope.launch {
      try {
        journal.updateIfDue()
      } catch (cancellation: CancellationException) {
        throw cancellation
      } catch (_: Exception) {
        // F10 ignores the journal outcome; a background failure must not escape appScope.
      }
    }
    navigation.send(SummaryNavigation.Done)
  }

  /** Keeps the unfinished draft across process death (coordinator's review of #94). */
  private fun persist(summary: SummaryUiState) {
    savedStateHandle[KEY_EFFORT] = summary.effort
    savedStateHandle[KEY_HOW_IT_WENT] = summary.howItWent
    savedStateHandle[KEY_BLOCK_RATINGS] =
      ArrayList(
        summary.blocks.mapIndexedNotNull { index, block ->
          block.rating?.let { "$index:${it.name}" }
        },
      )
  }

  private fun updateSaveError(failed: Boolean) {
    val current = mutableState.value
    if (current is SummaryVmUiState.Ready) {
      mutableState.value = current.copy(saveError = failed)
    }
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

  private fun appendRecognized(text: String) {
    val current = mutableState.value as? SummaryVmUiState.Ready ?: return
    when (val phase = current.summary.debrief) {
      is DebriefUiState.Question -> {
        val appended = if (phase.answer.isBlank()) text else "${phase.answer.trimEnd()} $text"
        onEvent(Event.DebriefAnswerChanged(appended))
      }
      else -> {
        val existing = current.summary.howItWent
        val appended = if (existing.isBlank()) text else "${existing.trimEnd()} $text"
        onEvent(Event.HowItWentChanged(appended))
      }
    }
  }

  private fun reportFailure(reason: DictationFailure) {
    when (reason) {
      DictationFailure.ModelMissing -> updateReady { it.copy(modelDownloadDialog = true) }
      DictationFailure.Microphone -> messages.trySend(SummaryMessage.Microphone)
      DictationFailure.NoSpeech -> messages.trySend(SummaryMessage.NoSpeech)
      DictationFailure.Recognition -> messages.trySend(SummaryMessage.RecognitionFailed)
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
    updateReady { it.copy(modelDownloadMb = modelDownloadMb) }
    updateDictationButton()
    // A StateFlow replays its last value; only a failure of our own download is worth reporting.
    if (value is SpeechModelState.Failed && downloadRequested) {
      downloadRequested = false
      messages.trySend(SummaryMessage.ModelDownloadFailed)
    }
  }

  private fun updateDictationButton() {
    val button =
      when {
        modelBusy -> DictationButtonState.Busy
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
    updateReady { it.copy(dictationButton = button) }
  }

  private fun updateReady(transform: (SummaryVmUiState.Ready) -> SummaryVmUiState.Ready) {
    val current = mutableState.value
    if (current is SummaryVmUiState.Ready) {
      mutableState.value = transform(current)
    }
  }

  private fun Long.toMb(): Int = (this / BYTES_PER_MB).roundToInt()
}
