package com.nullnumber1.aifit.core.model

import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.history.runSessionEquipment
import java.util.Locale

/**
 * Checks a parsed [WorkoutPlan] against the rules the JSON Schema cannot express (requirements
 * §5.2). An invalid plan is never shown; the problems are sent back to the model for a repair
 * attempt, so every message names the offending path.
 *
 * @param catalog exercises the model may reference, by id, with the alternative equipment sets each
 *   one needs.
 * @param availableEquipment equipment marked available in the gym inventory; bodyweight is implied.
 */
class WorkoutValidator(
  private val catalog: Map<String, List<List<Equipment>>>,
  availableEquipment: Set<Equipment>,
  private val limits: Limits = Limits(),
) {

  private val available = availableEquipment + Equipment.Bodyweight

  /** Dose and timer bounds; item time defaults to the same limit as a whole block. */
  data class Limits(
    val maxBlockSeconds: Int = MAX_BLOCK_SECONDS,
    val maxIntervalSeconds: Int = MAX_INTERVAL_SECONDS,
    val maxRestSeconds: Int = MAX_REST_SECONDS,
    val maxRounds: Int = MAX_ROUNDS,
    val maxSets: Int = MAX_SETS,
    val maxReps: Int = MAX_REPS,
    val maxItemSeconds: Int = MAX_BLOCK_SECONDS,
    val maxDistanceM: Int = MAX_DISTANCE_M,
    val maxCalories: Int = MAX_CALORIES,
    val maxKg: Double = MAX_KG,
    val minutesTolerance: Int = MINUTES_TOLERANCE,
  )

  /**
   * Checks only what must hold for a stored plan as well: blocks and items are present and the
   * timer parameters fit their format and bounds. Catalog, equipment, doses, loads, texts and
   * duration are generation rules and are deliberately not part of this check.
   */
  fun validateStructure(plan: WorkoutPlan): List<String> = buildList {
    if (plan.blocks.isEmpty()) add("no blocks")
    plan.blocks.forEachIndexed { b, block ->
      val at = "blocks[$b]"
      if (block.items.isEmpty()) add("$at has no items")
      addAll(timerProblems(block, at))
    }
  }

  /**
   * @param targetMinutes the time the owner chose in the check-in, if any.
   * @param lockedBlocks indices of blocks with recorded facts. They are history, not a proposal:
   *   the catalog, equipment, dose and run session rules skip them, because a rework must return
   *   them as they are. The caller checks that they are unchanged. The structure and the duration
   *   cover the whole plan.
   */
  fun validate(
    plan: WorkoutPlan,
    targetMinutes: Int?,
    lockedBlocks: Set<Int> = emptySet(),
  ): List<String> = buildList {
    if (plan.title.isBlank()) add("title is blank")
    if (plan.rationale.isBlank()) add("rationale is blank")
    if (plan.estimatedMinutes <= 0) add("estimatedMinutes must be positive")
    addAll(validateStructure(plan))
    if (plan.isRunSession() && 0 !in lockedBlocks) addAll(runSessionProblems(plan, targetMinutes))
    plan.blocks.forEachIndexed { b, block ->
      if (b in lockedBlocks) return@forEachIndexed
      block.items.forEachIndexed { i, item ->
        addAll(itemProblems(block, item, "blocks[$b].items[$i]"))
      }
    }
    if (targetMinutes != null) addAll(durationProblems(plan, targetMinutes))
  }

  /**
   * Checks the declared duration and the sum of block estimates against the check-in target. There
   * is no lower bound on the sum: the estimate for sets is rough, and
   * [WorkoutPlan.estimatedMinutes] is already checked within the tolerance.
   */
  private fun durationProblems(plan: WorkoutPlan, target: Int): List<String> = buildList {
    val tolerance = limits.minutesTolerance
    if (plan.estimatedMinutes !in (target - tolerance)..(target + tolerance)) {
      add(
        "estimatedMinutes ${plan.estimatedMinutes} is not within $tolerance of the target $target",
      )
    }
    val totalSeconds = plan.blocks.sumOf { it.estimatedSeconds() }
    if (totalSeconds > (target + tolerance) * SECONDS_PER_MINUTE) {
      add("blocks take ${totalSeconds / SECONDS_PER_MINUTE} min, more than the target $target")
    }
  }

  private fun timerProblems(block: Block, at: String): List<String> = buildList {
    val t = block.timer
    fun need(value: Int?, name: String) {
      if (value == null) add("$at: ${block.format} needs timer.$name")
    }
    when (block.format) {
      BlockFormat.Amrap -> need(t.durationSec, "durationSec")
      BlockFormat.Emom -> {
        need(t.intervalSec, "intervalSec")
        need(t.rounds, "rounds")
      }
      // A free run session is uncapped and counts up until the finish button (F18).
      BlockFormat.ForTime -> Unit
      BlockFormat.Intervals,
      BlockFormat.Tabata -> {
        need(t.workSec, "workSec")
        need(t.restSec, "restSec")
        need(t.rounds, "rounds")
      }
      BlockFormat.Sets,
      BlockFormat.Flow -> Unit
    }
    fun range(value: Int?, name: String, max: Int, allowZero: Boolean = false) {
      if (value == null) return
      val min = if (allowZero) 0 else 1
      if (value !in min..max) add("$at: timer.$name $value is outside $min..$max")
    }
    range(t.durationSec, "durationSec", limits.maxBlockSeconds)
    range(t.timeCapSec, "timeCapSec", limits.maxBlockSeconds)
    range(t.intervalSec, "intervalSec", limits.maxIntervalSeconds)
    range(t.workSec, "workSec", limits.maxIntervalSeconds)
    range(t.restSec, "restSec", limits.maxRestSeconds, allowZero = true)
    range(t.rounds, "rounds", limits.maxRounds)
    timedBlockSeconds(block.format, block.timer)
      ?.takeIf { it > limits.maxBlockSeconds }
      ?.let {
        add("$at: block lasts ${it}s, longer than ${limits.maxBlockSeconds}s")
      }
  }

  private fun itemProblems(block: Block, item: Item, at: String): List<String> =
    referenceProblems(item, at) +
      doseProblems(block, item, at) +
      (item.load?.let { loadProblems(it, at) } ?: emptyList())

  private fun referenceProblems(item: Item, at: String): List<String> =
    when {
      item.exerciseId != null && item.newExercise != null ->
        listOf("$at: set either exerciseId or newExercise, not both")
      item.exerciseId != null ->
        runPlaceProblem(item.exerciseId, at)?.let(::listOf) ?: catalogProblems(item.exerciseId, at)
      item.newExercise != null -> newExerciseProblems(item.newExercise, at)
      else -> listOf("$at: exerciseId or newExercise is required")
    }

  private fun doseProblems(block: Block, item: Item, at: String): List<String> = buildList {
    val dose = listOfNotNull(item.reps, item.timeSec, item.distanceM, item.calories)
    if (dose.isEmpty()) add("$at: one of reps, timeSec, distanceM, calories is required")
    if (dose.any { it <= 0 }) add("$at: reps, timeSec, distanceM and calories must be positive")
    fun upper(value: Int?, max: Int, name: String) {
      if (value != null && value > max) add("$at: $name $value is outside 1..$max")
    }
    upper(item.reps, limits.maxReps, "reps")
    upper(item.timeSec, limits.maxItemSeconds, "timeSec")
    upper(item.distanceM, limits.maxDistanceM, "distanceM")
    upper(item.calories, limits.maxCalories, "calories")
    if (block.format == BlockFormat.Sets) {
      if (item.sets == null) add("$at: format sets needs item.sets")
      if (item.reps == null && item.timeSec == null) add("$at: format sets needs reps or timeSec")
    }
    item.sets?.let {
      if (it !in 1..limits.maxSets) add("$at: sets $it is outside 1..${limits.maxSets}")
    }
    item.restSec?.let {
      if (it !in 0..limits.maxRestSeconds)
        add("$at: restSec $it is outside 0..${limits.maxRestSeconds}")
    }
  }

  /**
   * A run the place cannot support is rejected with the same kind of place reason as an exercise
   * whose equipment is unavailable. This also covers a run id filtered out of the catalog.
   */
  private fun runPlaceProblem(id: String, at: String): String? =
    runSessionEquipment(id)
      ?.takeIf { it !in available }
      ?.let { "$at: '$id' needs a ${it.displayName().lowercase(Locale.ROOT)} at this place" }

  /** A run session is one Metcon For Time round with a prescribed distance or time (F18). */
  private fun runSessionProblems(plan: WorkoutPlan, targetMinutes: Int?): List<String> = buildList {
    val block = plan.blocks.single()
    val item = block.items.single()
    val at = "blocks[0]"
    if (block.kind != BlockKind.Metcon) add("$at: run session needs kind metcon")
    if (block.format != BlockFormat.ForTime) add("$at: run session needs format for_time")
    if ((item.sets ?: 1) != 1 || (block.timer.rounds ?: 1) != 1) {
      add("$at: run session needs one round")
    }
    if (item.distanceM == null && item.timeSec == null) {
      add("$at.items[0]: run session needs distanceM or timeSec")
    }
    // A free run has no block estimate: its own time still has to fit the check-in (§5.2).
    if (targetMinutes != null) {
      val allowedSeconds = (targetMinutes + limits.minutesTolerance) * SECONDS_PER_MINUTE
      listOfNotNull(
          item.timeSec?.takeIf { it > allowedSeconds }?.let { "timeSec $it" },
          block.timer.timeCapSec?.takeIf { it > allowedSeconds }?.let { "timeCapSec $it" },
        )
        .forEach { add("run session $it is outside the target $targetMinutes") }
    }
  }

  private fun catalogProblems(id: String, at: String): List<String> {
    val options = catalog[id] ?: return listOf("$at: unknown exerciseId '$id'")
    val missingByOption =
      options
        .ifEmpty { listOf(emptyList()) }
        .map { option ->
          option.filterNot { it in available }
        }
    return if (missingByOption.any { it.isEmpty() }) emptyList()
    else {
      val missing = missingByOption.minBy { it.size }
      listOf("$at: '$id' needs unavailable equipment ${missing.joinToString()}")
    }
  }

  private fun newExerciseProblems(new: NewExercise, at: String): List<String> = buildList {
    if (new.name.isBlank()) add("$at: newExercise.name is blank")
    if (new.description.isBlank()) add("$at: newExercise.description is blank")
    if (new.equipment.isEmpty()) add("$at: newExercise.equipment is empty (use bodyweight)")
    val missing = new.equipment.filterNot { it in available }
    if (missing.isNotEmpty())
      add("$at: newExercise needs unavailable equipment ${missing.joinToString()}")
  }

  private fun loadProblems(load: Load, at: String): List<String> = buildList {
    val set = listOfNotNull(load.kg, load.rpe, load.percent1rm)
    if (set.size != 1) add("$at: load must set exactly one of kg, rpe, percent1rm")
    load.kg?.let {
      if (it <= 0.0 || it > limits.maxKg) add("$at: load.kg $it is outside (0, ${limits.maxKg}]")
    }
    load.rpe?.let { if (it !in RPE_RANGE) add("$at: load.rpe $it is outside 1..10") }
    load.percent1rm?.let {
      if (it !in PERCENT_RANGE) add("$at: load.percent1rm $it is outside 1..100")
    }
  }
}

/** Kept for existing callers; the estimate itself lives in [Block.estimatedSeconds]. */
internal fun estimatedSeconds(block: Block): Int = block.estimatedSeconds()

private const val SECONDS_PER_MINUTE = 60
private const val MAX_BLOCK_SECONDS = 3600
private const val MAX_REPS = 100
private const val MAX_INTERVAL_SECONDS = 600
private const val MAX_REST_SECONDS = 600
private const val MAX_ROUNDS = 100
private const val MAX_SETS = 12
private const val MAX_DISTANCE_M = 10_000
private const val MAX_CALORIES = 300
private const val MAX_KG = 400.0
private const val MINUTES_TOLERANCE = 10
private val RPE_RANGE = 1.0..10.0
private val PERCENT_RANGE = 1.0..100.0
