package com.nullnumber1.aifit.core.ai.debrief.acceptance

import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.debrief.AlwaysOnline
import com.nullnumber1.aifit.core.ai.debrief.DebriefExchange
import com.nullnumber1.aifit.core.ai.debrief.DebriefResult
import com.nullnumber1.aifit.core.ai.debrief.ProcessPendingDebriefs
import com.nullnumber1.aifit.core.ai.debrief.RunFact
import com.nullnumber1.aifit.core.ai.debrief.SetFact
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.DebriefExtraction
import com.nullnumber1.aifit.core.ai.usecase.ExtractDebriefFactory
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.ai.usecase.FakeSettings
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

/**
 * Acceptance tests of #622, criterion 3: whatever mix of set and run facts the provider returns for
 * one run item, exactly one fact leaves the AI layer. The tests go through the public entry points
 * and do not depend on where the facts are merged.
 */
class RunFactAcceptanceTest {

  @Test
  fun `a set fact and a run fact of a free run give one fact`() = runTest {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, done = true)),
        runs = listOf(RunFact(0, 0, distanceM = 5_000.0, timeSec = 1_500)),
      )

    val log = extract(runPlan(), answer).setLogs.single()

    assertEquals(Triple(0, 0, 0), Triple(log.blockIndex, log.itemIndex, log.setIndex))
    assertEquals(5_000.0, log.distanceM)
    assertEquals(1_500, log.timeSec)
    assertEquals(true, log.done)
  }

  @Test
  fun `distance and time of the run fact win over the set fact`() = runTest {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, done = true, distanceM = 3_000.0)),
        runs = listOf(RunFact(0, 0, distanceM = 3_200.0, timeSec = 960)),
      )

    val log = extract(runPlan(distanceM = 3_000), answer).setLogs.single()

    assertEquals(3_200.0, log.distanceM)
    assertEquals(960, log.timeSec)
  }

  @Test
  fun `a value that only the set fact has is kept`() = runTest {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, done = true, kg = 10.0, distanceM = 3_000.0)),
        runs = listOf(RunFact(0, 0, distanceM = null, timeSec = 960)),
      )

    val log = extract(runPlan(distanceM = 3_000), answer).setLogs.single()

    assertEquals(3_000.0, log.distanceM)
    assertEquals(960, log.timeSec)
    assertEquals(10.0, log.kg)
  }

  @Test
  fun `a pending debrief stores one fact for the run`() = runTest {
    val answer =
      DebriefResult(
        sets = listOf(SetFact(0, 0, 0, done = true)),
        runs = listOf(RunFact(0, 0, distanceM = 5_000.0, timeSec = 1_500)),
      )
    val workouts = PendingRun(runPlan())
    val processor =
      ProcessPendingDebriefs(
        workouts,
        settings,
        FakeCatalog(emptyList()),
        ChatClientProvider { AnsweringClient(answer) },
        AlwaysOnline,
      )

    assertEquals(1, processor())

    val log = workouts.saved.single().setLogs.single()
    assertEquals(5_000.0, log.distanceM)
    assertEquals(1_500, log.timeSec)
  }

  @Test
  fun `a run fact without a set fact and facts of other items stay as they are`() = runTest {
    val run = runPlan()
    val plan = run.copy(blocks = listOf(squatBlock) + run.blocks)
    val answer =
      DebriefResult(
        sets =
          listOf(
            SetFact(0, 0, 0, done = true, reps = 5, kg = 80.0),
            SetFact(0, 0, 1, done = true, reps = 4, kg = 80.0),
          ),
        runs = listOf(RunFact(1, 0, distanceM = 5_000.0, timeSec = 1_500)),
      )

    val logs = extract(plan, answer).setLogs

    assertEquals(
      setOf(
        SetLog(0, 0, 0, 80.0, 5, null, true),
        SetLog(0, 0, 1, 80.0, 4, null, true),
        SetLog(1, 0, 0, null, null, 1_500, true, 5_000.0),
      ),
      logs.toSet(),
    )
    assertEquals(3, logs.size)
  }

  private suspend fun extract(plan: WorkoutPlan, answer: DebriefResult): DebriefFacts {
    val runner =
      ExtractDebriefFactory(settings, ChatClientProvider { AnsweringClient(answer) }).create(plan)
    return assertIs<DebriefExtraction.Extracted>(runner(DebriefExchange("Synthetic note."))).facts
  }
}

private val settings =
  FakeSettings(
    AiSettings("https://example.test/v1/", "synthetic-model", 20_000, true),
    "synthetic-key",
  )

private val timer = TimerSpec(null, null, null, null, null, null)

private fun item(id: String, sets: Int, reps: Int? = null, distanceM: Int? = null) =
  Item(
    exerciseId = id,
    newExercise = null,
    sets = sets,
    reps = reps,
    timeSec = null,
    distanceM = distanceM,
    calories = null,
    load = null,
    restSec = null,
    note = null,
  )

private val squatBlock =
  Block(
    BlockKind.Strength,
    BlockFormat.Sets,
    timer,
    listOf(item("Barbell_Squat", sets = 2, reps = 5)),
    null,
  )

/** The plan of a run started from Today: one run item and, by default, no planned distance. */
private fun runPlan(distanceM: Int? = null) =
  WorkoutPlan(
    title = "Run",
    rationale = "",
    estimatedMinutes = 60,
    blocks =
      listOf(
        Block(
          BlockKind.Metcon,
          BlockFormat.ForTime,
          timer,
          listOf(item("outdoor_run", sets = 1, distanceM = distanceM)),
          null,
        ),
      ),
  )

/** One synthetic provider answer; a second request is a failure of the test. */
private class AnsweringClient(private val answer: DebriefResult) : ChatClient {
  private var requests = 0

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    check(++requests == 1) { "the synthetic answer was rejected: ${messages.last().content}" }
    return AiResult.Success(ChatCompletion(Json.encodeToString(answer), null, "stop"))
  }

  override fun close() = Unit
}

private val unusedWorkouts: WorkoutRepository =
  Proxy.newProxyInstance(
    WorkoutRepository::class.java.classLoader,
    arrayOf(WorkoutRepository::class.java),
  ) { _, method, _ ->
    error("${method.name} is not used by a pending debrief")
  } as WorkoutRepository

private class PendingRun(plan: WorkoutPlan) : WorkoutRepository by unusedWorkouts {
  val saved = mutableListOf<DebriefFacts>()
  private val at = Instant.fromEpochMilliseconds(1_000)
  private val record =
    WorkoutRecord(
      id = "synthetic-run",
      createdAt = at,
      status = WorkoutStatus.Completed,
      checkin = null,
      plan = plan,
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = Feedback(7, "Synthetic note.", emptyMap()),
      completedAt = at,
      debriefPending = true,
    )

  override suspend fun pendingDebrief(): List<WorkoutRecord> = listOf(record)

  override suspend fun savePendingDebriefFacts(id: String, facts: DebriefFacts) {
    saved += facts
  }
}
