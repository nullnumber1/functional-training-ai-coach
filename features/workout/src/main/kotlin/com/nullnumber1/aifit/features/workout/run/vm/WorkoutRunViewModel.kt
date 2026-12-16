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
   * Kept in the host contract: the run screen no longer edits locale-formatted drafts, and the
   * debrief reads its own locale when it writes facts. No run action uses this value.
   */
  // Kept in the host contract; no run action reads it after logging was removed.
  @Suppress("UNUSED_PARAMETER") locale: () -> Locale = { Locale.getDefault() },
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
  )

  private val position =
    MutableStateFlow(
      RunPosition(
        block = null,
        placed = false,
        rounds = savedState.get<Int>(KEY_ROUNDS) ?: 0,
        roundsBlock = savedState.get<Int>(KEY_ROUNDS_BLOCK),
        item = null,
      ),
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
      timerStatus = { timer.status.value },
      onTimerChanged = ::restartTimerForEdit,
    )
  private var advancing = false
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
        if (block != null && position.value.roundsBlock != block) {
          setRounds(block, 0)
          clearShownItem()
        }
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
          setRounds(block, 0)
          savedState.remove<Int>(KEY_TIMER_DRAFT)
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
   * second tap while a rest is running and an item without a rest are both ignored.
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
      timer.startRest(workoutId, block, restSec)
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
      savedState.remove<Int>(KEY_TIMER_DRAFT)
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
    // Rounds and a selected page belong to the old block and must not follow it to a new index.
    clearShownItem()
    if (target != null) setRounds(target, 0)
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
        }
      ) {
        return@launch
      }
      timer.stop()
      timer.clearSnapshot()
      mutableSheet.value = null
      clearShownItem()
      setRounds(0, 0)
      savedState.remove<Int>(KEY_TIMER_DRAFT)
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
          position.value.block
            ?: run {
              // An edit removed the last uncompleted block: there is nothing left to mark done.
              navigation.send(RunEvent.OpenSummary(workoutId))
              return@launch
            }
        val next = (block + 1).takeIf { it <= record.plan.blocks.lastIndex }
        val previous = position.value
        // Move the anchor and reset the round counter in one update before any write. Marking the
        // block done and stopping its timer publish a new record or status; with the old anchor or
        // its count still set, a frame would show the previous block's Rest action, TalkBack label
        // or counted rounds after the tap (#233).
        if (next != null) {
          setRounds(next, 0)
          clearShownItem()
        }
        // A run session advances without a hand-entered log (F8, F18): its distance and time come
        // from the debrief, so no result sheet blocks the way to the summary.
        if (!write { workouts.markBlockCompleted(workoutId, block) }) {
          if (next != null) {
            savedState[KEY_ROUNDS_BLOCK] = previous.roundsBlock
            savedState[KEY_ROUNDS] = previous.rounds
            restoreShownItem(block, previous.item)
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
   * editor opens during the workout: the debrief writes the actual facts later. The saved key keeps
   * a re-emitted or restored finish from writing the same draft twice. The block stays editable
   * until "Next block" marks it done; only the draft records today's measured result.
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
            ?.takeIf { savedState.get<Int>(KEY_TIMER_DRAFT) != block }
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
    if (write { workouts.saveTimerDraft(workoutId, result) }) {
      savedState[KEY_TIMER_DRAFT] = block
    }
  }

  /**
   * Answers whether a reported hero page was accepted. The mapping rejects EMOM and Sets pages with
   * no sets left; the pager animates back to the current position when this returns false. An
   * accepted page is stored with its block, so rotation and process death restore it and a new
   * block starts at its own first page.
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

  private fun setRounds(block: Int, value: Int) {
    savedState[KEY_ROUNDS_BLOCK] = block
    savedState[KEY_ROUNDS] = value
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
    const val KEY_ROUNDS = "run_rounds"
    const val KEY_ROUNDS_BLOCK = "run_rounds_block"
    const val KEY_ITEM = "run_item"
    const val KEY_ITEM_BLOCK = "run_item_block"
    const val KEY_TIMER_DRAFT = "run_timer_draft"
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

private fun Block.identity(): BlockIdentity =
  BlockIdentity(kind, format, note, items.map { it.exerciseId ?: it.newExercise?.name })
