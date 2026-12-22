package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.StreamUpdate
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.FakeCatalog
import com.nullnumber1.aifit.core.ai.usecase.FakeSettings
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.FactSource
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private fun unused(): Nothing = throw UnsupportedOperationException("not used in this test")

private val at = Instant.fromEpochMilliseconds(1_000)

private fun pendingRecord(id: String = "w1"): WorkoutRecord =
  WorkoutRecord(
    id = id,
    createdAt = at,
    status = WorkoutStatus.Completed,
    checkin = null,
    plan = debriefPlan,
    promptVersion = 1,
    edits = emptyList(),
    setLogs = emptyList(),
    metconResults = listOf(MetconResult(1, null, null, null, false, FactSource.Timer)),
    feedback = Feedback(7, "All done.", emptyMap()),
    completedAt = at,
    debriefPending = true,
  )

private class AnsweringClient(
  vararg answers: AiResult<ChatCompletion>,
  private val before: suspend () -> Unit = {},
) : ChatClient {
  val messages = mutableListOf<List<ChatMessage>>()
  private val queued = answers.toMutableList()

  override suspend fun completeStream(
    messages: List<ChatMessage>,
    schema: kotlinx.serialization.json.JsonObject,
    schemaName: String,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> {
    before()
    check(queued.isNotEmpty()) { "unexpected extra request" }
    this.messages += messages
    return queued.removeAt(0)
  }

  override suspend fun completeTextStream(
    messages: List<ChatMessage>,
    maxTokens: Int,
    onUpdate: suspend (StreamUpdate) -> Unit,
  ): AiResult<ChatCompletion> = unused()

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: kotlinx.serialization.json.JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = unused()

  override suspend fun completeText(
    messages: List<ChatMessage>,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = unused()

  override fun errorDetail(text: String): String = text

  override fun close() = Unit
}

private class PendingWorkouts(var rows: List<WorkoutRecord>) : WorkoutRepository {
  val saved = mutableListOf<Pair<String, DebriefFacts>>()
  var pendingFailures = 0

  override fun observeAll(): Flow<List<WorkoutRecord>> = flowOf(rows)

  override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(rows.firstOrNull { it.id == id })

  override suspend fun get(id: String): WorkoutRecord? = rows.firstOrNull { it.id == id }

  override fun observeNext(): Flow<WorkoutRecord?> = flowOf(null)

  override suspend fun recent(limit: Int): List<WorkoutRecord> = unused()

  override suspend fun completedCount(): Int = unused()

  override suspend fun all(): List<WorkoutRecord> = rows

  override suspend fun pendingDebrief(): List<WorkoutRecord> {
    if (pendingFailures > 0) {
      pendingFailures--
      throw java.io.IOException("synthetic store failure")
    }
    return rows
  }

  override suspend fun savePendingDebriefFacts(id: String, facts: DebriefFacts) {
    // The repository stamps the source and clears the flag; mirror that on this fake.
    saved +=
      id to
        facts.copy(
          setLogs = facts.setLogs.map { it.copy(source = FactSource.Debrief) },
          metconResults = facts.metconResults.map { it.copy(source = FactSource.Debrief) },
        )
    rows = rows.filterNot { it.id == id }
  }

  override suspend fun createGenerated(
    plan: com.nullnumber1.aifit.core.model.WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String = unused()

  override suspend fun applyEdit(id: String, edit: Edit) = unused()

  override suspend fun start(id: String) = unused()

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) = unused()

  override suspend fun logSet(id: String, log: SetLog) = unused()

  override suspend fun saveMetconResult(id: String, result: MetconResult) = unused()

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) = unused()

  override suspend fun cancel(id: String) = unused()

  override suspend fun restart(id: String) = unused()

  override suspend fun delete(id: String) = unused()

  override suspend fun replaceAll(records: List<WorkoutRecord>) = unused()

  override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean = unused()
}

private class TestEnv(
  client: ChatClient,
  key: String? = "synthetic-key",
  online: Boolean = true,
  val network: NetworkStatus =
    object : NetworkStatus {
      override val online: Flow<Boolean> = flowOf(online)
    },
) {
  val workouts = PendingWorkouts(listOf(pendingRecord()))
  val settings = FakeSettings(AiSettings("https://example.test/v1/", "model", 20_000, true), key)
  val catalog =
    FakeCatalog(
      listOf(
        Exercise(ExerciseId("bench"), "Bench press", MovementPattern.PushHorizontal, emptyList()),
      ),
    )
  val processor =
    ProcessPendingDebriefs(
      workouts,
      settings,
      catalog,
      ChatClientProvider { client },
      network,
    )
}

private fun success() =
  AiResult.Success(ChatCompletion(Json.encodeToString(completeResult()), null, "stop"))

class ProcessPendingDebriefsTest {

  @Test
  fun `a pending debrief with a key and network runs once and writes facts`() = runTest {
    val client = AnsweringClient(success())
    val env = TestEnv(client)

    assertEquals(1, env.processor())

    assertEquals(1, client.messages.size)
    assertTrue(NO_QUESTION_INSTRUCTION in client.messages.single().first().content)
    assertTrue("All done." in client.messages.single().last().content)
    assertEquals("w1", env.workouts.saved.single().first)
    val facts = env.workouts.saved.single().second
    assertEquals(7, facts.setLogs.size)
    assertEquals(listOf(FactSource.Debrief), facts.setLogs.map { it.source }.distinct())
    assertEquals(1, facts.metconResults.size)
    assertEquals(5, facts.metconResults.single().rounds)
    assertTrue(facts.setLogs.any { it.distanceM == 3000.0 })
    assertTrue(env.workouts.rows.isEmpty())
  }

  @Test
  fun `a pending debrief resends its stored follow-up turns`() = runTest {
    val client = AnsweringClient(success())
    val env = TestEnv(client)
    env.workouts.rows =
      listOf(
        pendingRecord()
          .copy(
            feedback =
              Feedback(
                7,
                "All done.",
                emptyMap(),
                listOf(FollowUpTurn("How much weight?", "20 kg")),
              ),
          ),
      )

    assertEquals(1, env.processor())

    val exchange = client.messages.single().last().content
    assertTrue("Question: How much weight?" in exchange)
    assertTrue("Answer: 20 kg" in exchange)
  }

  @Test
  fun `a failed extraction stays pending and is retried on the next start`() = runTest {
    val client =
      AnsweringClient(
        AiResult.Failure(AiError.Timeout),
        success(),
      )
    val env = TestEnv(client)

    assertEquals(0, env.processor())
    assertTrue(env.workouts.rows.single().debriefPending)
    assertTrue(env.workouts.saved.isEmpty())

    assertEquals(1, env.processor())
    assertEquals(1, env.workouts.saved.size)
    assertEquals(2, client.messages.size)
  }

  @Test
  fun `no key or no network leaves the debrief pending without a request`() = runTest {
    val noKeyClient = AnsweringClient(success())
    assertEquals(0, TestEnv(noKeyClient, key = null).processor())
    assertTrue(noKeyClient.messages.isEmpty())

    val offlineClient = AnsweringClient(success())
    val offline = TestEnv(offlineClient, online = false)
    assertEquals(0, offline.processor())
    assertTrue(offline.workouts.rows.single().debriefPending)
    assertTrue(offlineClient.messages.isEmpty())
  }

  @Test
  fun `manual processing writes facts for one workout only`() = runTest {
    val client = AnsweringClient(success())
    val env = TestEnv(client)

    assertTrue(env.processor.processOne("w1"))
    assertTrue(!env.processor.processOne("w1"))
    assertEquals(1, client.messages.size)
  }

  @Test
  fun `a store failure keeps the workout pending and the next attempt extracts it`() = runTest {
    val client = AnsweringClient(success())
    val env = TestEnv(client)
    env.workouts.pendingFailures = 1

    assertEquals(0, env.processor())
    assertTrue(client.messages.isEmpty())
    assertTrue(env.workouts.rows.single().debriefPending)

    assertEquals(1, env.processor())
    assertEquals(1, env.workouts.saved.size)
  }

  @Test
  fun `connectivity retries keep working after a failed attempt`() = runTest {
    val online = MutableSharedFlow<Boolean>(replay = 1)
    val client = AnsweringClient(success())
    val env =
      TestEnv(
        client,
        network =
          object : NetworkStatus {
            override val online: Flow<Boolean> = online
          },
      )
    env.workouts.pendingFailures = 1

    observePendingDebriefs(env.network, env.processor, backgroundScope)
    runCurrent()
    online.emit(true)
    runCurrent()
    assertTrue(client.messages.isEmpty())
    assertTrue(env.workouts.rows.single().debriefPending)

    online.emit(false)
    online.emit(true)
    runCurrent()
    assertEquals(1, env.workouts.saved.size)
  }

  @Test
  fun `connectivity changes during a long attempt are processed afterwards`() = runTest {
    val gate = CompletableDeferred<Unit>()
    val entered = CompletableDeferred<Unit>()
    var calls = 0
    val client =
      AnsweringClient(
        AiResult.Failure(AiError.Timeout),
        success(),
        before = {
          calls++
          entered.complete(Unit)
          if (calls == 1) gate.await()
        },
      )
    val online = MutableSharedFlow<Boolean>(replay = 1, extraBufferCapacity = 4)
    val env =
      TestEnv(
        client,
        network =
          object : NetworkStatus {
            override val online: Flow<Boolean> = online
          },
      )
    observePendingDebriefs(env.network, env.processor, backgroundScope)
    runCurrent()
    online.tryEmit(true)
    runCurrent()
    entered.await()
    online.tryEmit(false)
    online.tryEmit(true)
    gate.complete(Unit)
    runCurrent()

    assertEquals(2, client.messages.size)
    assertEquals(1, env.workouts.saved.size)
  }
}
