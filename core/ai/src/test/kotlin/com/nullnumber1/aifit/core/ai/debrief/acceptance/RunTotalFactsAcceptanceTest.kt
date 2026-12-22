package com.nullnumber1.aifit.core.ai.debrief.acceptance

import com.nullnumber1.aifit.core.ai.debrief.AlwaysOnline
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.debrief.DebriefResult
import com.nullnumber1.aifit.core.ai.debrief.MissingField
import com.nullnumber1.aifit.core.ai.debrief.ProcessPendingDebriefs
import com.nullnumber1.aifit.core.ai.debrief.RunFact
import com.nullnumber1.aifit.core.ai.debrief.SetFact
import com.nullnumber1.aifit.core.ai.prompt.SystemPrompts
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.ExtractDebriefFactory
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.summary.HistorySummaryCalculator
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Acceptance tests of #658 below the screen: whatever mix of facts the provider returns, a run item
 * leaves the AI layer as one fact with the total distance and the total time. The tests use the
 * public entry points and do not depend on where the total is built.
 */
class RunTotalFactsAcceptanceTest {
  private val intervals = planOf(plannedItem("outdoor_run", sets = 4, distanceM = 400))

  @Test
  fun `the total of the run fact is stored once and not next to the repeats`() = runTest {
    val answer =
      DebriefResult(
        sets = List(4) { SetFact(0, 0, it, done = true, distanceM = 400.0) },
        runs = listOf(RunFact(0, 0, distanceM = 1_600.0, timeSec = 480)),
      )

    val logs = extract(intervals, answer).facts.setLogs

    assertEquals(1_600.0, historyDistance(intervals, logs), "distance in the exercise history")
    assertRun(logs, distanceM = 1_600.0, timeSec = 480)
  }

  @Test
  fun `set facts without a run fact add up to the total`() = runTest {
    val answer =
      DebriefResult(
        sets = List(4) { SetFact(0, 0, it, done = true, distanceM = 400.0, timeSec = 120) },
      )

    assertRun(extract(intervals, answer).facts.setLogs, distanceM = 1_600.0, timeSec = 480)
  }

  @Test
  fun `the total time is unknown when a done set has no time`() = runTest {
    val answer =
      DebriefResult(
        sets =
          List(4) {
            val time = if (it == 2) null else 120
            SetFact(0, 0, it, done = true, distanceM = 400.0, timeSec = time)
          },
      )

    assertRun(extract(intervals, answer).facts.setLogs, distanceM = 1_600.0, timeSec = null)
  }

  @Test
  fun `a skipped set does not count in the total`() = runTest {
    val answer =
      DebriefResult(
        sets =
          List(3) { SetFact(0, 0, it, done = true, distanceM = 400.0, timeSec = 120) } +
            SetFact(0, 0, 3, done = false),
      )

    assertRun(extract(intervals, answer).facts.setLogs, distanceM = 1_200.0, timeSec = 360)
  }

  @Test
  fun `a run fact without a distance takes the sum of the sets`() = runTest {
    val answer =
      DebriefResult(
        sets = List(4) { SetFact(0, 0, it, done = true, distanceM = 400.0) },
        runs = listOf(RunFact(0, 0, distanceM = null, timeSec = 480)),
      )

    assertRun(extract(intervals, answer).facts.setLogs, distanceM = 1_600.0, timeSec = 480)
  }

  @Test
  fun `a distance that one done set lacks stays unknown`() = runTest {
    val answer =
      DebriefResult(
        sets =
          List(4) {
            SetFact(0, 0, it, done = true, distanceM = if (it == 0) null else 400.0)
          },
        runs = listOf(RunFact(0, 0, distanceM = null, timeSec = 480)),
      )

    assertRun(extract(intervals, answer).facts.setLogs, distanceM = null, timeSec = 480)
  }

  @Test
  fun `a run without sets keeps its total`() = runTest {
    val plan = planOf(plannedItem("outdoor_run", sets = null, distanceM = 400))
    val answer = DebriefResult(runs = listOf(RunFact(0, 0, distanceM = 2_400.0, timeSec = 720)))

    assertRun(extract(plan, answer).facts.setLogs, distanceM = 2_400.0, timeSec = 720)
  }

  @Test
  fun `a run from Today keeps the values that only its set fact has`() = runTest {
    listOf("outdoor_run", "treadmill_run").forEach { id ->
      val answer =
        DebriefResult(
          sets = listOf(SetFact(0, 0, 0, done = true, distanceM = 5_000.0, timeSec = 1_500)),
        )

      val logs = extract(planOf(plannedItem(id, sets = 1)), answer).facts.setLogs

      assertRun(logs, distanceM = 5_000.0, timeSec = 1_500, message = id)
    }
  }

  @Test
  fun `a run with a planned distance keeps the time of its set fact`() = runTest {
    val plan = planOf(plannedItem("outdoor_run", sets = 1, distanceM = 400))
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, done = true, distanceM = 400.0, timeSec = 95)),
      )

    assertRun(extract(plan, answer).facts.setLogs, distanceM = 400.0, timeSec = 95)
  }

  @Test
  fun `the question about the missing time of a run from Today is kept`() = runTest {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, done = true, distanceM = 5_000.0)),
        missing = listOf(MissingField(0, 0, 0, "timeSec")),
        question = "How long did the run take?",
      )

    val extraction = extract(planOf(plannedItem("outdoor_run", sets = 1)), answer)

    assertEquals("How long did the run take?", extraction.question)
  }

  @Test
  fun `a time that the set fact already has is not asked for`() = runTest {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, done = true, distanceM = 5_000.0, timeSec = 1_500)),
        missing = listOf(MissingField(0, 0, null, "timeSec")),
        question = "How long did the run take?",
      )

    val extraction = extract(planOf(plannedItem("outdoor_run", sets = 1)), answer)

    assertNull(extraction.question)
  }

  @Test
  fun `other exercises keep one fact per set and lose values outside their plan`() = runTest {
    val plan =
      planOf(
        plannedItem("Barbell_Squat", sets = 2, reps = 5),
        plannedItem("plank", sets = 1, timeSec = 60),
      )
    val answer =
      DebriefResult(
        sets =
          listOf(
            SetFact(0, 0, 0, done = true, reps = 5, kg = 80.0, timeSec = 40),
            SetFact(0, 0, 1, done = true, reps = 4, kg = 80.0),
            SetFact(1, 0, 0, done = true, timeSec = 55, distanceM = 10.0),
          ),
      )

    val logs = extract(plan, answer).facts.setLogs

    assertEquals(3, logs.size)
    assertEquals(
      setOf(
        SetLog(0, 0, 0, 80.0, 5, null, true),
        SetLog(0, 0, 1, 80.0, 4, null, true),
        SetLog(1, 0, 0, null, null, 55, true),
      ),
      logs.toSet(),
    )
  }

  @Test
  fun `a dropped request leaves the debrief pending and the next one stores one total`() = runTest {
    val answer =
      DebriefResult(
        sets = List(4) { SetFact(0, 0, it, done = true, distanceM = 400.0) },
        runs = listOf(RunFact(0, 0, distanceM = 1_600.0, timeSec = 480)),
      )
    val provider = RunTotalProvider(null, answer)
    val workouts = PendingRunTotal(intervals)
    val processor =
      ProcessPendingDebriefs(
        workouts,
        runTotalSettings,
        FakeCatalog(emptyList()),
        ChatClientProvider { provider },
        AlwaysOnline,
      )

    assertEquals(0, processor())
    assertEquals(0, workouts.stored.size)
    assertEquals(1, processor())

    assertEquals(1, workouts.stored.size)
    assertRun(workouts.stored.first().setLogs, distanceM = 1_600.0, timeSec = 480)
  }

  @Test
  fun `a set outside an edited plan is rejected and the corrected answer gives the total`() =
    runTest {
      val edited = planOf(plannedItem("outdoor_run", sets = 3, distanceM = 400))
      val sets = List(4) { SetFact(0, 0, it, done = true, distanceM = 400.0) }
      val provider =
        RunTotalProvider(DebriefResult(sets = sets), DebriefResult(sets = sets.take(3)))

      val logs = extract(edited, provider).facts.setLogs

      assertEquals(2, provider.requests.size)
      assertRun(logs, distanceM = 1_200.0, timeSec = null)
    }

  @Test
  fun `the request uses a new prompt version that calls the run fact a total`() = runTest {
    val provider = RunTotalProvider(DebriefResult())

    extract(intervals, provider)

    assertNotEquals(SystemPrompts.debrief(2), SystemPrompts.debrief())
    assertEquals(1, provider.requests.size)
    val system = provider.requests.first().first().content
    assertTrue(system.contains("total", ignoreCase = true), system)
  }

  private suspend fun extract(plan: WorkoutPlan, answer: DebriefResult) =
    extract(plan, RunTotalProvider(answer))

  private suspend fun extract(
    plan: WorkoutPlan,
    provider: RunTotalProvider,
  ): DebriefExtraction.Extracted {
    val runner =
      ExtractDebriefFactory(runTotalSettings, ChatClientProvider { provider }).create(plan)
    return assertIs<DebriefExtraction.Extracted>(runner(DebriefExchange("Synthetic note.")))
  }

  private fun assertRun(
    logs: List<SetLog>,
    distanceM: Double?,
    timeSec: Int?,
    message: String = "run",
  ) {
    assertEquals(1, logs.size, "$message: one fact expected, got $logs")
    val log = logs.first()
    assertEquals(Triple(0, 0, 0), Triple(log.blockIndex, log.itemIndex, log.setIndex), message)
    assertEquals(distanceM, log.distanceM, message)
    assertEquals(timeSec, log.timeSec, message)
    assertTrue(log.done, message)
  }

  /** The storage keeps one log per block, item and set, and the last one wins. */
  private fun historyDistance(plan: WorkoutPlan, logs: List<SetLog>): Double? {
    val stored = logs.associateBy { Triple(it.blockIndex, it.itemIndex, it.setIndex) }
    val summary =
      HistorySummaryCalculator.calculate(
        records = listOf(completedRecord(plan, stored.values.toList(), pending = false)),
        patternsById = emptyMap(),
        zone = ZoneId.of("UTC"),
        today = LocalDate.of(2026, 12, 22),
      )
    assertEquals(1, summary.exercises.size)
    return summary.exercises.first().last.distanceM
  }
}
