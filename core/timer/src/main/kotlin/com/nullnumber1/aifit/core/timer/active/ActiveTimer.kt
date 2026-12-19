package com.nullnumber1.aifit.core.timer.active

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerProgress
import com.nullnumber1.aifit.core.timer.TimerSignal
import com.nullnumber1.aifit.core.timer.TimerState
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.nanoseconds

/**
 * A timer run tied to a workout and a block, backed by [TimerEngine] and an elapsed-realtime clock.
 * [snapshot] persists clock values; [restore] rebuilds the engine even after process death.
 *
 * The engine's shift is `skipped - pausedTotal`; [pausedNanos] keeps that decomposition. A skip
 * while paused advances the frozen position, so [pausedAtNanos] stores the effective instant that
 * reproduces it on restore. [resume] rebases on the current clock, counting idle time (including
 * process death) as pause; resuming before the effective instant counts as a skip.
 *
 * Restore replays no commands: it converts the snapshot back into the engine's [TimerProgress]
 * (shift, frozen position, finish position, signal cursor) and builds the engine with it, so the
 * restored engine has exactly the progress the original had at [snapshot].
 *
 * Signals: [signals] delegates to [TimerEngine.signals], which reports every event exactly once and
 * nothing while paused. [pause], [skipPhase] and [finish] return the events the engine produced for
 * them (pending events, events at the new position, `Finished(Manual)`); the caller must deliver
 * them through the same channel as [signals]. [snapshot] persists the engine's signal cursor, so a
 * restored run neither repeats delivered events nor loses undelivered ones.
 *
 * Every method that takes `now` defaults to the clock; pass one mark to [state] and [signals] to
 * observe a tick at a single instant. Marks must come from the same [ElapsedTimeSource].
 *
 * Thread confinement: like [TimerEngine], this class is not thread-safe and uses no
 * synchronization; [pausedNanos] and the engine's progress are mutable. All calls on one instance,
 * including [snapshot], must come from a single thread or dispatcher.
 */
class ActiveTimer
private constructor(
  private val source: ElapsedTimeSource,
  private val engine: TimerEngine,
  private val workoutId: String,
  private val blockIndex: Int,
  private val format: BlockFormat,
  private val spec: TimerSpec,
  private val restOnly: Boolean,
  private var pausedNanos: Duration,
) {
  /** State at [now]. */
  fun state(now: ComparableTimeMark = source.markNow()): TimerState = engine.state(now)

  val isPaused: Boolean
    get() = engine.isPaused

  /** Returns events pending up to [now], then freezes the timeline; repeated pauses are no-ops. */
  fun pause(now: ComparableTimeMark = source.markNow()): List<TimerSignal> {
    val pending = engine.signals(now)
    engine.pause(now)
    return pending
  }

  /** Continues from the frozen position, discounting the whole pause including process death. */
  fun resume(now: ComparableTimeMark = source.markNow()) {
    val pausedAt = pausedAtNanos() ?: return
    engine.resume(now)
    // Resuming before the effective instant moves the engine's timeline forward; that stretch is
    // skipped, not paused. Clamping keeps pausedTotalNanos non-negative in the snapshot.
    pausedNanos += maxOf(0L, source.nanosOf(now) - pausedAt).nanoseconds
  }

  /** Jumps to the next phase, returning pending events and the events at the new position. */
  fun skipPhase(now: ComparableTimeMark = source.markNow()): List<TimerSignal> =
    engine.skipPhase(now)

  /** Ends the run early, returning pending events plus `Finished(Manual)` exactly once. */
  fun finish(now: ComparableTimeMark = source.markNow()): List<TimerSignal> = engine.finish(now)

  /** Events not yet reported up to [now], each exactly once; none while paused. */
  fun signals(now: ComparableTimeMark = source.markNow()): List<TimerSignal> = engine.signals(now)

  /**
   * Clock value this run started at. It is persisted in [TimerSnapshot] and restored unchanged, so
   * equal values identify the same run across process death.
   */
  val startedAtNanos: Long
    get() = source.nanosOf(engine.startedAt)

  /** Persistable state of this run, including the signal cursor. */
  fun snapshot(): TimerSnapshot =
    TimerSnapshot(
      workoutId = workoutId,
      blockIndex = blockIndex,
      format = format,
      spec = spec,
      restOnly = restOnly,
      startedAtNanos = startedAtNanos,
      pausedTotalNanos = pausedNanos.inWholeNanoseconds,
      pausedAtNanos = pausedAtNanos(),
      skippedNanos = (engine.progress.shift + pausedNanos).inWholeNanoseconds,
      finishedAtNanos = finishedAtNanos(),
      signalledUntilNanos = engine.progress.signalledUntil.inWholeNanoseconds,
    )

  private fun pausedAtNanos(): Long? = engine.progress.pausedAt?.let(::clockAt)

  private fun finishedAtNanos(): Long? = engine.progress.finishedAt?.let(::clockAt)

  /** Clock value at which the timeline reaches [position] under the current shift. */
  private fun clockAt(position: Duration): Long =
    startedAtNanos + (position - engine.progress.shift).inWholeNanoseconds

  companion object {
    /** Starts a timed block. Untimed formats are rejected by [TimerEngine]. */
    fun startBlock(
      workoutId: String,
      blockIndex: Int,
      format: BlockFormat,
      spec: TimerSpec,
      source: ElapsedTimeSource,
    ): ActiveTimer {
      val engine = TimerEngine(format, spec, source, source.markNow())
      return ActiveTimer(source, engine, workoutId, blockIndex, format, spec, false, Duration.ZERO)
    }

    /** Starts the rest between sets; its duration is stored as [TimerSpec.durationSec]. */
    fun startRest(
      workoutId: String,
      blockIndex: Int,
      seconds: Int,
      source: ElapsedTimeSource,
    ): ActiveTimer {
      // Only durationSec is meaningful for a rest: it holds the rest length.
      val spec = TimerSpec(seconds, null, null, null, null, null)
      val engine = TimerEngine.forRest(seconds, source, source.markNow())
      return ActiveTimer(
        source,
        engine,
        workoutId,
        blockIndex,
        BlockFormat.Sets,
        spec,
        true,
        Duration.ZERO,
      )
    }

    /**
     * Rebuilds a run from [snapshot] taken earlier on the same clock (same boot). A snapshot whose
     * fields contradict each other or the current clock value is rejected with
     * [IllegalArgumentException] instead of producing a silently wrong run.
     */
    fun restore(snapshot: TimerSnapshot, source: ElapsedTimeSource): ActiveTimer {
      val progress = validatedProgress(snapshot, source.nanosOf(source.markNow()))
      val startedAt = source.markAt(snapshot.startedAtNanos)
      val engine =
        if (snapshot.restOnly) {
          val seconds = requireNotNull(snapshot.spec.durationSec) { "rest needs durationSec" }
          TimerEngine.forRest(seconds, source, startedAt, progress)
        } else {
          TimerEngine(snapshot.format, snapshot.spec, source, startedAt, progress)
        }
      return ActiveTimer(
        source = source,
        engine = engine,
        workoutId = snapshot.workoutId,
        blockIndex = snapshot.blockIndex,
        format = snapshot.format,
        spec = snapshot.spec,
        restOnly = snapshot.restOnly,
        pausedNanos = snapshot.pausedTotalNanos.nanoseconds,
      )
    }
  }
}

/**
 * Converts [snapshot] back into engine progress, checking it against the clock value [nowNanos].
 */
private fun validatedProgress(snapshot: TimerSnapshot, nowNanos: Long): TimerProgress {
  require(snapshot.blockIndex >= 0) { "blockIndex must be non-negative" }
  require(snapshot.pausedTotalNanos >= 0) { "pausedTotalNanos must be non-negative" }
  require(snapshot.skippedNanos >= 0) { "skippedNanos must be non-negative" }
  require(snapshot.signalledUntilNanos >= 0) { "signalledUntilNanos must be non-negative" }
  require(!snapshot.restOnly || snapshot.format == BlockFormat.Sets) {
    "a rest timer must use the Sets format"
  }
  require(snapshot.startedAtNanos <= nowNanos) {
    "startedAtNanos is later than the clock: the snapshot comes from another boot"
  }
  val pausedAtNanos = snapshot.pausedAtNanos
  val finishedAtNanos = snapshot.finishedAtNanos
  require(pausedAtNanos == null || pausedAtNanos >= snapshot.startedAtNanos) {
    "pausedAtNanos is before startedAtNanos"
  }
  require(finishedAtNanos == null || finishedAtNanos >= snapshot.startedAtNanos) {
    "finishedAtNanos is before startedAtNanos"
  }
  // A run finished while paused keeps both instants and they coincide; a run finished while
  // running cannot have been finished later than now.
  if (finishedAtNanos != null && pausedAtNanos != null) {
    require(finishedAtNanos == pausedAtNanos) { "finishedAtNanos differs from pausedAtNanos" }
  }
  require(finishedAtNanos == null || pausedAtNanos != null || finishedAtNanos <= nowNanos) {
    "finishedAtNanos is later than the clock"
  }

  val shift = (snapshot.skippedNanos - snapshot.pausedTotalNanos).nanoseconds
  fun position(clockNanos: Long): Duration =
    (clockNanos - snapshot.startedAtNanos).nanoseconds + shift
  val pausedAt = pausedAtNanos?.let(::position)
  val finishedAt = finishedAtNanos?.let(::position)
  // Pauses never exceed the real time they took, so a frozen or finish position is never negative.
  require(pausedAt == null || pausedAt >= Duration.ZERO) { "pausedTotalNanos exceeds the run" }
  require(finishedAt == null || finishedAt >= Duration.ZERO) { "pausedTotalNanos exceeds the run" }
  // The engine never reports past the position it has reached and the clock only moves forward,
  // so a larger cursor would silence events that never fired.
  val running = position(nowNanos).coerceAtLeast(Duration.ZERO)
  val reached = minOf(pausedAt ?: running, finishedAt ?: Duration.INFINITE)
  require(snapshot.signalledUntilNanos.nanoseconds <= reached) {
    "signalledUntilNanos is beyond the position reached"
  }
  return TimerProgress(
    shift = shift,
    pausedAt = pausedAt,
    finishedAt = finishedAt,
    signalledUntil = snapshot.signalledUntilNanos.nanoseconds,
  )
}
