package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.SetLog
import kotlin.test.Test
import kotlin.test.assertEquals

/** How the set facts and the run fact of one item become one stored fact (#622, #658). */
class DebriefFactsMapperTest {

  @Test
  fun `a measured run is done even when its set fact says it was skipped`() {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, done = false)),
        runs = listOf(RunFact(0, 0, distanceM = 5_000.0)),
      )

    assertEquals(
      listOf(SetLog(0, 0, 0, null, null, null, true, 5_000.0)),
      answer.toFacts(runPlan(sets = 1)).setLogs,
    )
  }

  @Test
  fun `an empty run fact does not turn a skipped run into a done one`() {
    val answer =
      DebriefResult(sets = listOf(SetFact(0, 0, 0, done = false)), runs = listOf(RunFact(0, 0)))

    assertEquals(
      listOf(SetLog(0, 0, 0, null, null, null, false)),
      answer.toFacts(runPlan(sets = 1)).setLogs,
    )
  }

  @Test
  fun `the run fact replaces the facts of the repeats and keeps their common weight`() {
    val sets = List(4) { SetFact(0, 0, it, done = true, kg = 10.0, distanceM = 400.0) }
    val answer =
      DebriefResult(sets = sets, runs = listOf(RunFact(0, 0, distanceM = 1_600.0, timeSec = 480)))

    assertEquals(
      listOf(SetLog(0, 0, 0, 10.0, null, 480, true, 1_600.0)),
      answer.toFacts(runPlan(sets = 4)).setLogs,
    )
  }

  @Test
  fun `a weight of only some done repeats or of a skipped one is not the weight of the run`() {
    val done = SetFact(0, 0, 0, done = true, distanceM = 400.0)
    val partly = listOf(done.copy(kg = 10.0), done.copy(setIndex = 1))
    val skipped = listOf(done, SetFact(0, 0, 1, done = false, kg = 10.0))

    listOf(partly to 800.0, skipped to 400.0).forEach { (sets, distanceM) ->
      assertEquals(
        listOf(SetLog(0, 0, 0, null, null, null, true, distanceM)),
        DebriefResult(sets = sets).toFacts(runPlan(sets = 2)).setLogs,
      )
    }
  }

  @Test
  fun `a run whose repeats were all skipped has no total`() {
    val answer = DebriefResult(sets = List(2) { SetFact(0, 0, it, done = false) })

    assertEquals(
      listOf(SetLog(0, 0, 0, null, null, null, false)),
      answer.toFacts(runPlan(sets = 2)).setLogs,
    )
  }

  private fun runPlan(sets: Int) =
    WorkoutPlan(
      title = "Run",
      rationale = "",
      estimatedMinutes = 30,
      blocks =
        listOf(
          Block(
            BlockKind.Metcon,
            BlockFormat.ForTime,
            TimerSpec(null, null, null, null, null, null),
            listOf(Item("outdoor_run", null, sets, null, null, 400, null, null, null, null)),
            null,
          ),
        ),
    )
}
