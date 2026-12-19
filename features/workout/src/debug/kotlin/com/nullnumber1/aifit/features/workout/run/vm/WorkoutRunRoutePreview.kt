package com.nullnumber1.aifit.features.workout.run.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerState
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.core.timer.runtime.TimerSnapshotStore
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.timer.runtime.WorkoutTimerController
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Synthetic workout and collaborators for the run preview and tests; no real services. */
internal object RunVmFixtures {
  const val ID = "run-workout"
  const val WARMUP = 0
  const val STRENGTH = 1
  const val AMRAP = 2
  const val FOR_TIME = 3
  const val REST_SEC = 90

  private fun timer(durationSec: Int? = null, timeCapSec: Int? = null) =
    TimerSpec(durationSec, timeCapSec, null, null, null, null)

  private fun item(id: String, sets: Int? = null, reps: Int? = 10, kg: Double? = null) =
    Item(id, null, sets, reps, null, null, null, kg?.let { Load(it, null, null) }, REST_SEC, null)

  val plan =
    WorkoutPlan(
      title = "Synthetic run",
      rationale = "Synthetic rationale.",
      estimatedMinutes = 40,
      blocks =
        listOf(
          Block(BlockKind.Warmup, BlockFormat.Flow, timer(), listOf(item("cat_cow")), null),
          Block(
            BlockKind.Strength,
            BlockFormat.Sets,
            timer(),
            listOf(item("back-squat", sets = 2, reps = 5, kg = 60.0)),
            null,
          ),
          Block(
            BlockKind.Metcon,
            BlockFormat.Amrap,
            timer(durationSec = 300),
            listOf(item("cat_cow")),
            null,
          ),
          Block(
            BlockKind.Metcon,
            BlockFormat.ForTime,
            timer(timeCapSec = 600),
            listOf(item("cat_cow")),
            null,
          ),
        ),
    )

  fun record(
    status: WorkoutStatus = WorkoutStatus.InProgress,
    completedBlocks: Set<Int> = emptySet(),
    setLogs: List<SetLog> = emptyList(),
  ) =
    WorkoutRecord(
      id = ID,
      createdAt = Instant.fromEpochMilliseconds(1_796_000_000_000L),
      status = status,
      checkin = null,
      plan = plan,
      promptVersion = 1,
      edits = emptyList(),
      setLogs = setLogs,
      metconResults = emptyList(),
      feedback = null,
      completedAt = null,
      completedBlocks = completedBlocks,
    )

  fun status(
    block: Int,
    phase: TimerPhase,
    elapsed: Duration = Duration.ZERO,
    remaining: Duration = Duration.ZERO,
    paused: Boolean = false,
    restOnly: Boolean = false,
    round: Int = 1,
    totalRounds: Int = 1,
    finishReason: FinishReason? = null,
    startedAtNanos: Long? = null,
  ) =
    TimerStatus(
      workoutId = ID,
      blockIndex = block,
      restOnly = restOnly,
      state =
        TimerState(
          phase = phase,
          phaseElapsed = elapsed,
          phaseRemaining = remaining,
          totalElapsed = elapsed,
          round = round,
          totalRounds = totalRounds,
          threeSecondWarning = false,
          finishReason = finishReason,
        ),
      paused = paused,
      startedAtNanos = startedAtNanos,
    )
}

/** In-memory workouts with the write calls the run screen makes; other methods are unsupported. */
internal class FakeRunWorkouts(initial: WorkoutRecord?) :
  WorkoutRepository by PreviewVmFixtures.workouts {
  val flow = MutableStateFlow(initial)
  val setWrites = mutableListOf<SetLog>()
  val metconWrites = mutableListOf<MetconResult>()
  val timerDrafts = mutableListOf<MetconResult>()
  val completedWrites = mutableListOf<Int>()
  var startCalls = 0
  var restartCalls = 0
  var cancelCalls = 0

  override fun observe(id: String): Flow<WorkoutRecord?> = flow.map { record ->
    record?.takeIf { it.id == id }
  }

  override suspend fun get(id: String): WorkoutRecord? = flow.value?.takeIf { it.id == id }

  override suspend fun start(id: String) {
    startCalls++
    flow.update { it?.copy(status = WorkoutStatus.InProgress) }
  }

  override suspend fun logSet(id: String, log: SetLog) {
    checkInProgress()
    setWrites += log
    flow.update { current ->
      current?.copy(
        setLogs =
          current.setLogs.filterNot {
            it.blockIndex == log.blockIndex &&
              it.itemIndex == log.itemIndex &&
              it.setIndex == log.setIndex
          } + log,
      )
    }
  }

  override suspend fun saveMetconResult(id: String, result: MetconResult) {
    checkInProgress()
    metconWrites += result
    flow.update { it?.copy(metconResults = it.metconResults + result) }
  }

  override suspend fun saveTimerDraft(id: String, result: MetconResult) {
    checkInProgress()
    timerDrafts += result
  }

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) {
    checkInProgress()
    check(blockIndex in checkNotNull(flow.value).plan.blocks.indices) {
      "Block $blockIndex is outside the plan of $id"
    }
    completedWrites += blockIndex
    flow.update { it?.copy(completedBlocks = it.completedBlocks + blockIndex) }
  }

  override suspend fun restart(id: String) {
    restartCalls++
    checkInProgress()
    flow.update {
      it?.copy(
        status = WorkoutStatus.Generated,
        completedBlocks = emptySet(),
        setLogs = emptyList(),
        metconResults = emptyList(),
      )
    }
  }

  override suspend fun cancel(id: String) {
    cancelCalls++
    flow.update { it?.copy(status = WorkoutStatus.Cancelled) }
  }

  /** The real repository rejects facts outside an in-progress workout. */
  private fun checkInProgress() {
    check(flow.value?.status == WorkoutStatus.InProgress) { "not in progress" }
  }
}

/** Records timer commands and lets a test drive the status directly. */
internal class FakeTimer(initial: TimerStatus? = null) : WorkoutTimerController {
  private val mutableStatus = MutableStateFlow(initial)
  override val status: StateFlow<TimerStatus?> = mutableStatus
  val calls = mutableListOf<String>()
  /** Spec of the last block start, so a timer edit can be checked against its new parameters. */
  var lastSpec: TimerSpec? = null
  /** Lets a test plant a snapshot and assert that restart or cancel removed it. */
  val snapshots = FakeSnapshotStore()

  fun emit(value: TimerStatus?) {
    mutableStatus.value = value
  }

  override fun startBlock(
    workoutId: String,
    blockIndex: Int,
    format: BlockFormat,
    spec: TimerSpec,
  ) {
    calls += "startBlock $blockIndex $format"
    lastSpec = spec
    mutableStatus.value =
      RunVmFixtures.status(blockIndex, TimerPhase.Countdown, remaining = 10.seconds)
  }

  override fun startRest(workoutId: String, blockIndex: Int, seconds: Int) {
    calls += "startRest $blockIndex $seconds"
    mutableStatus.value =
      RunVmFixtures.status(
        blockIndex,
        TimerPhase.Rest,
        remaining = seconds.seconds,
        restOnly = true,
      )
  }

  override fun pause() {
    calls += "pause"
    mutableStatus.update { it?.copy(paused = true) }
  }

  override fun resume() {
    calls += "resume"
    mutableStatus.update { it?.copy(paused = false) }
  }

  override fun skipPhase() {
    calls += "skipPhase"
    // A skipped rest is the last segment of a rest-only run: it finishes without a result and the
    // Rest action of the same item comes back.
    mutableStatus.update { current ->
      current?.copy(state = current.state.copy(phase = TimerPhase.Finished))
    }
  }

  override fun finish() {
    calls += "finish"
    mutableStatus.update { current ->
      current?.copy(
        state =
          current.state.copy(
            phase = TimerPhase.Finished,
            finishReason = FinishReason.Manual,
          ),
      )
    }
  }

  override fun stop() {
    calls += "stop"
    mutableStatus.value = null
    snapshots.clear()
  }

  override fun clearSnapshot() {
    calls += "clearSnapshot"
    snapshots.clear()
  }
}

/** In-memory [TimerSnapshotStore] for the run preview and its VM tests. */
internal class FakeSnapshotStore : TimerSnapshotStore {
  private var current: TimerSnapshot? = null

  override fun load(): TimerSnapshot? = current

  override fun save(snapshot: TimerSnapshot) {
    current = snapshot
  }

  override fun clear() {
    current = null
  }
}

@Preview
@Composable
private fun WorkoutRunRoutePreview() {
  val context = LocalContext.current
  val appScope = rememberCoroutineScope()
  val viewModel = remember {
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(RunVmFixtures.WARMUP))),
      PreviewVmFixtures.catalog,
      FakeTimer(),
      SavedStateHandle(emptyMap()),
      context::getString,
      appScope = appScope,
    )
  }
  AppTheme { Surface { WorkoutRunRoute(viewModel, onOpenSummary = {}, onBack = {}) } }
}
