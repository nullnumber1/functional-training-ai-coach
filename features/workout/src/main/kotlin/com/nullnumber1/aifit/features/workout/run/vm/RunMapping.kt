package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.estimatedSeconds
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.log.SetRowUi
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.TimerUi
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** Pure mapping from the stored workout and the timer status to the run screen (F7, F8). */
internal object RunMapping {

  /** The first block not marked done, or null when every block is completed. */
  fun firstOpenBlock(record: WorkoutRecord): Int? =
    record.plan.blocks.indices.firstOrNull { it !in record.completedBlocks }

  /** The status only when it belongs to this workout and block; anything else is not ours. */
  fun relevant(status: TimerStatus?, workoutId: String, blockIndex: Int): TimerStatus? =
    status?.takeIf {
      it.workoutId == workoutId && it.blockIndex == blockIndex
    }

  /** True while the status describes a run that has not reached Finished. */
  fun isRunning(status: TimerStatus?): Boolean =
    status != null && status.state.phase != TimerPhase.Finished

  /**
   * Clock of the current block. Without a status a timed block is Ready at its planned length;
   * untimed formats show a clock only while the rest between sets is counting down.
   */
  fun timerUi(status: TimerStatus?, format: BlockFormat, spec: TimerSpec): TimerUi? {
    val timed = TimerEngine.supports(format)
    return when {
      status == null -> if (timed) readyTimer(format, spec) else null
      !timed && !(status.restOnly && isRunning(status)) -> null
      else -> runningTimer(status, format)
    }
  }

  /**
   * Whole workout left in minutes, rounding up. Only the work-phase countdown of a single-phase
   * block is used: a phase clock is the remainder of a phase, not of a block, so the initial
   * countdown, rest, a count-up clock, a multi-round work phase (EMOM, Intervals, Tabata) and a
   * finished or absent timer all fall back to the block's estimate. Later blocks always use
   * estimates.
   *
   * A declared [estimatedMinutes] is the total for the whole workout: the rough per-block estimates
   * are scaled to split it between blocks, so the run opens at the same length the plan announced.
   * A running countdown then contributes the same share of its scaled estimate as the share of the
   * countdown that is left, so starting the timer does not change the announced length. Without a
   * declared total the countdown contributes its real remaining time. Durations are summed before
   * rounding up. Nothing to show yields null.
   */
  fun remainingMinutes(
    blocks: List<Block>,
    blockIndex: Int,
    timer: TimerUi?,
    estimatedMinutes: Int? = null,
  ): Int? {
    val estimates = scaledEstimates(blocks, estimatedMinutes)
    val countdown = blockCountdown(timer)
    val current: Duration =
      when {
        timer != null && countdown != null && estimatedMinutes != null && estimatedMinutes > 0 ->
          (estimates.getOrNull(blockIndex) ?: Duration.ZERO) * countdownFractionLeft(timer)
        else -> countdown ?: estimates.getOrNull(blockIndex) ?: Duration.ZERO
      }
    val upcoming =
      estimates.drop(blockIndex + 1).fold(Duration.ZERO) { sum, estimate -> sum + estimate }
    val total = current.coerceAtLeast(Duration.ZERO) + upcoming
    return if (total <= Duration.ZERO) null
    else ((total.inWholeMilliseconds + MILLIS_PER_MINUTE - 1) / MILLIS_PER_MINUTE).toInt()
  }

  /**
   * Raw block estimates, scaled so their sum equals [estimatedMinutes] when it is a positive total.
   * Without a declared total, or when the estimates add up to nothing, they are used unchanged.
   */
  private fun scaledEstimates(blocks: List<Block>, estimatedMinutes: Int?): List<Duration> {
    val raw = blocks.map { it.estimatedSeconds().seconds }
    val total = raw.fold(Duration.ZERO) { sum, estimate -> sum + estimate }
    val declared = estimatedMinutes?.takeIf { it > 0 }?.minutes
    val scale = if (declared != null && total > Duration.ZERO) declared / total else 1.0
    return raw.map { estimate -> estimate * scale }
  }

  /**
   * Remaining time of a single-phase work countdown, or null when the clock cannot describe the
   * whole block. Multi-round formats have one work phase per round.
   */
  private fun blockCountdown(timer: TimerUi?): Duration? {
    if (timer == null || timer.phase != RunPhase.Work) return null
    return timer.remaining.takeIf { !timer.countUp && timer.totalRounds == null }
  }

  /**
   * Share of a running countdown that is left. The clock's progress is the elapsed share, so the
   * remainder is the part of the block estimate the countdown still represents.
   */
  private fun countdownFractionLeft(timer: TimerUi): Double =
    (1.0 - timer.progress.toDouble()).coerceIn(0.0, 1.0)

  /**
   * Rows of the in-workout log table: planned sets of a sets block and one row per round of a run
   * item, each with the logged fact when there is one (F8, F18).
   */
  fun setRows(
    block: Block,
    blockUi: BlockUi,
    blockIndex: Int,
    logs: List<SetLog>,
    exercises: List<Exercise> = emptyList(),
  ): List<SetRowUi> {
    val patterns = exercises.associate { it.id.value to it.pattern }
    val runFlags =
      block.items.map { item ->
        item.distanceM != null ||
          (item.exerciseId?.let(patterns::get) ?: item.newExercise?.pattern) ==
            MovementPattern.Locomotion
      }
    return strengthRows(block, blockUi, blockIndex, logs, runFlags) +
      runRows(block, blockUi, blockIndex, logs, runFlags)
  }

  /**
   * Log lines of one run item: every timer round for interval-like formats, otherwise its planned
   * sets. A run without a set count still has one line (F18).
   */
  fun runRounds(block: Block, item: Item): Int =
    when (block.format) {
      BlockFormat.Intervals,
      BlockFormat.Tabata,
      BlockFormat.Emom -> block.timer.rounds?.coerceAtLeast(1) ?: 1
      else -> item.sets?.coerceAtLeast(1) ?: 1
    }

  private fun strengthRows(
    block: Block,
    blockUi: BlockUi,
    blockIndex: Int,
    logs: List<SetLog>,
    runFlags: List<Boolean>,
  ): List<SetRowUi> {
    if (block.format != BlockFormat.Sets) return emptyList()
    val byKey =
      logs.filter { it.blockIndex == blockIndex }.associateBy { it.itemIndex to it.setIndex }
    return block.items.flatMapIndexed { itemIndex, item ->
      // A run in a sets block is logged once as a run, not twice with a shared fact key.
      if (runFlags[itemIndex]) return@flatMapIndexed emptyList()
      val name = blockUi.items.getOrNull(itemIndex)?.name.orEmpty()
      (0 until (item.sets ?: 0)).map { setIndex ->
        val log = byKey[itemIndex to setIndex]
        SetRowUi(
          itemIndex = itemIndex,
          setIndex = setIndex,
          exerciseName = name,
          plannedKg = item.load?.kg,
          plannedReps = item.reps,
          loggedKg = log?.kg,
          loggedReps = log?.reps,
          done = log?.done == true,
          blockIndex = blockIndex,
        )
      }
    }
  }

  /**
   * A run item is either prescribed with a distance or has the locomotion pattern. Interval runs
   * log every timer round; other formats log every planned set, one line each (F18).
   */
  private fun runRows(
    block: Block,
    blockUi: BlockUi,
    blockIndex: Int,
    logs: List<SetLog>,
    runFlags: List<Boolean>,
  ): List<SetRowUi> {
    val byKey =
      logs.filter { it.blockIndex == blockIndex }.associateBy { it.itemIndex to it.setIndex }
    return block.items.flatMapIndexed { itemIndex, item ->
      if (!runFlags[itemIndex]) return@flatMapIndexed emptyList()
      val name = blockUi.items.getOrNull(itemIndex)?.name.orEmpty()
      (0 until runRounds(block, item)).map { round ->
        val log = byKey[itemIndex to round]
        SetRowUi(
          itemIndex = itemIndex,
          setIndex = round,
          exerciseName = name,
          plannedKg = null,
          plannedReps = null,
          loggedKg = null,
          loggedReps = null,
          done = log?.done == true,
          isRun = true,
          blockIndex = blockIndex,
          plannedDistanceM = item.distanceM?.toDouble(),
          plannedTimeSec = item.timeSec,
          loggedDistanceM = log?.distanceM,
          loggedTimeSec = log?.timeSec,
        )
      }
    }
  }

  /** Formats where the owner counts finished rounds by hand (F7). */
  fun countsRounds(format: BlockFormat): Boolean =
    format == BlockFormat.Amrap || format == BlockFormat.ForTime

  /**
   * Position shown in an EMOM interval (F7): round N, counted from one, shows `(N - 1) % count`.
   * Before the first interval there is no round yet, so the first position is shown. An empty block
   * has no position at all.
   */
  fun emomItemIndex(itemCount: Int, round: Int?): Int? =
    when {
      itemCount <= 0 -> null
      round == null || round <= 0 -> 0
      else -> (round - 1) % itemCount
    }

  /**
   * The first position with an unmarked planned set; when all are done, the last one. An EMOM
   * position follows the timer's interval; other timed formats have no step-by-step position.
   */
  fun currentItemIndex(block: Block, done: Set<Pair<Int, Int>>, round: Int?): Int? =
    when (block.format) {
      BlockFormat.Sets ->
        block.items.indices.firstOrNull { index ->
          (0 until (block.items[index].sets ?: 0)).any { (index to it) !in done }
        } ?: block.items.lastIndex.takeIf { block.items.isNotEmpty() }
      BlockFormat.Emom -> emomItemIndex(block.items.size, round)
      else -> null
    }

  /** The exercise the hero shows: the current position, or the first item of other formats. */
  fun heroItem(block: Block, done: Set<Pair<Int, Int>>, round: Int?): Item? {
    val index = currentItemIndex(block, done, round)
    return index?.let { block.items.getOrNull(it) } ?: block.items.firstOrNull()
  }

  private fun runningTimer(status: TimerStatus, format: BlockFormat): TimerUi {
    val state = status.state
    val total = state.phaseElapsed + state.phaseRemaining
    val progress =
      when {
        // An uncapped run has no end to measure progress against (F18).
        state.phaseRemaining.isInfinite() -> 0f
        total == Duration.ZERO -> 1f
        else -> (1.0 - state.phaseRemaining / total).toFloat().coerceIn(0f, 1f)
      }
    val hasRounds = state.totalRounds > 1 && state.phase != TimerPhase.Countdown
    // For Time runs towards its cap, so the work phase shows elapsed time; the countdown still runs
    // down, and every other format keeps its countdown (F7).
    val countUp = format == BlockFormat.ForTime && state.phase == TimerPhase.Work
    return TimerUi(
      phase = state.phase.toRunPhase(),
      remaining = if (countUp) state.phaseElapsed else state.phaseRemaining,
      progress = progress,
      round = state.round.takeIf { hasRounds },
      totalRounds = state.totalRounds.takeIf { hasRounds },
      paused = status.paused,
      countUp = countUp,
    )
  }

  private fun readyTimer(format: BlockFormat, spec: TimerSpec): TimerUi =
    TimerUi(
      phase = RunPhase.Ready,
      remaining = plannedSeconds(format, spec).seconds,
      progress = 0f,
      round = null,
      totalRounds = spec.rounds?.takeIf { it > 1 },
      paused = false,
    )

  /** Planned length of the whole run without the initial countdown. */
  private fun plannedSeconds(format: BlockFormat, spec: TimerSpec): Int =
    when (format) {
      BlockFormat.Amrap -> spec.durationSec ?: 0
      BlockFormat.ForTime -> spec.timeCapSec ?: 0
      BlockFormat.Emom -> (spec.intervalSec ?: 0) * (spec.rounds ?: 0)
      BlockFormat.Intervals,
      BlockFormat.Tabata -> ((spec.workSec ?: 0) + (spec.restSec ?: 0)) * (spec.rounds ?: 0)
      BlockFormat.Sets,
      BlockFormat.Flow -> 0
    }

  private fun TimerPhase.toRunPhase(): RunPhase =
    when (this) {
      TimerPhase.Countdown -> RunPhase.Countdown
      TimerPhase.Work -> RunPhase.Work
      TimerPhase.Rest -> RunPhase.Rest
      TimerPhase.Finished -> RunPhase.Finished
    }
}

private const val MILLIS_PER_MINUTE = 60_000L
