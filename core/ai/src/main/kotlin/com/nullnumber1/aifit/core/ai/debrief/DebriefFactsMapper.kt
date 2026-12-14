package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog

/** Turns a validated extraction into repository facts (F19). A run is a set log with a distance. */
internal fun DebriefResult.toFacts(): DebriefFacts =
  DebriefFacts(
    setLogs =
      sets.map { fact ->
        SetLog(
          blockIndex = fact.blockIndex,
          itemIndex = fact.itemIndex,
          setIndex = fact.setIndex,
          kg = fact.kg,
          reps = fact.reps,
          timeSec = fact.timeSec,
          done = fact.done,
          distanceM = fact.distanceM,
        )
      } +
        runs.map { fact ->
          SetLog(
            blockIndex = fact.blockIndex,
            itemIndex = fact.itemIndex,
            setIndex = 0,
            kg = null,
            reps = null,
            timeSec = fact.timeSec,
            done = true,
            distanceM = fact.distanceM,
          )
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
