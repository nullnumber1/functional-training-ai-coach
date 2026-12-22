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
import com.nullnumber1.aifit.core.model.withMergedIds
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
   * Rows of the in-workout log table: one per planned set of a sets block, otherwise one per item
   * round, each with the logged fact when there is one (F8, F18). Every planned item gets a row, so
   * the table describes the block instead of only its runs.
   */
  fun setRows(
    block: Block,
    blockUi: BlockUi,
    blockIndex: Int,
    logs: List<SetLog>,
    exercises: List<Exercise> = emptyList(),
  ): List<SetRowUi> {
    val patterns = exercises.associate { it.id.value to it.pattern }.withMergedIds()
    val byKey =
      logs.filter { it.blockIndex == blockIndex }.associateBy { it.itemIndex to it.setIndex }
    return block.items.flatMapIndexed { itemIndex, item ->
      val pattern = item.exerciseId?.let(patterns::get) ?: item.newExercise?.pattern
      val run = isRun(item, pattern)
      // A run in a sets block is logged once as a run, not twice with a shared fact key. A
      // plan-only item of a timed block gets one line: repeating it per timer round adds nothing.
      val count =
        when {
          run -> logRounds(block, item)
          block.format == BlockFormat.Sets -> item.sets ?: 0
          else -> 1
        }
      val name = blockUi.items.getOrNull(itemIndex)?.name.orEmpty()
      (0 until count).map { round ->
        val log = byKey[itemIndex to round]
        if (run) {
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
            plannedCalories = item.calories,
          )
        } else {
          SetRowUi(
            itemIndex = itemIndex,
            setIndex = round,
            exerciseName = name,
            plannedKg = item.load?.kg,
            plannedReps = item.reps,
            loggedKg = log?.kg,
            loggedReps = log?.reps,
            done = log?.done == true,
            blockIndex = blockIndex,
            plannedDistanceM = item.distanceM?.toDouble(),
            plannedTimeSec = item.timeSec,
            // A timed block records its result once, through the block result sheet, not per item.
            interactive = block.format == BlockFormat.Sets,
            plannedCalories = item.calories,
          )
        }
      }
    }
  }

  /**
   * A run is a distance-prescribed item with no planned reps whose catalog pattern is not a carry,
   * or a locomotion item without planned reps (a time-only run needs that catalog pattern). Jumps
   * share the locomotion pattern with runs but are dosed in reps, and a distance carry is not a
   * run: both keep their own dose in the log instead of a run line (F8, F18).
   */
  private fun isRun(item: Item, pattern: MovementPattern?): Boolean =
    item.reps == null &&
      pattern != MovementPattern.Carry &&
      (item.distanceM != null || pattern == MovementPattern.Locomotion)

  /**
   * Log rounds of one item in any block format: every timer round for interval-like formats,
   * otherwise its planned sets. An item without a set count still has one line (F8, F18).
   */
  fun logRounds(block: Block, item: Item): Int =
    when (block.format) {
      BlockFormat.Intervals,
      BlockFormat.Tabata,
      BlockFormat.Emom -> block.timer.rounds?.coerceAtLeast(1) ?: 1
      else -> item.sets?.coerceAtLeast(1) ?: 1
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
   * The automatic position. A Sets block shows the first item in block order that still has rests
   * to count (#439); an item planned without rest cannot be counted by rests, so it is skipped and
   * reached only by a swipe. When no item can be counted by rests at all, the first item with an
   * unmarked set is used, as before. When nothing is left, the last item stays shown. An EMOM
   * position follows the timer's interval; other timed formats have no step-by-step position.
   */
  fun currentItemIndex(block: Block, done: Set<Pair<Int, Int>>, round: Int?): Int? =
    when (block.format) {
      BlockFormat.Sets -> setsItemIndex(block, done)
      BlockFormat.Emom -> emomItemIndex(block.items.size, round)
      else -> null
    }

  /**
   * Position the hero shows. A manual page wins for every format except EMOM, whose page follows
   * the interval. A Sets page whose sets are all done is shown too (#439): the owner may look back
   * at a finished item, and the pager moves on only when a counted rest completes the shown item.
   */
  fun shownItemIndex(block: Block, done: Set<Pair<Int, Int>>, round: Int?, manual: Int?): Int? {
    if (block.items.isEmpty()) return null
    val automatic = currentItemIndex(block, done, round) ?: 0
    val page = manual?.takeIf { it in block.items.indices }
    return when {
      page == null -> automatic
      block.format == BlockFormat.Emom -> automatic
      else -> page
    }
  }

  private fun setsItemIndex(block: Block, done: Set<Pair<Int, Int>>): Int? {
    if (block.items.isEmpty()) return null
    fun planned(index: Int) = block.items[index].sets ?: 0
    fun open(index: Int) = (0 until planned(index)).any { (index to it) !in done }
    val countable =
      block.items.indices.filter { planned(it) > 0 && (block.items[it].restSec ?: 0) > 0 }
    val candidates = countable.ifEmpty { block.items.indices.toList() }
    return candidates.firstOrNull(::open) ?: block.items.lastIndex
  }

  /**
   * Measured work time of a finished timed run in whole seconds: total elapsed without the initial
   * countdown, never below zero (F7). Shared by the finished For Time clock and the timer draft.
   */
  fun measuredWorkSeconds(totalElapsed: Duration): Int =
    (totalElapsed - TimerEngine.COUNTDOWN)
      .coerceAtLeast(Duration.ZERO)
      .inWholeSeconds
      .coerceAtMost(Int.MAX_VALUE.toLong())
      .toInt()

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
    // For Time counts up in Work and keeps its measured work time in Finished; a rest-only timer is
    // not a result, and the initial countdown and every other format still count down (F7).
    val countUp =
      format == BlockFormat.ForTime &&
        (state.phase == TimerPhase.Work || (state.phase == TimerPhase.Finished && !status.restOnly))
    val remaining =
      when {
        countUp && state.phase == TimerPhase.Finished ->
          measuredWorkSeconds(state.totalElapsed).seconds
        countUp -> state.phaseElapsed
        else -> state.phaseRemaining
      }
    return TimerUi(
      phase = state.phase.toRunPhase(),
      remaining = remaining,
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
