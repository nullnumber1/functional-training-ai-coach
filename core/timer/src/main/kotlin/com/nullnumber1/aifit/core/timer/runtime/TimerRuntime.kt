package com.nullnumber1.aifit.core.timer.runtime

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerSignal
import com.nullnumber1.aifit.core.timer.TimerState
import com.nullnumber1.aifit.core.timer.active.ActiveTimer
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import java.util.logging.Logger
import kotlin.time.Clock
import kotlin.time.ComparableTimeMark
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Runtime of one timer run: commands, a tick-driven status flow and signal delivery.
 *
 * The tick loop polls [ActiveTimer.signals] on the injected clock, so every scheduled event is
 * delivered exactly once even when ticks are rare. Signals returned by [pause], [skipPhase] and
 * [finish] go through the same [SignalSink], in the order the engine reports them. A failing sink
 * is logged and skipped per signal so the rest of the batch and the tick loop survive. A snapshot
 * is written after each command and after a tick that delivered signals; ticks without signals do
 * no I/O. [restore] uses it to rebuild the run, including the signal cursor, so process death
 * neither repeats nor loses signals. After [TimerPhase.Finished] the tick loop stops, but the
 * status and the snapshot stay until [stop].
 *
 * Thread confinement: like [ActiveTimer], this class uses no synchronization. Commands, [restore],
 * [stop] and the tick loop must all run on the dispatcher of [scope]; the caller (the timer
 * service) routes commands there. [restore] is meant for start-up, before the first command: it
 * replaces whatever run is active.
 */
class TimerRuntime(
  private val store: TimerSnapshotStore,
  private val source: ElapsedTimeSource,
  private val sink: SignalSink,
  private val scope: CoroutineScope,
  private val tickMillis: Long = 100,
  private val clock: Clock = Clock.System,
) : WorkoutTimerController {
  private val _status = MutableStateFlow<TimerStatus?>(null)
  override val status: StateFlow<TimerStatus?> = _status.asStateFlow()

  private companion object {
    val logger: Logger = Logger.getLogger(TimerRuntime::class.java.name)
  }

  private var current: Current? = null
  private var tickJob: Job? = null

  private data class Current(
    val timer: ActiveTimer,
    val workoutId: String,
    val blockIndex: Int,
    val restOnly: Boolean,
  )

  override fun startBlock(
    workoutId: String,
    blockIndex: Int,
    format: BlockFormat,
    spec: TimerSpec,
  ) {
    install(
      ActiveTimer.startBlock(workoutId, blockIndex, format, spec, source),
      workoutId,
      blockIndex,
      restOnly = false,
    )
  }

  override fun startRest(workoutId: String, blockIndex: Int, seconds: Int) {
    install(
      ActiveTimer.startRest(workoutId, blockIndex, seconds, source),
      workoutId,
      blockIndex,
      restOnly = true,
    )
  }

  override fun pause() = command { it.pause() }

  override fun resume() {
    val running = current ?: return
    running.timer.resume()
    applyChange()
  }

  override fun skipPhase() = command { it.skipPhase() }

  override fun finish() = command { it.finish() }

  override fun stop() {
    tickJob?.cancel()
    tickJob = null
    current = null
    _status.value = null
    clearSnapshot()
  }

  override fun clearSnapshot() = store.clear()

  /**
   * Loads the timer from the snapshot. Returns `false` when there was none; an invalid snapshot is
   * rejected by [ActiveTimer.restore] and leaves this runtime and the store unchanged. Only this
   * method reads the store again — [startBlock] and [startRest] overwrite it — so a caller that
   * wants to retry must clear the rejected snapshot first.
   */
  fun restore(): Boolean {
    val snapshot = store.load() ?: return false
    val timer = ActiveTimer.restore(snapshot, source)
    tickJob?.cancel()
    tickJob = null
    current = Current(timer, snapshot.workoutId, snapshot.blockIndex, snapshot.restOnly)
    applyChange(save = false)
    return true
  }

  private fun install(timer: ActiveTimer, workoutId: String, blockIndex: Int, restOnly: Boolean) {
    tickJob?.cancel()
    tickJob = null
    current = Current(timer, workoutId, blockIndex, restOnly)
    applyChange()
  }

  /** Persists a command, refreshes the status and keeps the tick loop in sync with the run. */
  private fun applyChange(save: Boolean = true) {
    if (save) current?.let { store.save(it.timer.snapshot()) }
    publish()
    syncTicker()
  }

  /**
   * Advances the engine, persists the result, then notifies the sink. Saving first means a crash
   * between the two restores the finished run instead of an unfinished one; the signal cursor in
   * the snapshot has already passed the events that are about to be delivered.
   */
  private fun command(action: (ActiveTimer) -> List<TimerSignal>) {
    val running = current ?: return
    val signals = action(running.timer)
    applyChange()
    deliver(signals)
  }

  private fun publish(now: ComparableTimeMark = source.markNow()) {
    val running = current ?: return
    publish(running, running.timer.state(now))
  }

  private fun publish(running: Current, state: TimerState) {
    _status.value =
      TimerStatus(
        workoutId = running.workoutId,
        blockIndex = running.blockIndex,
        restOnly = running.restOnly,
        state = state,
        paused = running.timer.isPaused,
        // One wall-clock read at publish: the elapsed time already excludes pauses, so this base
        // survives a rebuild of the same status without reading the clock at notification build.
        chronometerBase = clock.now() - state.totalElapsed,
        startedAtNanos = running.timer.startedAtNanos,
      )
  }

  /**
   * One failing sink must not silence the rest of a batch or stop the tick loop. [SignalSink] is a
   * synchronous callback, so a `CancellationException` thrown from it is the sink's own failure,
   * not the cancellation of the tick loop: it is logged and skipped like any other exception. Real
   * cancellation of [scope] still stops the loop at the next [delay]. Only [Error]s propagate.
   */
  private fun deliver(signals: List<TimerSignal>) {
    signals.forEach { signal ->
      runCatching { sink.onSignal(signal) }
        .onFailure { failure ->
          if (failure is Error) throw failure
          // Log only the type: signal and workout data must never reach the log.
          logger.warning("Timer signal sink failed: ${failure::class.java.simpleName}")
        }
    }
  }

  /**
   * A tick runs only while a timer exists and is not paused. A finished run keeps the loop for one
   * last tick: it drains signals missed while the process was dead and then stops itself in
   * [tickOnce], leaving the final status visible.
   */
  private fun syncTicker() {
    val running = current
    if (running == null || running.timer.isPaused) {
      tickJob?.cancel()
      tickJob = null
      return
    }
    if (tickJob?.isActive == true) return
    tickJob = scope.launch {
      while (isActive) {
        delay(tickMillis)
        if (!tickOnce()) break
      }
    }
  }

  /** Reports one tick and returns whether the loop has a run left to tick. */
  private fun tickOnce(): Boolean {
    val running = current
    if (running == null || running.timer.isPaused) return false
    val now = source.markNow()
    val signals = running.timer.signals(now)
    // Only a tick with signals advances the cursor that matters after process death. Saving on
    // every tick would mean a write every 100 ms; on signal boundaries it is a few per minute.
    if (signals.isNotEmpty()) store.save(running.timer.snapshot())
    deliver(signals)
    val state = running.timer.state(now)
    publish(running, state)
    return state.phase != TimerPhase.Finished
  }
}
