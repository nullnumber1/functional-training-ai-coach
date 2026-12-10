package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.log.MetconResultEvent
import com.nullnumber1.aifit.features.workout.log.MetconResultReducer
import com.nullnumber1.aifit.features.workout.log.MetconResultState
import com.nullnumber1.aifit.features.workout.log.SetEditEvent
import com.nullnumber1.aifit.features.workout.log.SetEditReducer
import com.nullnumber1.aifit.features.workout.log.SetEditState
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import com.nullnumber1.aifit.features.workout.log.metconModeOf
import com.nullnumber1.aifit.features.workout.model.PlanEditor
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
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

/** One combined snapshot: the screen state and the set-table rows it needs. */
internal data class RunData(val screen: RunScreenState, val rows: List<SetRowUi>)

/** Inputs of the metcon result offer; [sheet] also triggers a recheck when it closes. */
private data class OfferInputs(
  val status: TimerStatus?,
  val block: Int?,
  val record: WorkoutRecord?,
  val sheet: RunSheet?,
)

/** One-off navigation from the run screen. */
sealed interface RunEvent {
  data class OpenSummary(val id: String) : RunEvent
}

/**
 * Hosts the F6/F7/F8 run: the current block, its timer through [WorkoutTimerController], set and
 * metcon logging and the move to the next block. Facts are written only through [workouts], whose
 * repository enforces the frozen-block rules (D19); this class keeps no copy of them.
 *
 * The block position and the logged facts come from the database, the timer from its own snapshot,
 * and the round counter from [savedState], so the screen survives rotation and process death. All
 * collaborators are interfaces supplied by the host; no DI annotations here. Screen states own
 * their presentation, so [text] resolves string resources for the loading and error states.
 */
class WorkoutRunViewModel(
  private val workoutId: String,
  private val workouts: WorkoutRepository,
  private val catalog: CatalogRepository,
  private val timer: WorkoutTimerController,
  private val savedState: SavedStateHandle,
  private val text: (Int) -> String,
  /**
   * Supplied by the host. The default reports an unconfigured coach until the host wires it; it
   * never performs a network call on its own (F6).
   */
  private val reworker: WorkoutReworker = WorkoutReworker { _, _ -> ReworkOutcome.NotConfigured },
  clock: Clock = Clock.System,
  /** Optional dictation engine: when absent the Adjust feedback field has no microphone (F11). */
  private val dictation: Dictation? = null,
  private val speechModels: SpeechModelManager? = null,
  appScope: CoroutineScope,
) : ViewModel() {

  private val editor = PlanEditor(workouts, clock)
  private val currentBlock = MutableStateFlow<Int?>(null)
  private val rounds = MutableStateFlow(savedState.get<Int>(KEY_ROUNDS) ?: 0)
  private val mutableSheet = MutableStateFlow<RunSheet?>(null)
  private val navigation = Channel<RunEvent>(Channel.BUFFERED)
  /** Outlives this screen, so a model download started in Adjust is not cancelled on exit. */
  private val dictationControl =
    RunDictationController(viewModelScope, appScope, dictation, speechModels)

  /** Serializes writes, so a repeated tap waits for the first write instead of racing it. */
  private val writes = Mutex()
  private val adjustControl =
    RunAdjustController(
      scope = viewModelScope,
      editor = editor,
      reworker = reworker,
      workoutId = workoutId,
      record = ::record,
      records = workouts.observe(workoutId).catch { emit(null) },
      catalog = catalog,
      sheets = mutableSheet,
      dictation = dictationControl,
      writes = writes,
      currentBlock = { currentBlock.value },
      timerStatus = { timer.status.value },
      onTimerChanged = ::restartTimerForEdit,
    )
  private val pendingSets = mutableSetOf<Pair<Int, Int>>()
  private var advancing = false

  /** A fresh pair per subscription: a retry must not reuse a flow that failed on read. */
  private fun catalogData() =
    catalog.observeAll().combine(catalog.observeTexts()) { exercises, texts ->
      exercises to texts
    }

  private val viewData: StateFlow<RunData> =
    combine(
        workouts.observe(workoutId),
        catalogData(),
        timer.status,
        currentBlock,
        rounds,
      ) { record, catalog, status, block, counted ->
        val (exercises, texts) = catalog
        when {
          record == null || record.plan.blocks.isEmpty() -> errorData()
          block == null -> RunData(RunScreenState.Loading, emptyList())
          else ->
            buildRunData(
              record,
              exercises,
              texts,
              status,
              block,
              counted,
              workoutId = workoutId,
            )
        }
      }
      .catch { emit(errorData()) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = RunData(RunScreenState.Loading, emptyList()),
      )

  /** Loading until the first record arrives, error for a missing or unreadable workout. */
  val state: StateFlow<RunScreenState> =
    viewData
      .map { it.screen }
      .distinctUntilChanged()
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = RunScreenState.Loading,
      )

  /** The set table of the ready block; empty in the loading and error states. */
  val rows: StateFlow<List<SetRowUi>> =
    viewData
      .map { it.rows }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = emptyList(),
      )

  val sheet: StateFlow<RunSheet?> = mutableSheet.asStateFlow()

  /** Open Adjust sheet with the currently editable blocks; null when it is closed. */
  val adjust: StateFlow<RunAdjustments?> = adjustControl.state

  val events: Flow<RunEvent> = navigation.receiveAsFlow()

  /** One-shot dictation messages the Route shows as a snackbar (F11). */
  val messageEvents: Flow<PreviewMessage> = dictationControl.messageEvents

  init {
    viewModelScope.launch {
      val record =
        try {
          workouts.observe(workoutId).first()
        } catch (cancellation: CancellationException) {
          throw cancellation
        } catch (_: Exception) {
          null
        } ?: return@launch
      if (record.status == WorkoutStatus.Generated) write { workouts.start(workoutId) }
      if (record.plan.blocks.isNotEmpty()) {
        val block = RunMapping.firstOpenBlock(record)
        if (savedState.get<Int>(KEY_ROUNDS_BLOCK) != block) setRounds(block, 0)
        currentBlock.value = block
      }
    }
    viewModelScope.launch {
      // Adjust and rework can remove the current block. Keep the position inside the new plan so
      // every run action still addresses a real block (#543).
      workouts
        .observe(workoutId)
        .catch { emit(null) }
        .collect { current ->
          val block = currentBlock.value ?: return@collect
          val blocks = current?.plan?.blocks ?: return@collect
          if (blocks.isEmpty()) return@collect
          val clamped = block.coerceIn(blocks.indices)
          if (clamped != block) {
            currentBlock.value = clamped
            if (savedState.get<Int>(KEY_ROUNDS_BLOCK) != clamped) setRounds(clamped, 0)
          }
        }
    }
    viewModelScope.launch {
      // Closing any sheet rechecks a metcon that finished while the sheet was open.
      combine(
          timer.status,
          currentBlock,
          workouts.observe(workoutId).catch { emit(null) },
          mutableSheet,
          ::OfferInputs,
        )
        .collect { (status, block, record, sheet) ->
          if (block != null && record != null) offerMetconResult(record, block, status, sheet)
        }
    }
  }

  /** Starts the block timer, pauses it or resumes it; a finished run starts again (F7). */
  fun startPause() {
    viewModelScope.launch {
      val record = record() ?: return@launch
      val block = currentBlock.value ?: return@launch
      val planBlock = record.plan.blocks.getOrNull(block) ?: return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block)
      when {
        RunMapping.isRunning(status) && status?.paused == true -> timer.resume()
        RunMapping.isRunning(status) -> timer.pause()
        TimerEngine.supports(planBlock.format) -> {
          setRounds(block, 0)
          savedState.remove<Int>(KEY_METCON_OFFERED)
          timer.startBlock(workoutId, block, planBlock.format, planBlock.timer)
        }
        else -> Unit
      }
    }
  }

  fun roundTap() {
    viewModelScope.launch {
      val block = currentBlock.value ?: return@launch
      val format = record()?.plan?.blocks?.getOrNull(block)?.format ?: return@launch
      if (RunMapping.countsRounds(format)) setRounds(block, rounds.value + 1)
    }
  }

  /**
   * Applies a changed TimerSpec to a running block of this workout (#543). A paused or resting
   * timer is left alone: the edit must not silently resume a different phase.
   */
  private fun restartTimerForEdit(block: Int, spec: TimerSpec) {
    viewModelScope.launch {
      if (currentBlock.value != block) return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block) ?: return@launch
      if (!RunMapping.isRunning(status) || status.paused) return@launch
      if (status.restOnly) return@launch
      val format = record()?.plan?.blocks?.getOrNull(block)?.format ?: return@launch
      if (!TimerEngine.supports(format)) return@launch
      savedState.remove<Int>(KEY_METCON_OFFERED)
      setRounds(block, 0)
      timer.startBlock(workoutId, block, format, spec)
    }
  }

  /** Ends a running for_time block before its cap (F7). */
  fun finishEarly() {
    viewModelScope.launch {
      val block = currentBlock.value ?: return@launch
      val format = record()?.plan?.blocks?.getOrNull(block)?.format ?: return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block)
      if (format == BlockFormat.ForTime && RunMapping.isRunning(status)) timer.finish()
    }
  }

  /** One tap logs the planned set as done and starts the rest after it (F8). */
  fun tapSet(row: SetRowUi) {
    val key = row.itemIndex to row.setIndex
    if (row.done || key in pendingSets) return
    pendingSets += key
    viewModelScope.launch {
      try {
        val record = record() ?: return@launch
        val block = currentBlock.value ?: return@launch
        if (!isPlannedSet(record, block, row)) return@launch
        if (record.setLogs.any { it.matches(block, row) && it.done }) return@launch
        val logged = write {
          workouts.logSet(workoutId, row.toLog(block, row.plannedKg, row.plannedReps))
        }
        if (!logged) return@launch
        // Another tap may have written while this one waited for the write mutex. Decide from the
        // fresh facts, otherwise the last set of the block could start a rest after all.
        val fresh = record() ?: return@launch
        val planBlock = fresh.plan.blocks[block]
        val done =
          fresh.setLogs
            .filter { it.blockIndex == block && it.done }
            .map { it.itemIndex to it.setIndex }
            .toSet()
        val hasOpenSet = planBlock.items.anyOpenSet(done)
        val restSec = planBlock.items[row.itemIndex].restSec ?: 0
        if (hasOpenSet && restSec > 0) timer.startRest(workoutId, block, restSec)
      } finally {
        pendingSets -= key
      }
    }
  }

  /** A long press opens the editor with the logged values, or the plan when nothing is logged. */
  fun openSetEdit(row: SetRowUi) {
    mutableSheet.value =
      RunSheet.SetEdit(
        row,
        SetEditState(row.loggedKg ?: row.plannedKg, row.loggedReps ?: row.plannedReps),
      )
  }

  fun onSetEditEvent(event: SetEditEvent) {
    mutableSheet.update { current ->
      val open = current as? RunSheet.SetEdit ?: return@update current
      open.copy(draft = SetEditReducer.reduce(open.draft, event))
    }
  }

  /** Saves the edited values as a done set; the sheet closes only after a successful write. */
  fun editSet(row: SetRowUi, kg: Double?, reps: Int?) {
    viewModelScope.launch {
      val open = mutableSheet.value as? RunSheet.SetEdit ?: return@launch
      if (open.row.itemIndex != row.itemIndex || open.row.setIndex != row.setIndex) return@launch
      val record = record() ?: return@launch
      val block = currentBlock.value ?: return@launch
      if (!isPlannedSet(record, block, row)) return@launch
      if (write { workouts.logSet(workoutId, row.toLog(block, kg, reps)) }) {
        mutableSheet.update { if (it is RunSheet.SetEdit) null else it }
      }
    }
  }

  fun onMetconEvent(event: MetconResultEvent) {
    mutableSheet.update { current ->
      val open = current as? RunSheet.Metcon ?: return@update current
      open.copy(draft = MetconResultReducer.reduce(open.draft, event))
    }
  }

  fun saveMetcon(result: MetconResult) {
    viewModelScope.launch {
      val open = mutableSheet.value as? RunSheet.Metcon ?: return@launch
      if (open.draft.blockIndex != result.blockIndex) return@launch
      val record = record() ?: return@launch
      if (result.blockIndex !in record.plan.blocks.indices) return@launch
      if (write { workouts.saveMetconResult(workoutId, result) }) {
        mutableSheet.update { if (it is RunSheet.Metcon) null else it }
      }
    }
  }

  /**
   * One event entry point for every host action. Menu actions are handled here; the Adjust sheet
   * and its nested editors go to [adjustControl], which owns their drafts and writes.
   */
  fun onAdjustEvent(event: RunAdjustEvent) {
    when (event) {
      RunAdjustEvent.Restart -> restart()
      RunAdjustEvent.CancelWorkout -> cancelWorkout()
      else -> adjustControl.onEvent(event)
    }
  }

  /**
   * Reopens this workout at block 0 (#372). Facts and completed blocks are dropped by the
   * repository; the timer (and its service), the snapshot and the saved run counters are dropped
   * here so nothing from the interrupted attempt survives into the new one.
   */
  private fun restart() {
    viewModelScope.launch {
      if (
        !write {
          workouts.restart(workoutId)
          // The repository leaves a reopened workout generated; stamp a fresh start so facts can be
          // logged again without recreating the screen.
          workouts.start(workoutId)
        }
      ) {
        return@launch
      }
      stopTimerAndClearSnapshot()
      mutableSheet.value = null
      setRounds(0, 0)
      savedState.remove<Int>(KEY_METCON_OFFERED)
      currentBlock.value = 0
    }
  }

  /** Cancels the workout and leaves the run through the same navigation event as Finish (#372). */
  private fun cancelWorkout() {
    viewModelScope.launch {
      if (!write { workouts.cancel(workoutId) }) return@launch
      stopTimerAndClearSnapshot()
      mutableSheet.value = null
      navigation.send(RunEvent.OpenSummary(workoutId))
    }
  }

  private fun stopTimerAndClearSnapshot() {
    timer.stop()
    timer.clearSnapshot()
  }

  /** Marks the block done, stops its timer and moves on; the last block opens the summary (F8). */
  fun nextBlock() {
    if (advancing) return
    advancing = true
    viewModelScope.launch {
      try {
        val record = record() ?: return@launch
        val block = currentBlock.value ?: return@launch
        if (!write { workouts.markBlockCompleted(workoutId, block) }) return@launch
        timer.stop()
        mutableSheet.value = null
        if (block >= record.plan.blocks.lastIndex) {
          navigation.send(RunEvent.OpenSummary(workoutId))
        } else {
          setRounds(block + 1, 0)
          currentBlock.value = block + 1
        }
      } finally {
        advancing = false
      }
    }
  }

  private fun errorData() = RunData(RunScreenState.Error(text(R.string.run_error)), emptyList())

  /**
   * Opens the result sheet once per finished metcon run. An already open sheet keeps the offer
   * waiting until it closes. A timed non-metcon block (a warmup with intervals, for example) has no
   * result to log, so its finish never offers the sheet. The offered block is saved, so neither a
   * dismissal nor a recreated ViewModel brings the sheet back for the same run.
   */
  private fun offerMetconResult(
    record: WorkoutRecord,
    block: Int,
    status: TimerStatus?,
    sheet: RunSheet?,
  ) {
    val finished =
      RunMapping.relevant(status, workoutId, block)?.takeIf {
        !it.restOnly && it.state.phase == TimerPhase.Finished
      }
    val target =
      record.plan.blocks.getOrNull(block)?.let { planBlock ->
        if (planBlock.kind != BlockKind.Metcon) null
        else metconModeOf(planBlock.format)?.let { mode -> planBlock to mode }
      }
    val alreadyOffered = savedState.get<Int>(KEY_METCON_OFFERED) == block || sheet != null
    if (finished == null || target == null || alreadyOffered) return
    val (planBlock, mode) = target
    savedState[KEY_METCON_OFFERED] = block
    mutableSheet.value =
      RunSheet.Metcon(
        MetconResultState(
          blockIndex = block,
          mode = mode,
          timeCapSec = planBlock.timer.timeCapSec,
          rounds = rounds.value.coerceAtMost(MetconResultState.MAX_ROUNDS),
          extraReps = 0,
          timeSec = 0,
          cappedOut = finished.state.finishReason == FinishReason.TimeCap,
        ),
      )
  }

  /** Item and set must exist in the current plan, so a stale row never writes a foreign fact. */
  private fun isPlannedSet(record: WorkoutRecord, block: Int, row: SetRowUi): Boolean {
    val planBlock = record.plan.blocks.getOrNull(block)?.takeIf { it.format == BlockFormat.Sets }
    val sets = planBlock?.items?.getOrNull(row.itemIndex)?.sets ?: 0
    return row.setIndex in 0 until sets
  }

  private fun setRounds(block: Int, value: Int) {
    savedState[KEY_ROUNDS_BLOCK] = block
    savedState[KEY_ROUNDS] = value
    rounds.value = value
  }

  private suspend fun record(): WorkoutRecord? = workouts.observe(workoutId).first()

  /** Runs one repository write; a failure leaves the screen as it was and reports false. */
  private suspend fun write(action: suspend () -> Unit): Boolean = writeEdit {
    action()
    true
  }

  /** Same gate for edits whose own rules decide whether a write happened. */
  private suspend fun writeEdit(action: suspend () -> Boolean): Boolean = writes.withLock {
    try {
      action()
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      false
    }
  }

  private companion object {
    const val STOP_TIMEOUT_MS = 5_000L
    const val KEY_ROUNDS = "run_rounds"
    const val KEY_ROUNDS_BLOCK = "run_rounds_block"
    const val KEY_METCON_OFFERED = "run_metcon_offered"
  }
}

/** True while at least one planned set of the block is still not marked done. */
private fun List<Item>.anyOpenSet(done: Set<Pair<Int, Int>>): Boolean = indices.any { itemIndex ->
  (0 until (this[itemIndex].sets ?: 0)).any { (itemIndex to it) !in done }
}

private fun SetLog.matches(block: Int, row: SetRowUi): Boolean =
  blockIndex == block && itemIndex == row.itemIndex && setIndex == row.setIndex

private fun SetRowUi.toLog(block: Int, kg: Double?, reps: Int?): SetLog =
  SetLog(block, itemIndex, setIndex, kg = kg, reps = reps, timeSec = null, done = true)
