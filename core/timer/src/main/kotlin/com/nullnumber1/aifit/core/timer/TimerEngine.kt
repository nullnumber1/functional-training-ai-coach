package com.nullnumber1.aifit.core.timer

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import kotlin.time.ComparableTimeMark
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

private val WARNING = 3.seconds

/**
 * Offsets before the end of a phase at which a countdown beep is scheduled: once per second at five
 * and four, twice per second in the last three. Three is left to [TimerSignal.ThreeSecondWarning].
 */
private val COUNTDOWN_BEEP_OFFSETS =
  listOf(
    5.seconds,
    4.seconds,
    2500.milliseconds,
    2.seconds,
    1500.milliseconds,
    1.seconds,
    500.milliseconds,
  )

/** A warning exists only when the phase is longer than the warning window. */
private fun warnsAtEnd(segment: Segment): Boolean =
  segment.end.isFinite() && segment.end - segment.start > WARNING

/**
 * Everything a run needs besides its start mark to be rebuilt after process death.
 *
 * All values are positions on the run's timeline: the time the run has actually advanced, with
 * pauses excluded and skips included. The timeline position at a real instant `now` is `(now -
 * startedAt) + shift`, or [pausedAt] while paused, capped at [finishedAt].
 *
 * @property shift added to real time since start; pauses decrease it, skips increase it.
 * @property pausedAt frozen position while paused, `null` while running.
 * @property finishedAt position of a manual finish, `null` if there was none.
 * @property signalledUntil position up to which [TimerEngine.signals] has already reported events.
 */
data class TimerProgress(
  val shift: Duration = Duration.ZERO,
  val pausedAt: Duration? = null,
  val finishedAt: Duration? = null,
  val signalledUntil: Duration = Duration.ZERO,
)

internal data class Segment(
  val start: Duration,
  val end: Duration,
  val phase: TimerPhase,
  val round: Int,
)

/**
 * Deterministic timer engine for the timed [BlockFormat] values and for rest between sets.
 *
 * No tick counter is kept: [state] is a pure function of [startedAt], [progress] and the current
 * mark of the injected monotonic [TimeSource]. Persisting [progress] together with the start lets a
 * service rebuild the same run, including a pause or a manual finish, after the process dies.
 *
 * Thread confinement: this class is not thread-safe and uses no synchronization or atomic updates.
 * All calls for one instance must be made from a single thread or dispatcher; a foreground service
 * must route [state], [signals] and control calls through the same dispatcher.
 *
 * Warning rule: a [TimerSignal.ThreeSecondWarning] is scheduled only for a phase longer than three
 * seconds, at three seconds before it ends. A phase of three seconds or less emits no warning, and
 * [TimerState.threeSecondWarning] stays false throughout it, so the state always agrees with the
 * schedule and a three-second phase does not report two signals at the same instant.
 *
 * Countdown rule: a [TimerSignal.CountdownBeep] is scheduled for every offset in
 * [COUNTDOWN_BEEP_OFFSETS] shorter than the phase, at that offset before it ends. Beeps and
 * warnings come from the same schedule, so a short phase emits only the offsets that fit in it and
 * a rare tick still reports each beep exactly once.
 */
class TimerEngine
private constructor(
  private val segments: List<Segment>,
  private val endReason: FinishReason,
  private val timeSource: TimeSource.WithComparableMarks,
  val startedAt: ComparableTimeMark,
  progress: TimerProgress,
) {

  constructor(
    format: BlockFormat,
    spec: TimerSpec,
    timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
    startedAt: ComparableTimeMark = timeSource.markNow(),
    progress: TimerProgress = TimerProgress(),
  ) : this(
    segments = timedSegments(format, spec),
    endReason = if (format == BlockFormat.ForTime) FinishReason.TimeCap else FinishReason.Completed,
    timeSource = timeSource,
    startedAt = startedAt,
    progress = progress,
  )

  private data class Scheduled(val at: Duration, val signal: TimerSignal)

  /** Current progress to persist. Changes on pause, resume, finish, skip and [signals]. */
  var progress: TimerProgress = progress
    private set

  private val end: Duration = segments.last().end
  private val totalRounds: Int = segments.maxOf { it.round }
  private val schedule: List<Scheduled> = buildList {
    segments.forEachIndexed { index, segment ->
      if (index > 0) {
        add(Scheduled(segment.start, TimerSignal.PhaseChanged(segment.phase, segment.round)))
      }
      if (warnsAtEnd(segment)) {
        add(
          Scheduled(
            segment.end - WARNING,
            TimerSignal.ThreeSecondWarning(segment.phase, segment.round),
          ),
        )
      }
      COUNTDOWN_BEEP_OFFSETS.filter { segment.end.isFinite() && it < segment.end - segment.start }
        .forEach { offset ->
          add(
            Scheduled(
              segment.end - offset,
              TimerSignal.CountdownBeep(segment.phase, segment.round),
            ),
          )
        }
    }
    add(Scheduled(end, TimerSignal.Finished(endReason)))
  }
    .sortedBy { it.at }

  val isPaused: Boolean
    get() = progress.pausedAt != null

  /** State at [now]; defaults to the injected clock. */
  fun state(now: ComparableTimeMark = timeSource.markNow()): TimerState {
    val elapsed = elapsedAt(now)
    val current = segments.firstOrNull { elapsed < it.end }
    if (current == null || progress.finishedAt != null) {
      return TimerState(
        phase = TimerPhase.Finished,
        phaseElapsed = Duration.ZERO,
        phaseRemaining = Duration.ZERO,
        totalElapsed = minOf(elapsed, end),
        round = totalRounds,
        totalRounds = totalRounds,
        threeSecondWarning = false,
        finishReason = progress.finishedAt?.let { FinishReason.Manual } ?: endReason,
      )
    }
    val remaining = current.end - elapsed
    return TimerState(
      phase = current.phase,
      phaseElapsed = elapsed - current.start,
      phaseRemaining = remaining,
      totalElapsed = elapsed,
      round = current.round,
      totalRounds = totalRounds,
      threeSecondWarning = warnsAtEnd(current) && remaining <= WARNING,
      finishReason = null,
    )
  }

  /** Freezes the timeline. Repeated pauses and a finished run are no-ops. */
  fun pause(now: ComparableTimeMark = timeSource.markNow()) {
    if (isPaused || progress.finishedAt != null) return
    progress = progress.copy(pausedAt = elapsedAt(now))
  }

  /** Continues from the frozen position. */
  fun resume(now: ComparableTimeMark = timeSource.markNow()) {
    val pausedAt = progress.pausedAt ?: return
    progress = progress.copy(shift = pausedAt - (now - startedAt), pausedAt = null)
  }

  /**
   * Ends the run early (the for_time finish button). Returns the events not yet reported followed
   * by `Finished(Manual)`, which is reported only here, so exactly once. No-op once the run is
   * over.
   */
  fun finish(now: ComparableTimeMark = timeSource.markNow()): List<TimerSignal> {
    val pending = signals(now)
    val elapsed = elapsedAt(now)
    if (progress.finishedAt != null || elapsed >= end) return pending
    progress =
      progress.copy(
        finishedAt = elapsed,
        signalledUntil = maxOf(progress.signalledUntil, elapsed),
      )
    return pending + TimerSignal.Finished(FinishReason.Manual)
  }

  /**
   * Jumps to the start of the next phase, or to the end after the last one (for_time: same as
   * [finish]); no-op once the run is over. Returns the events not yet reported before the jump
   * followed by the events at the new position; warnings of the skipped remainder are not emitted,
   * and [signals] continues after the jump.
   */
  fun skipPhase(now: ComparableTimeMark = timeSource.markNow()): List<TimerSignal> {
    val elapsed = elapsedAt(now)
    val current = segments.firstOrNull { elapsed < it.end }.takeIf { progress.finishedAt == null }
    return when {
      current == null -> signals(now)
      // Skipping the for_time work phase is finishing by hand, not reaching the cap.
      current == segments.last() && endReason == FinishReason.TimeCap -> finish(now)
      else -> {
        val pending = signals(now)
        val skipped =
          if (isPaused) progress.copy(pausedAt = current.end)
          else progress.copy(shift = progress.shift + (current.end - elapsed))
        progress = skipped.copy(signalledUntil = current.end)
        pending + schedule.filter { it.at == current.end }.map { it.signal }
      }
    }
  }

  /**
   * Events since the previous call (or since [TimerProgress.signalledUntil] of a restored run) up
   * to [now]. Every event is reported exactly once, however rarely this is called, and nothing is
   * reported while paused.
   */
  fun signals(now: ComparableTimeMark = timeSource.markNow()): List<TimerSignal> {
    val from = progress.signalledUntil
    val to = elapsedAt(now)
    if (to <= from) return emptyList()
    progress = progress.copy(signalledUntil = to)
    return signalsBetween(from, to)
  }

  /**
   * Events scheduled at timeline positions in `(from, to]`; positions are [TimerState.totalElapsed]
   * values. A manual finish replaces everything scheduled at or after it.
   */
  fun signalsBetween(from: Duration, to: Duration): List<TimerSignal> {
    val manual = progress.finishedAt
    val regular =
      schedule
        .filter { it.at > from && it.at <= to && (manual == null || it.at < manual) }
        .map { it.signal }
    return if (manual != null && manual > from && manual <= to) {
      regular + TimerSignal.Finished(FinishReason.Manual)
    } else {
      regular
    }
  }

  private fun elapsedAt(now: ComparableTimeMark): Duration {
    val position =
      progress.pausedAt ?: ((now - startedAt) + progress.shift).coerceAtLeast(Duration.ZERO)
    return minOf(position, progress.finishedAt ?: Duration.INFINITE)
  }

  companion object {
    /**
     * Length of the countdown that opens every timed block. [TimerState.totalElapsed] includes it,
     * so work time is `totalElapsed - COUNTDOWN`.
     */
    val COUNTDOWN: Duration = 10.seconds

    /** Whether [format] has a timer. Sets and Flow do not; rest between sets uses [forRest]. */
    fun supports(format: BlockFormat): Boolean =
      format != BlockFormat.Sets && format != BlockFormat.Flow

    /** Rest between sets: a countdown of [durationSec] that starts at once, without Countdown. */
    fun forRest(
      durationSec: Int,
      timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
      startedAt: ComparableTimeMark = timeSource.markNow(),
      progress: TimerProgress = TimerProgress(),
    ): TimerEngine {
      val builder = SegmentBuilder()
      builder.add(TimerPhase.Rest, 1, requireSeconds(durationSec, "durationSec", "rest"))
      return TimerEngine(builder.segments, FinishReason.Completed, timeSource, startedAt, progress)
    }
  }
}

private class SegmentBuilder {
  val segments = mutableListOf<Segment>()
  private var cursor = Duration.ZERO

  /** Appends a phase; zero-length phases (restSec = 0) are left out so they emit no signals. */
  fun add(phase: TimerPhase, round: Int, length: Duration) {
    if (length <= Duration.ZERO) return
    segments += Segment(cursor, cursor + length, phase, round)
    cursor += length
  }
}

private fun timedSegments(format: BlockFormat, spec: TimerSpec): List<Segment> {
  require(TimerEngine.supports(format)) { "$format has no timer" }
  val builder = SegmentBuilder()
  builder.add(TimerPhase.Countdown, 0, TimerEngine.COUNTDOWN)
  when (format) {
    BlockFormat.Amrap ->
      builder.add(TimerPhase.Work, 1, requireSeconds(spec.durationSec, "durationSec", format))
    BlockFormat.ForTime ->
      // A free run has no cap (F18): the work phase runs until the finish button is pressed.
      builder.add(
        TimerPhase.Work,
        1,
        if (spec.timeCapSec == null) Duration.INFINITE
        else requireSeconds(spec.timeCapSec, "timeCapSec", format),
      )
    BlockFormat.Emom -> {
      val interval = requireSeconds(spec.intervalSec, "intervalSec", format)
      repeat(requireCount(spec.rounds, format)) { builder.add(TimerPhase.Work, it + 1, interval) }
    }
    BlockFormat.Intervals,
    BlockFormat.Tabata -> {
      val work = requireSeconds(spec.workSec, "workSec", format)
      val rest = requireSeconds(spec.restSec, "restSec", format, allowZero = true)
      val rounds = requireCount(spec.rounds, format)
      repeat(rounds) { index ->
        builder.add(TimerPhase.Work, index + 1, work)
        if (index < rounds - 1) builder.add(TimerPhase.Rest, index + 1, rest)
      }
    }
    BlockFormat.Sets,
    BlockFormat.Flow -> Unit // rejected by require above
  }
  return builder.segments
}

private fun requireSeconds(
  value: Int?,
  name: String,
  owner: Any,
  allowZero: Boolean = false,
): Duration {
  val min = if (allowZero) 0 else 1
  require(value != null && value >= min) { "$name must be at least $min for $owner" }
  return value.seconds
}

private fun requireCount(value: Int?, format: BlockFormat): Int {
  require(value != null && value >= 1) { "rounds must be at least 1 for $format" }
  return value
}
