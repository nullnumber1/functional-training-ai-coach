package com.nullnumber1.aifit.features.workout.run.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.log.MetconInputMode
import com.nullnumber1.aifit.features.workout.log.MetconResultEvent
import com.nullnumber1.aifit.features.workout.log.MetconResultReducer
import com.nullnumber1.aifit.features.workout.log.MetconResultState
import com.nullnumber1.aifit.features.workout.log.RunLogEvent
import com.nullnumber1.aifit.features.workout.log.RunLogReducer
import com.nullnumber1.aifit.features.workout.log.RunLogState
import com.nullnumber1.aifit.features.workout.log.SetEditEvent
import com.nullnumber1.aifit.features.workout.log.SetEditReducer
import com.nullnumber1.aifit.features.workout.log.SetEditState
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import com.nullnumber1.aifit.features.workout.log.metconModeOf
import com.nullnumber1.aifit.features.workout.model.PlanEditor
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import java.util.Locale
import kotlin.math.abs
import kotlin.time.Clock
import kotlin.time.Duration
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
  /**
   * The app language for numbers in editable drafts. The host passes the configuration locale: the
   * process default does not follow a language chosen in the app.
   */
  private val locale: () -> Locale = { Locale.getDefault() },
) : ViewModel() {

  private val editor = PlanEditor(workouts, clock)
  private val currentBlock = MutableStateFlow<Int?>(null)
  /** Null when no block is current, including the state where every block is completed. */
  internal val currentBlockIndex: StateFlow<Int?> = currentBlock.asStateFlow()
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
  /** False until the first record places the run; a null block afterwards means all completed. */
  private val initialized = MutableStateFlow(false)
  /**
   * Placement of the run inside the plan. Keeping the flag in a flow matters: on a fresh instance
   * with every block completed the block stays null, so only the flag change drives the screen out
   * of Loading.
   */
  private val placement: StateFlow<Pair<Int?, Boolean>> =
    combine(currentBlock, initialized) { block, placed -> block to placed }
      .stateIn(viewModelScope, SharingStarted.Eagerly, null to false)
  /** Previous block list, kept to tell a plan edit from a simple fact or timer update. */
  private var previousBlocks: List<Block>? = null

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
        placement,
        rounds,
      ) { record, catalog, status, position, counted ->
        val (exercises, texts) = catalog
        val (block, placed) = position
        when {
          record == null || record.plan.blocks.isEmpty() -> errorData()
          !placed -> RunData(RunScreenState.Loading, emptyList())
          block == null -> {
            // Every block was completed, or an edit removed the last uncompleted one. Show the
            // finished plan, but offer neither a timer nor a next block: only Finish workout.
            val last = record.plan.blocks.lastIndex
            allCompletedData(
              buildRunData(record, exercises, texts, null, last, counted, workoutId),
            )
          }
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
      previousBlocks = record.plan.blocks
      if (record.plan.blocks.isNotEmpty()) {
        // A completed block is never current: a fresh instance with every block done must show the
        // finish-only state, not a completed block with a ready clock and Start (#21).
        val block = RunMapping.firstOpenBlock(record)
        if (block != null && savedState.get<Int>(KEY_ROUNDS_BLOCK) != block) setRounds(block, 0)
        currentBlock.value = block
      }
      initialized.value = true
    }
    viewModelScope.launch {
      // Adjust, rework and any other plan replacement can remove or shift the current block. The
      // timer belongs to a block index, so it must be stopped before that index is reused (#21).
      workouts
        .observe(workoutId)
        .catch { emit(null) }
        .collect { current ->
          val blocks = current?.plan?.blocks ?: return@collect
          if (blocks.isEmpty()) return@collect
          val before = previousBlocks
          previousBlocks = blocks
          if (before != null) reconcilePlan(before, blocks, current.completedBlocks)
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
   * Starts the planned rest of the current exercise through the timer controller (F8). No fact is
   * written: the dose comes from the plan and the actual result is collected in the debrief. A
   * second tap while a rest is running and an item without a rest are both ignored.
   */
  private fun startRest() {
    viewModelScope.launch {
      val run = (state.value as? RunScreenState.Ready)?.run ?: return@launch
      val block = currentBlock.value ?: return@launch
      val restSec = run.restSec?.takeIf { it > 0 } ?: return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block)
      if (status != null && RunMapping.isRunning(status) && status.state.phase == TimerPhase.Rest) {
        return@launch
      }
      timer.startRest(workoutId, block, restSec)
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

  /**
   * Re-anchors the run after a plan replacement. A dose or timer edit keeps the block count and is
   * handled where it was made. A count change alone is not a move: appending after the current
   * block or deleting a later one leaves that block at the same index, so its position and timer
   * are left alone. Any timer status of this workout, running, paused or finished, is dropped once
   * the block it was recorded for moved or disappeared (#21): the block that now owns that index
   * starts with a clean timer, and sound, notification, auto-advance or a finished clock never
   * carry over to it. An uncompleted block that shifted keeps its position through its identity but
   * is not restarted; a completed block is never an anchor, even when its identity matches. A
   * deleted block hands over to the nearest uncompleted block, or to the all-completed state when
   * none is left.
   */
  private fun reconcilePlan(before: List<Block>, after: List<Block>, completed: Set<Int>) {
    // A dose or timer edit keeps the block count and is handled where it was made.
    if (before.size == after.size) return
    val status = timer.status.value?.takeIf { it.workoutId == workoutId }
    if (status != null && !sameBlockAt(before, after, status.blockIndex)) timer.stop()
    // The metcon offer key is cleared only where a timer actually starts (startPause, timer edit,
    // restart): an unrelated plan edit must not bring back a result the owner already dismissed.
    val previous = currentBlock.value
    if (previous != null && !sameBlockAt(before, after, previous)) {
      reanchor(before, after, completed, previous)
    }
  }

  /** Moves the run off a block that moved or disappeared; see [reconcilePlan]. */
  private fun reanchor(
    before: List<Block>,
    after: List<Block>,
    completed: Set<Int>,
    previous: Int,
  ) {
    // An uncompleted block before the current one was removed: keep that same block at its new
    // index. Equal content can also exist elsewhere, and a completed block with the same identity
    // must never become current, so match only uncompleted positions and prefer the nearest one.
    val identity = before.getOrNull(previous)?.identity()
    val shifted = identity?.let { id ->
      after.indices
        .filter { it != previous && it !in completed && after[it].identity() == id }
        .minByOrNull { abs(it - previous) }
    }
    val anchor = previous.coerceAtMost(after.lastIndex).coerceAtLeast(0)
    val target =
      shifted ?: after.indices.filter { it !in completed }.minByOrNull { abs(it - anchor) }
    currentBlock.value = target
    // Rounds counted for the moved or removed block do not belong to the block now current.
    if (target != null) setRounds(target, 0)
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

  /**
   * One tap logs the planned set as done and starts the rest after it. On a run line the same tap
   * logs prescription distance and time as the fact (F8, F18).
   */
  fun tapSet(row: SetRowUi) {
    val key = row.itemIndex to row.setIndex
    if (row.done || key in pendingSets) return
    pendingSets += key
    viewModelScope.launch {
      try {
        val record = record() ?: return@launch
        val block = currentBlock.value ?: return@launch
        if (row.isRun) {
          // A prescription missing distance or time cannot be logged as planned: let the row open
          // the same editor a long press would, already filled with whatever the plan provides.
          if (row.runLog(block) == null) openSetEdit(row) else tapRun(row, record, block)
          return@launch
        }
        if (!isPlannedSet(record, block, row)) return@launch
        if (record.setLogs.any { it.matches(block, row) && it.done }) return@launch
        val logged = write {
          workouts.logSet(workoutId, row.toLog(block, row.plannedKg, row.plannedReps))
        }
        if (!logged) return@launch
        // Another tap may have written while this one waited for the write mutex. Decide from the
        // fresh facts, otherwise the last set of the block could start a rest after all.
        val fresh = record() ?: return@launch
        startRestAfter(fresh, block, row)
      } finally {
        pendingSets -= key
      }
    }
  }

  /** A long press opens the editor with the logged values, or the plan when nothing is logged. */
  fun openSetEdit(row: SetRowUi) {
    mutableSheet.value =
      if (row.isRun) RunSheet.RunEdit(row, RunLogState.from(row, locale()))
      else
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
      val open = mutableSheet.value
      val record = record() ?: return@launch
      val block = currentBlock.value ?: return@launch
      if (row.isRun) {
        saveRunEdit(row, open as? RunSheet.RunEdit ?: return@launch, record, block)
        return@launch
      }
      val set = open as? RunSheet.SetEdit ?: return@launch
      if (set.row.itemIndex != row.itemIndex || set.row.setIndex != row.setIndex) return@launch
      if (!isPlannedSet(record, block, row)) return@launch
      if (write { workouts.logSet(workoutId, row.toLog(block, kg, reps)) }) {
        mutableSheet.update { if (it is RunSheet.SetEdit) null else it }
      }
    }
  }

  private fun applyRunLogEvent(event: RunLogEvent) {
    mutableSheet.update { current ->
      val open = current as? RunSheet.RunEdit ?: return@update current
      open.copy(draft = RunLogReducer.reduce(open.draft, event))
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
      RunAdjustEvent.Rest -> startRest()
      RunAdjustEvent.Restart -> restart()
      RunAdjustEvent.CancelWorkout -> cancelWorkout()
      is RunAdjustEvent.RunLogChanged -> applyRunLogEvent(event.event)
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
      timer.stop()
      timer.clearSnapshot()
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
      timer.stop()
      timer.clearSnapshot()
      mutableSheet.value = null
      navigation.send(RunEvent.OpenSummary(workoutId))
    }
  }

  /** Marks the block done, stops its timer and moves on; the last block opens the summary (F8). */
  fun nextBlock() {
    if (advancing) return
    advancing = true
    viewModelScope.launch {
      try {
        val record = record() ?: return@launch
        val block =
          currentBlock.value
            ?: run {
              // An edit removed the last uncompleted block: there is nothing left to mark done.
              navigation.send(RunEvent.OpenSummary(workoutId))
              return@launch
            }
        // A run session advances without a hand-entered log (F8, F18): its distance and time come
        // from the debrief, so no result sheet blocks the way to the summary.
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
   * All blocks are done: the plan still feeds the header and the positions, but the run no longer
   * offers a clock, round counting or a next block. The primary toolbar action finishes the
   * workout.
   */
  private fun allCompletedData(base: RunData): RunData {
    val run = (base.screen as RunScreenState.Ready).run
    return RunData(
      RunScreenState.Ready(
        run.copy(
          timer = null,
          timerAvailable = false,
          canCountRounds = false,
          canFinishEarly = false,
          isLastBlock = true,
          isFinished = true,
          remainingMinutes = null,
          itemIndex = null,
          restSec = null,
        ),
      ),
      base.rows,
    )
  }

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
    if (record.isRunSession()) {
      // A free run has no prescribed distance or time: ask for the manual fact instead of a metcon
      // result, and finish the session once it is saved (F18).
      offerRunLog(block, elapsedWorkSeconds(finished.state.totalElapsed))
      return
    }
    val (planBlock, mode) = target
    // A for_time result has no rounds to count, so prefill the work time the timer measured:
    // totalElapsed minus the start countdown. A run that reached its cap prefills the planned cap;
    // every other mode keeps its fields untouched.
    val timeSec =
      when {
        mode != MetconInputMode.Time -> 0
        finished.state.finishReason == FinishReason.TimeCap ->
          (planBlock.timer.timeCapSec ?: 0).coerceAtMost(MetconResultState.MAX_TIME_SEC)
        else ->
          (finished.state.totalElapsed - TimerEngine.COUNTDOWN)
            .coerceAtLeast(Duration.ZERO)
            .inWholeSeconds
            .coerceAtMost(MetconResultState.MAX_TIME_SEC.toLong())
            .toInt()
      }
    savedState[KEY_METCON_OFFERED] = block
    mutableSheet.value =
      RunSheet.Metcon(
        MetconResultState(
          blockIndex = block,
          mode = mode,
          timeCapSec = planBlock.timer.timeCapSec,
          rounds = rounds.value.coerceAtMost(MetconResultState.MAX_ROUNDS),
          extraReps = 0,
          timeSec = timeSec,
          cappedOut = finished.state.finishReason == FinishReason.TimeCap,
        ),
      )
  }

  /** Work time of a finished clock, without the start countdown, as whole seconds. */
  private fun elapsedWorkSeconds(totalElapsed: Duration): Int =
    (totalElapsed - TimerEngine.COUNTDOWN)
      .coerceAtLeast(Duration.ZERO)
      .inWholeSeconds
      .coerceAtMost(Int.MAX_VALUE.toLong())
      .toInt()

  /** Empty run entry of one finished session; the fact is always entered by the owner (F18). */
  private fun offerRunLog(block: Int, elapsedSec: Int) {
    savedState[KEY_METCON_OFFERED] = block
    mutableSheet.value =
      RunSheet.RunEdit(
        SetRowUi(
          itemIndex = 0,
          setIndex = 0,
          exerciseName = "",
          plannedKg = null,
          plannedReps = null,
          loggedKg = null,
          loggedReps = null,
          done = false,
          isRun = true,
          blockIndex = block,
        ),
        RunLogState.freeRun(block, elapsedSec, locale()),
      )
  }

  /** Logs a run round; sets-like blocks also start the rest after the round. */
  private suspend fun tapRun(row: SetRowUi, record: WorkoutRecord, block: Int) {
    val written = logRunAsPlanned(record, block, row, workouts, workoutId, ::write)
    val fresh = if (written) record() else null
    if (fresh != null && fresh.plan.blocks.getOrNull(block)?.format == BlockFormat.Sets) {
      startRestAfter(fresh, block, row)
    }
  }

  /** Rest follows a set only while another planned set of the same block is still open. */
  private fun startRestAfter(record: WorkoutRecord, block: Int, row: SetRowUi) {
    val done =
      record.setLogs
        .filter { it.blockIndex == block && it.done }
        .map { it.itemIndex to it.setIndex }
        .toSet()
    val planBlock = record.plan.blocks[block]
    val hasOpenSet = planBlock.items.anyOpenSet(done)
    val restSec = planBlock.items[row.itemIndex].restSec ?: 0
    if (hasOpenSet && restSec > 0) timer.startRest(workoutId, block, restSec)
  }

  /** Writes the run draft only while the sheet still matches an open round of the plan. */
  private suspend fun saveRunEdit(
    row: SetRowUi,
    open: RunSheet.RunEdit,
    record: WorkoutRecord,
    block: Int,
  ) {
    val matches = open.row.itemIndex == row.itemIndex && open.row.setIndex == row.setIndex
    val log =
      if (matches && isPlannedRun(record, block, row)) {
        open.draft.toLog()?.copy(blockIndex = block)
      } else {
        null
      }
    if (log == null || !write { workouts.logSet(workoutId, log) }) return
    mutableSheet.value = null
    if (record.isRunSession()) {
      // The run log is the last step before the summary; the block is marked done so the session
      // enters history with its place and the logged fact (F18, F10).
      if (!write { workouts.markBlockCompleted(workoutId, block) }) return
      timer.stop()
      navigation.send(RunEvent.OpenSummary(workoutId))
    }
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

/** A stale or edited-away run round never writes a fact into the current block. */
private fun isPlannedRun(record: WorkoutRecord, block: Int, row: SetRowUi): Boolean {
  val planBlock = record.plan.blocks.getOrNull(block)
  val item = planBlock?.items?.getOrNull(row.itemIndex)
  val rounds = if (planBlock != null && item != null) RunMapping.logRounds(planBlock, item) else 0
  return row.isRun && row.setIndex in 0 until rounds
}

/** Logs the planned distance and time of one run round under the shared write gate. */
private suspend fun logRunAsPlanned(
  record: WorkoutRecord,
  block: Int,
  row: SetRowUi,
  workouts: WorkoutRepository,
  workoutId: String,
  write: suspend (suspend () -> Unit) -> Boolean,
): Boolean {
  val allowed =
    isPlannedRun(record, block, row) && record.setLogs.none { it.matches(block, row) && it.done }
  val log = if (allowed) row.runLog(block) else null
  return log != null && write { workouts.logSet(workoutId, log) }
}

/**
 * What ties a run position to a block across plan edits: its kind, format, note and exercise order.
 * Dose and timer edits keep the block, so a running timer is not stopped by them. Identity is
 * compared only after an edit that changes the block count; same-count edits keep the position.
 */
private data class BlockIdentity(
  val kind: BlockKind,
  val format: BlockFormat,
  val note: String?,
  val exercises: List<String?>,
)

/**
 * True when [index] holds the same block before and after a count-changing edit. Every block up to
 * it must keep its identity: two blocks with equal content are legal, so an earlier deletion can
 * move an identical twin into the index, and that twin must not inherit the removed block's timer.
 */
private fun sameBlockAt(before: List<Block>, after: List<Block>, index: Int): Boolean =
  index in before.indices &&
    index in after.indices &&
    (0..index).all { before[it].identity() == after[it].identity() }

private fun Block.identity(): BlockIdentity =
  BlockIdentity(kind, format, note, items.map { it.exerciseId ?: it.newExercise?.name })

/** True while at least one planned set of the block is still not marked done. */
private fun List<Item>.anyOpenSet(done: Set<Pair<Int, Int>>): Boolean = indices.any { itemIndex ->
  (0 until (this[itemIndex].sets ?: 0)).any { (itemIndex to it) !in done }
}

private fun SetLog.matches(block: Int, row: SetRowUi): Boolean =
  blockIndex == block && itemIndex == row.itemIndex && setIndex == row.setIndex

private fun SetRowUi.toLog(block: Int, kg: Double?, reps: Int?): SetLog =
  SetLog(block, itemIndex, setIndex, kg = kg, reps = reps, timeSec = null, done = true)

/** A tap takes the planned distance and time as the fact, or the earlier edited values. */
private fun SetRowUi.runLog(block: Int): SetLog? {
  val distance = loggedDistanceM ?: plannedDistanceM
  val time = loggedTimeSec ?: plannedTimeSec
  return when {
    distance == null || time == null -> null
    distance <= 0 || time <= 0 -> null
    else ->
      SetLog(
        block,
        itemIndex,
        setIndex,
        kg = null,
        reps = null,
        timeSec = time,
        done = true,
        distanceM = distance,
      )
  }
}
