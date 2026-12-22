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
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.log.SetRowUi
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
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One combined snapshot: the screen state, the set-table rows and the current paging context. */
internal data class RunData(
  val screen: RunScreenState,
  val rows: List<SetRowUi>,
  val paging: PagingContext? = null,
)

/** What the owner needs to decide whether a reported exercise page may be shown. */
internal data class PagingContext(
  val block: Int,
  val plan: Block,
  val done: Set<Pair<Int, Int>>,
)

/** One-off navigation from the run screen. */
sealed interface RunEvent {
  data class OpenSummary(val id: String) : RunEvent
}

/**
 * Hosts the F6/F7/F8 run: the current block, its timer through [WorkoutTimerController] and the
 * move to the next block. No fact is entered during the workout: a finished timer saves its
 * measured result as a draft. Facts are written only through [workouts], whose repository enforces
 * the frozen-block rules (D19); this class keeps no copy of them.
 *
 * The block position and the logged facts come from the database, the timer from its own snapshot,
 * and the round counter from [runProgress], so the screen survives rotation and process death. The
 * counter also survives leaving the screen, because the timer keeps running without it. All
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
  private val clock: Clock = Clock.System,
  /** Optional dictation engine: when absent the Adjust feedback field has no microphone (F11). */
  private val dictation: Dictation? = null,
  private val speechModels: SpeechModelManager? = null,
  appScope: CoroutineScope,
  /**
   * Kept in the host contract: the run screen no longer edits locale-formatted drafts, and the
   * debrief reads its own locale when it writes facts. No run action uses this value.
   */
  // Kept in the host contract; no run action reads it after logging was removed.
  @Suppress("UNUSED_PARAMETER") locale: () -> Locale = { Locale.getDefault() },
  /**
   * Counted rounds and the stored-draft marker of the active timer run. A host whose timer outlives
   * this screen must pass a store that does too, or leaving the screen loses the count (#620).
   */
  private val runProgress: RunProgressStore = SavedStateRunProgressStore(savedState, workoutId),
) : ViewModel() {

  private val editor = PlanEditor(workouts, clock)

  /**
   * Block anchor, placement flag and counted rounds in one value. A block switch is a single
   * update, so no intermediate screen state can pair the next block's Rest action with the previous
   * block's rounds or facts (#233).
   */
  private data class RunPosition(
    val block: Int?,
    val placed: Boolean,
    val rounds: Int,
    val roundsBlock: Int?,
    /** Manually selected hero page; null means the automatic position. */
    val item: Int? = null,
    /** Finished rests per item of the current Sets block, the pager's progress signal (#439). */
    val rests: RestCounts = RestCounts(),
  )

  private val restStore = RestProgressStore(savedState)
  /** Mirror of the saved rest counts and pending rest; always written through [setRestProgress]. */
  private var restProgress: RestProgress = restStore.load()

  private val position =
    MutableStateFlow(
      ownProgress().let { kept ->
        RunPosition(
          block = null,
          placed = false,
          rounds = kept?.rounds ?: 0,
          roundsBlock = kept?.block,
          item = null,
          rests = restProgress.counts,
        )
      },
    )
  /** Null when no block is current, including the state where every block is completed. */
  internal val currentBlockIndex: StateFlow<Int?> =
    position.map { it.block }.stateIn(viewModelScope, SharingStarted.Eagerly, null)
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
      currentBlock = { position.value.block },
      onTimerChanged = ::restartTimerForEdit,
    )
  private var advancing = false
  /**
   * Timer run given up by the last Start or Restart. The controller applies commands later than it
   * accepts them, so this run may still be reported as Finished; that finish must not be stored as
   * the result of the run that replaces it (#621).
   */
  private var replacedRun: Long? = null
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
        position,
      ) { record, catalog, status, place ->
        val (exercises, texts) = catalog
        val block = place.block
        val placed = place.placed
        val counted = place.rounds
        when {
          record == null || record.plan.blocks.isEmpty() -> errorData()
          !placed -> RunData(RunScreenState.Loading, emptyList())
          block == null -> {
            // Every block was completed, or an edit removed the last uncompleted one. Show the
            // finished plan, but offer neither a timer nor a next block: only Finish workout.
            val last = record.plan.blocks.lastIndex
            allCompletedData(
              buildRunData(
                record,
                exercises,
                texts,
                null,
                last,
                counted,
                workoutId,
                manualItemIndex = place.item,
                restCounts = place.rests,
              ),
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
              manualItemIndex = place.item,
              restCounts = place.rests,
            )
        }
      }
      .catch { emit(errorData()) }
      .stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
        initialValue = RunData(RunScreenState.Loading, emptyList()),
      )

  /** Set once when the start was refused because another workout is in progress. */
  private val refused = MutableStateFlow(false)

  /** Loading until the first record arrives, error for a missing, unreadable or refused workout. */
  val state: StateFlow<RunScreenState> =
    viewData
      .combine(refused) { data, startRefused ->
        if (startRefused) RunScreenState.Error(text(CoreUiR.string.workout_in_progress_first))
        else data.screen
      }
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

  /** One-shot messages of dictation (F11) and of dropped edits the Route shows as a snackbar. */
  val messageEvents: Flow<PreviewMessage> =
    merge(dictationControl.messageEvents, adjustControl.messageEvents)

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
      if (record.status == WorkoutStatus.Generated && !write { workouts.start(workoutId) }) {
        // The timer and its notification belong to the other workout: with no block placed, no
        // action of this screen can reach them (F7).
        if (otherInProgress()) {
          refused.value = true
          return@launch
        }
      }
      previousBlocks = record.plan.blocks
      if (record.plan.blocks.isNotEmpty()) {
        // A completed block is never current: a fresh instance with every block done must show the
        // finish-only state, not a completed block with a ready clock and Start (#21).
        val block = RunMapping.firstOpenBlock(record)
        if (block != null && position.value.roundsBlock != block) {
          resetRounds(block)
          clearShownItem()
        }
        // Rest counts and a pending rest belong to their block: a run reopened at another block
        // starts that block from its first item.
        val kept =
          RestProgress(
            restProgress.counts.takeIf { it.block == block } ?: RestCounts(),
            restProgress.pending?.takeIf { it.block == block },
          )
        if (kept != restProgress) setRestProgress(kept)
        val restored =
          savedState.get<Int>(KEY_ITEM)?.takeIf { savedState.get<Int>(KEY_ITEM_BLOCK) == block }
        position.update { it.copy(block = block, item = restored) }
      }
      position.update { it.copy(placed = true) }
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
      // The rest timer reports a finished rest whether it ran out, was skipped on this screen or
      // was skipped from the notification, which calls the runtime directly (#439).
      timer.status.collect(::countFinishedRest)
    }
    viewModelScope.launch {
      // A finished timer keeps its measured result regardless of which sheet is open: the run
      // screen never asks for a result, so nothing here depends on the sheet state.
      combine(
          timer.status,
          position,
          workouts.observe(workoutId).catch { emit(null) },
        ) { status, place, record ->
          Triple(status, place.block, record)
        }
        .collect { (status, block, record) ->
          if (block != null && record != null) saveTimerDraft(block, status)
        }
    }
  }

  private suspend fun otherInProgress(): Boolean =
    try {
      val next = workouts.observeNext().first()
      next?.status == WorkoutStatus.InProgress && next.id != workoutId
    } catch (cancellation: CancellationException) {
      throw cancellation
    } catch (_: Exception) {
      false
    }

  /** Starts the block timer, pauses it or resumes it; a finished run starts again (F7). */
  fun startPause() {
    viewModelScope.launch {
      val record = record() ?: return@launch
      val block = position.value.block ?: return@launch
      val planBlock = record.plan.blocks.getOrNull(block) ?: return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block)
      when {
        RunMapping.isRunning(status) && status?.paused == true -> timer.resume()
        RunMapping.isRunning(status) -> timer.pause()
        TimerEngine.supports(planBlock.format) -> {
          beginRun(block)
          timer.startBlock(workoutId, block, planBlock.format, planBlock.timer)
        }
        else -> Unit
      }
    }
  }

  /**
   * Counts a finished round by hand. A Ready block has no timer yet, and a finished timer has
   * already saved its draft, so neither may change the count — a late tap must never add a round to
   * a run that did not start (or that is already over).
   */
  fun roundTap() {
    viewModelScope.launch {
      val block = position.value.block ?: return@launch
      val format = record()?.plan?.blocks?.getOrNull(block)?.format ?: return@launch
      if (!RunMapping.countsRounds(format)) return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block)
      if (!RunMapping.isRunning(status)) return@launch
      setRounds(block, position.value.rounds + 1)
    }
  }

  /**
   * Starts the planned rest of the current exercise through the timer controller (F8). No fact is
   * written: the dose comes from the plan and the actual result is collected in the debrief. A
   * second tap while a rest is running and an item without a rest are both ignored. The rest is
   * remembered with the item shown now, so it counts for that item even after a swipe (#439).
   */
  private fun startRest() {
    viewModelScope.launch {
      val run = (state.value as? RunScreenState.Ready)?.run ?: return@launch
      val block = position.value.block ?: return@launch
      val restSec = run.restSec?.takeIf { it > 0 } ?: return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block)
      if (status != null && RunMapping.isRunning(status) && status.state.phase == TimerPhase.Rest) {
        return@launch
      }
      val item = run.itemIndex
      if (item != null) {
        val counts = restProgress.counts.takeIf { it.block == block } ?: RestCounts(block)
        val started = clock.now().toEpochMilliseconds()
        // The run shown now may leave a Finished status behind; that one is not this rest, while
        // the run this tap starts is.
        val priorRun = timer.status.value?.startedAtNanos
        val pending =
          PendingRest(
            block = block,
            item = item,
            startedAtMs = started,
            priorRunStartedAtNanos = priorRun,
          )
        setRestProgress(RestProgress(counts, pending))
      }
      timer.startRest(workoutId, block, restSec)
    }
  }

  /**
   * Counts the pending rest once when the rest timer of its block reports Finished: it ran out, or
   * Skip was tapped here or in the notification. A rest ended by stopping the timer never reaches
   * Finished, and every place that stops it drops the pending rest. A Finished status of the run
   * that was shown when Rest was tapped never counts, whether the process died before or after the
   * first Running status; a Finished status of any other run is this rest and counts once, also
   * after process death. When the count completes the shown item, a manual page on it is dropped
   * and the pager moves to the first item with rests left.
   */
  private suspend fun countFinishedRest(status: TimerStatus?) {
    val pending = restProgress.pending
    val rest =
      pending?.let { RunMapping.relevant(status, workoutId, it.block) }?.takeIf { it.restOnly }
    val staleRun = rest?.startedAtNanos == pending?.priorRunStartedAtNanos
    when {
      pending == null || rest == null -> Unit
      rest.state.phase != TimerPhase.Finished ->
        if (!pending.armed) setRestProgress(restProgress.copy(pending = pending.copy(armed = true)))
      pending.armed || !staleRun ->
        consumeRest(pending, record()?.plan?.blocks?.getOrNull(pending.block))
    }
  }

  /** Adds the finished [pending] rest to its item; see [countFinishedRest]. */
  private fun consumeRest(pending: PendingRest, plan: Block?) {
    // A new rest, a block change or a restart may have replaced it while the record was read.
    if (restProgress.pending != pending) return
    val counted = plan?.let { countRest(restProgress.counts, pending.block, it, pending.item) }
    setRestProgress(RestProgress(counted?.counts ?: restProgress.counts, pending = null))
    val place = position.value
    if (counted?.completed == true && place.block == pending.block && place.item == pending.item) {
      clearShownItem()
    }
  }

  /**
   * Ends the current rest through the same controller command the notification Skip sends. Only a
   * running rest can be skipped: a late tap must not cut short a block timer. The rest-only timer
   * finishes without saving a result, so the Rest action of the same item returns.
   */
  fun skipRest() {
    viewModelScope.launch {
      val block = position.value.block ?: return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block) ?: return@launch
      if (status.restOnly && status.state.phase == TimerPhase.Rest) timer.skipPhase()
    }
  }

  /**
   * Applies a changed TimerSpec to a running block of this workout (#543). A paused or resting
   * timer is left alone: the edit must not silently resume a different phase.
   */
  private fun restartTimerForEdit(block: Int, spec: TimerSpec) {
    viewModelScope.launch {
      if (position.value.block != block) return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block) ?: return@launch
      if (!RunMapping.isRunning(status) || status.paused) return@launch
      if (status.restOnly) return@launch
      val format = record()?.plan?.blocks?.getOrNull(block)?.format ?: return@launch
      if (!TimerEngine.supports(format)) return@launch
      beginRun(block)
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
    // Rest counts describe the current block's items and planned sets: an edit of either starts
    // the count again, even when the block count is unchanged (#439).
    val current = position.value.block
    if (
      current != null &&
        before.getOrNull(current)?.restShape() != after.getOrNull(current)?.restShape()
    ) {
      clearRests()
    }
    // A dose or timer edit keeps the block count and is handled where it was made.
    if (before.size == after.size) return
    val status = timer.status.value?.takeIf { it.workoutId == workoutId }
    if (status != null && !sameBlockAt(before, after, status.blockIndex)) timer.stop()
    // The metcon offer key is cleared only where a timer actually starts (startPause, timer edit,
    // restart): an unrelated plan edit must not bring back a result the owner already dismissed.
    val previous = position.value.block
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
    position.update { it.copy(block = target) }
    // Rounds, rests and a selected page belong to the old block and must not follow it.
    clearShownItem()
    clearRests()
    if (target != null) resetRounds(target)
  }

  /** Ends a running for_time block before its cap (F7). */
  fun finishEarly() {
    viewModelScope.launch {
      val block = position.value.block ?: return@launch
      val format = record()?.plan?.blocks?.getOrNull(block)?.format ?: return@launch
      val status = RunMapping.relevant(timer.status.value, workoutId, block)
      if (format == BlockFormat.ForTime && RunMapping.isRunning(status)) timer.finish()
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
          // Before the lock is released: a finish that waits for it belongs to the dropped attempt.
          beginRun(0)
        }
      ) {
        return@launch
      }
      timer.stop()
      timer.clearSnapshot()
      mutableSheet.value = null
      clearShownItem()
      clearRests()
    }
  }

  /** Cancels the workout and leaves the run through the same navigation event as Finish (#372). */
  private fun cancelWorkout() {
    viewModelScope.launch {
      if (!write { workouts.cancel(workoutId) }) return@launch
      clearRests()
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
          position.value.block
            ?: run {
              // An edit removed the last uncompleted block: there is nothing left to mark done.
              navigation.send(RunEvent.OpenSummary(workoutId))
              return@launch
            }
        val next = (block + 1).takeIf { it <= record.plan.blocks.lastIndex }
        val previous = position.value
        val previousProgress = ownProgress()
        val previousRests = restProgress
        // Move the anchor and reset the round counter in one update before any write. Marking the
        // block done and stopping its timer publish a new record or status; with the old anchor or
        // its count still set, a frame would show the previous block's Rest action, TalkBack label
        // or counted rounds after the tap (#233).
        if (next != null) {
          resetRounds(next)
          clearShownItem()
          clearRests()
        }
        // A run session advances without a hand-entered log (F8, F18): its distance and time come
        // from the debrief, so no result sheet blocks the way to the summary.
        if (!write { workouts.markBlockCompleted(workoutId, block) }) {
          if (next != null) {
            previousProgress?.let(runProgress::save)
            restoreShownItem(block, previous.item)
            setRestProgress(previousRests)
            position.update { previous }
          }
          return@launch
        }
        timer.stop()
        mutableSheet.value = null
        if (next == null) navigation.send(RunEvent.OpenSummary(workoutId))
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
      paging = null,
    )
  }

  /**
   * Saves the result a finished timer measured once as a draft of the block (F7, F19). No result
   * editor opens during the workout: the debrief writes the actual facts later. The marker of the
   * timer run keeps a re-emitted or restored finish, or a reopened screen, from writing the same
   * draft twice. The block stays editable until "Next block" marks it done; only the draft records
   * today's measured result.
   */
  private suspend fun saveTimerDraft(block: Int, status: TimerStatus?) {
    val candidate =
      RunMapping.relevant(status, workoutId, block)
        ?.takeIf { !it.restOnly && it.state.phase == TimerPhase.Finished }
        ?.let { finished ->
          record()
            ?.plan
            ?.blocks
            ?.getOrNull(block)
            ?.takeIf { TimerEngine.supports(it.format) }
            ?.takeIf { !isSettled(block, finished) }
            ?.let { planBlock -> finished to planBlock }
        }
    if (candidate == null) return
    val (finished, planBlock) = candidate
    val timeSec =
      (finished.state.totalElapsed - TimerEngine.COUNTDOWN)
        .coerceAtLeast(Duration.ZERO)
        .inWholeSeconds
        .coerceAtMost(Int.MAX_VALUE.toLong())
        .toInt()
    val result =
      MetconResult(
        blockIndex = block,
        rounds = position.value.rounds.takeIf { RunMapping.countsRounds(planBlock.format) },
        extraReps = null,
        timeSec = timeSec,
        cappedOut = finished.state.finishReason == FinishReason.TimeCap,
        source = FactSource.Timer,
      )
    val saved = writeEdit {
      // Start or Restart may have replaced the run while the record was read or the lock was held.
      val current = !isSettled(block, finished)
      if (current) workouts.saveTimerDraft(workoutId, result)
      current
    }
    if (saved) {
      val progress = ownProgress() ?: RunProgress(workoutId, block, position.value.rounds)
      runProgress.save(progress.copy(draft = SavedTimerDraft(block, finished.startedAtNanos)))
    }
  }

  /**
   * Answers whether a reported hero page was accepted. The mapping rejects EMOM pages, which follow
   * the interval; a Sets page whose sets are all done is accepted and stays shown (#439). The pager
   * animates back to the current position when this returns false. An accepted page is stored with
   * its block, so rotation and process death restore it and a new block starts at its own first
   * page.
   */
  fun onExerciseShown(index: Int): Boolean {
    val paging = viewData.value.paging?.takeIf { it.block == position.value.block }
    val round = paging?.let {
      RunMapping.relevant(timer.status.value, workoutId, it.block)?.state?.round
    }
    val accepted =
      if (paging == null) false
      else RunMapping.shownItemIndex(paging.plan, paging.done, round, index) == index
    if (accepted && paging != null) setShownItem(paging.block, index)
    return accepted
  }

  private fun setShownItem(block: Int, index: Int?) {
    if (index == null) {
      savedState.remove<Int>(KEY_ITEM)
      savedState.remove<Int>(KEY_ITEM_BLOCK)
    } else {
      savedState[KEY_ITEM_BLOCK] = block
      savedState[KEY_ITEM] = index
    }
    position.update { it.copy(item = index) }
  }

  private fun clearShownItem() {
    savedState.remove<Int>(KEY_ITEM)
    savedState.remove<Int>(KEY_ITEM_BLOCK)
    position.update { it.copy(item = null) }
  }

  private fun restoreShownItem(block: Int, index: Int?) = setShownItem(block, index)

  private fun setRestProgress(progress: RestProgress) {
    restProgress = progress
    restStore.save(progress)
    position.update { it.copy(rests = progress.counts) }
  }

  /** Drops the counts and the pending rest; a rest ended by this never counts. */
  private fun clearRests() = setRestProgress(RestProgress())

  /** The stored progress unless it belongs to another workout. */
  private fun ownProgress(): RunProgress? =
    runProgress.load()?.takeIf {
      it.workoutId == workoutId
    }

  /** True when the finished run was already stored or replaced, so it must not be written. */
  private fun isSettled(block: Int, finished: TimerStatus): Boolean {
    val run = finished.startedAtNanos
    return (run != null && run == replacedRun) ||
      ownProgress()?.draft == SavedTimerDraft(block, run)
  }

  /**
   * Prepares [block] for a new timer run: no rounds, and its draft is not stored yet. The run
   * reported now is replaced, so it counts as settled, also for a screen reopened before the timer
   * reports the new one.
   */
  private fun beginRun(block: Int) {
    val replaced = timer.status.value?.startedAtNanos
    if (replaced != null) replacedRun = replaced
    val settled = replaced?.let { SavedTimerDraft(block, it) }
    runProgress.save(RunProgress(workoutId, block, rounds = 0, draft = settled))
    showRounds(block, 0)
  }

  /** Stores the count of the running [block]; the stored-draft marker is kept. */
  private fun setRounds(block: Int, value: Int) {
    val progress = ownProgress() ?: RunProgress(workoutId, block, value)
    runProgress.save(progress.copy(block = block, rounds = value))
    showRounds(block, value)
  }

  /**
   * Shows [block] with no rounds. Opening this workout must not drop the count of another workout
   * whose timer is still running, so foreign progress is left alone until a timer starts here.
   */
  private fun resetRounds(block: Int) {
    val stored = runProgress.load()
    if (stored == null || stored.workoutId == workoutId) setRounds(block, 0)
    else showRounds(block, 0)
  }

  private fun showRounds(block: Int, value: Int) {
    position.update { it.copy(block = block, rounds = value, roundsBlock = block) }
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
    const val KEY_ITEM = "run_item"
    const val KEY_ITEM_BLOCK = "run_item_block"
  }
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

/** What the rest counts of a block depend on: its exercises and their planned sets (#439). */
private fun Block.restShape(): List<Pair<String?, Int?>> = items.map {
  (it.exerciseId ?: it.newExercise?.name) to it.sets
}

private fun Block.identity(): BlockIdentity =
  BlockIdentity(kind, format, note, items.map { it.exerciseId ?: it.newExercise?.name })
