package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.isRun

/**
 * Turns a validated extraction into repository facts (F19). A run is a set log with a distance.
 * Every run item of [plan] becomes one fact with the total over its repeats, whatever mix of set
 * and run facts the answer has: the storage keeps one log per set, so a total next to the repeats
 * would replace one of them and be added to the rest (#658).
 */
internal fun DebriefResult.toFacts(plan: WorkoutPlan): DebriefFacts {
  val (runSets, otherSets) = sets.partition { plan.isRun(it.blockIndex, it.itemIndex) }
  val setsByRun = runSets.groupBy { it.blockIndex to it.itemIndex }
  val factsByRun = runs.associateBy { it.blockIndex to it.itemIndex }
  return DebriefFacts(
    setLogs =
      otherSets.map { it.toSetLog() } +
        (setsByRun.keys + factsByRun.keys).map { key ->
          runLog(key.first, key.second, factsByRun[key], setsByRun[key].orEmpty())
        },
    metconResults =
      blocks.map { fact ->
        MetconResult(
          blockIndex = fact.blockIndex,
          rounds = fact.rounds,
          extraReps = fact.extraReps,
          timeSec = fact.timeSec,
          cappedOut = fact.cappedOut ?: false,
        )
      },
  )
}

/** Total distance of one run item: the run fact is the total, else the sum of its done [sets]. */
internal fun totalDistanceM(run: RunFact?, sets: List<SetFact>): Double? =
  run?.distanceM ?: sets.valuesOfDone { it.distanceM }?.sum()

/** Total time of one run item, by the same rule as [totalDistanceM]. */
internal fun totalTimeSec(run: RunFact?, sets: List<SetFact>): Int? =
  run?.timeSec ?: sets.valuesOfDone { it.timeSec }?.sum()

/** Null unless every done set has the value: a part of the repeats is not the total. */
private fun <T : Any> List<SetFact>.valuesOfDone(value: (SetFact) -> T?): List<T>? {
  val done = filter { it.done }
  return done.mapNotNull(value).takeIf { it.isNotEmpty() && it.size == done.size }
}

private fun WorkoutPlan.isRun(block: Int, item: Int): Boolean =
  blocks.getOrNull(block)?.items?.getOrNull(item)?.isRun() == true

private fun runLog(block: Int, item: Int, run: RunFact?, sets: List<SetFact>): SetLog {
  val distanceM = totalDistanceM(run, sets)
  val timeSec = totalTimeSec(run, sets)
  // A measured run is done even when its set fact says that it was skipped (#622).
  val measured = (distanceM ?: 0.0) > 0 || (timeSec ?: 0) > 0
  return SetLog(
    blockIndex = block,
    itemIndex = item,
    setIndex = 0,
    // A weight or a rep count belongs to the run only when all its done repeats agree on it.
    kg = sets.valuesOfDone { it.kg }?.distinct()?.singleOrNull(),
    reps = sets.valuesOfDone { it.reps }?.distinct()?.singleOrNull(),
    timeSec = timeSec,
    done = sets.isEmpty() || sets.any { it.done } || measured,
    distanceM = distanceM,
  )
}

private fun SetFact.toSetLog() =
  SetLog(
    blockIndex = blockIndex,
    itemIndex = itemIndex,
    setIndex = setIndex,
    kg = kg,
    reps = reps,
    timeSec = timeSec,
    done = done,
    distanceM = distanceM,
  )
