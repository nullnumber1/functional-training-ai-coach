package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog

/**
 * Turns a validated extraction into repository facts (F19). A run is a set log with a distance. The
 * answer may describe one run both as a set and as a run; for an item of [plan] with a single set
 * the two become one fact, because storage and the review keep one fact per set (#622).
 */
internal fun DebriefResult.toFacts(plan: WorkoutPlan): DebriefFacts {
  val runsByItem = runs.associateBy { it.blockIndex to it.itemIndex }
  val merged = mutableSetOf<RunFact>()
  val setLogs = sets.map { fact ->
    val run =
      runsByItem[fact.blockIndex to fact.itemIndex]?.takeIf {
        plan.hasSingleSet(it.blockIndex, it.itemIndex)
      }
    if (run == null) {
      fact.toSetLog()
    } else {
      merged += run
      fact.toSetLog().withRun(run)
    }
  }
  return DebriefFacts(
    setLogs = setLogs + runs.filterNot { it in merged }.map { it.toSetLog() },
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

private fun WorkoutPlan.hasSingleSet(block: Int, item: Int): Boolean =
  blocks.getOrNull(block)?.items?.getOrNull(item)?.sets == 1

/** The run fact owns distance and time; a value only the set fact has is kept. */
private fun SetLog.withRun(run: RunFact): SetLog {
  val measured = (run.distanceM ?: 0.0) > 0 || (run.timeSec ?: 0) > 0
  return copy(
    timeSec = run.timeSec ?: timeSec,
    distanceM = run.distanceM ?: distanceM,
    done = done || measured,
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

private fun RunFact.toSetLog() =
  SetLog(
    blockIndex = blockIndex,
    itemIndex = itemIndex,
    setIndex = 0,
    kg = null,
    reps = null,
    timeSec = timeSec,
    done = true,
    distanceM = distanceM,
  )
