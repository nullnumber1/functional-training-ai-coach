package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.context.HistorySummaryRenderer
import com.nullnumber1.aifit.core.ai.context.TokenEstimator
import com.nullnumber1.aifit.core.ai.context.WorkoutDigestRenderer
import com.nullnumber1.aifit.core.ai.prompt.JournalPrompts
import com.nullnumber1.aifit.core.ai.structured.SCHEMA_IN_PROMPT
import com.nullnumber1.aifit.core.ai.structured.SchemaSupportCache
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.JsonSchema
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.summary.HistorySummaryCalculator
import java.time.Clock
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

private val journalZone = ZoneId.of("UTC")
private val journalClock = Clock.fixed(java.time.Instant.parse("2026-12-06T10:00:00Z"), journalZone)
private const val JOURNAL_KEY = "synthetic-key"
private val journalAi = AiSettings("https://synthetic.invalid/v1", "synthetic-model", 16_000, true)

private fun journalUnused(): Nothing = error("not used by journal update")

private fun journalExercise() =
  Exercise(ExerciseId("squat"), "Squat", MovementPattern.Squat, listOf(Equipment.Barbell))

private fun journalAnswer(text: String) =
  AiResult.Success(ChatCompletion(Json.encodeToString(JournalAnswer(text)), Usage(1, 2), "stop"))

private fun fencedJournalAnswer(text: String) =
  AiResult.Success(
    ChatCompletion(
      "```json\n${Json.encodeToString(JournalAnswer(text))}\n```",
      Usage(1, 2),
      "stop",
    ),
  )

private fun journalEntry(text: String, covered: Int) =
  CoachJournalEntry(text, Instant.fromEpochMilliseconds(0), covered)

private fun journalCompleted(index: Int): WorkoutRecord {
  val at = Instant.fromEpochMilliseconds(1_794_000_000_000L + index * 86_400_000L)
  val plan =
    WorkoutPlan(
      "Workout ${index.toString().padStart(2, '0')}",
      "Synthetic rationale.",
      40,
      listOf(
        Block(
          BlockKind.Strength,
          BlockFormat.Sets,
          TimerSpec(null, null, null, null, null, null),
          listOf(Item("squat", null, 3, 8, null, null, null, null, 90, null)),
          null,
        ),
      ),
    )
  return WorkoutRecord(
    "w$index",
    at,
    WorkoutStatus.Completed,
    null,
    plan,
    1,
    emptyList(),
    emptyList(),
    emptyList(),
    Feedback(6, "ok", emptyMap()),
    at,
  )
}

/** the history is in repository order: newest completion first. */
private fun journalHistory(count: Int): List<WorkoutRecord> =
  (0 until count).map(::journalCompleted).reversed()

private data class JournalRequest(
  val messages: List<ChatMessage>,
  val schema: JsonObject,
  val schemaName: String,
  val maxTokens: Int,
  val withResponseFormat: Boolean = true,
)

private class JournalClientFake(
  private val answers: List<AiResult<ChatCompletion>>,
  private val beforeAnswer: suspend () -> Unit = {},
) : ChatClient {
  val calls = mutableListOf<JournalRequest>()
  private var next = 0

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    record(JournalRequest(messages, schema, schemaName, maxTokens))
    beforeAnswer()
    return answers[next++]
  }

  override suspend fun completeText(
    messages: List<ChatMessage>,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    record(JournalRequest(messages, JsonObject(emptyMap()), "text", maxTokens, false))
    beforeAnswer()
    return answers[next++]
  }

  private fun record(request: JournalRequest) {
    check(next < answers.size) { "unexpected extra client call" }
    calls += request
  }

  override fun errorDetail(text: String): String = text

  override fun close() = Unit
}

private class JournalSettingsFake(private val value: AiSettings, private val key: String?) :
  SettingsRepository {
  override val appearance: Flow<AppearanceSettings>
    get() = journalUnused()

  override suspend fun setAppearance(value: AppearanceSettings) = journalUnused()

  override val ai: Flow<AiSettings>
    get() = flowOf(value)

  override suspend fun setAiEndpoint(baseUrl: String, model: String) = journalUnused()

  override suspend fun setTokenBudget(tokens: Int) = journalUnused()

  override suspend fun apiKey(): String? = key

  override suspend fun setApiKey(key: String) = journalUnused()

  override suspend fun clearApiKey() = journalUnused()

  override val onboardingCompleted: Flow<Boolean>
    get() = journalUnused()

  override suspend fun setOnboardingCompleted() = journalUnused()
}

private class JournalCatalogFake : CatalogRepository {
  override fun observeAll(): Flow<List<Exercise>> = flowOf(listOf(journalExercise()))

  override suspend fun all(): List<Exercise> = listOf(journalExercise())

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId = journalUnused()

  override suspend fun replaceCustom(exercises: List<Exercise>) = journalUnused()
}

private class JournalWorkoutsFake(private val journalHistory: List<WorkoutRecord>) :
  WorkoutRepository {
  var recentLimit: Int? = null
    private set

  var recentCalls = 0
    private set

  override fun observeAll(): Flow<List<WorkoutRecord>> = flowOf(journalHistory)

  override fun observe(id: String): Flow<WorkoutRecord?> =
    flowOf(journalHistory.find { it.id == id })

  override suspend fun get(id: String): WorkoutRecord? = journalHistory.find { it.id == id }

  override fun observeNext(): Flow<WorkoutRecord?> = flowOf(journalHistory.firstOrNull())

  override suspend fun recent(limit: Int): List<WorkoutRecord> =
    journalHistory.take(limit).also {
      recentLimit = limit
      recentCalls++
    }

  /** The journal must derive the count from one [recent] read, not from a second query. */
  override suspend fun completedCount(): Int = journalUnused()

  override suspend fun all(): List<WorkoutRecord> = journalHistory

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String = journalUnused()

  override suspend fun applyEdit(id: String, edit: Edit) = journalUnused()

  override suspend fun start(id: String) = journalUnused()

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) = journalUnused()

  override suspend fun logSet(id: String, log: SetLog) = journalUnused()

  override suspend fun saveMetconResult(id: String, result: MetconResult) = journalUnused()

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) = journalUnused()

  override suspend fun cancel(id: String) = journalUnused()

  override suspend fun restart(id: String) = journalUnused()

  override suspend fun delete(id: String) = journalUnused()

  override suspend fun replaceAll(records: List<WorkoutRecord>) = journalUnused()

  override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean = journalUnused()
}

private class JournalStoreFake(private val latestEntry: CoachJournalEntry?) :
  CoachJournalRepository {
  val saved = mutableListOf<CoachJournalEntry>()

  /** The workouts each saved entry was said to cover. */
  val coveredIds = mutableListOf<Set<String>>()

  override fun observeLatest(): Flow<CoachJournalEntry?> = flowOf(saved.lastOrNull() ?: latestEntry)

  override suspend fun latest(): CoachJournalEntry? = saved.lastOrNull() ?: latestEntry

  override suspend fun <T> latestWith(read: suspend () -> T): Pair<CoachJournalEntry?, T> =
    latest() to read()

  override suspend fun save(entry: CoachJournalEntry) {
    saved += entry
  }

  override suspend fun saveCovering(entry: CoachJournalEntry, workoutIds: Set<String>) {
    coveredIds += workoutIds
    save(entry)
  }

  override suspend fun all(): List<CoachJournalEntry> = saved.toList()

  override suspend fun replaceAll(entries: List<CoachJournalEntry>) = journalUnused()
}

private class JournalEnv(
  settings: AiSettings = journalAi,
  key: String? = JOURNAL_KEY,
  journalHistory: List<WorkoutRecord> = emptyList(),
  latest: CoachJournalEntry? = null,
  answers: List<AiResult<ChatCompletion>> = listOf(journalAnswer("A synthetic journal.")),
  gate: suspend () -> Unit = {},
  schemaSupport: SchemaSupportCache = SchemaSupportCache(),
) {
  val client = JournalClientFake(answers, gate)
  val configs = mutableListOf<AiConfig>()
  val workouts = JournalWorkoutsFake(journalHistory)
  val journal = JournalStoreFake(latest)
  val updater =
    UpdateCoachJournal(
      JournalSettingsFake(settings, key),
      workouts,
      journal,
      JournalCatalogFake(),
      FakeEquipmentPool(),
      ChatClientProvider { config ->
        configs += config
        client
      },
      journalClock,
      journalZone,
      schemaSupport,
    )

  fun userMessage(): String =
    client.calls.single().messages.single { it.role == ChatRole.USER }.content

  fun systemMessage(): String =
    client.calls.single().messages.single { it.role == ChatRole.SYSTEM }.content
}

class UpdateCoachJournalTest {
  @Test
  fun `four new completed workouts are not due and do not call the client`() = runTest {
    val env = JournalEnv(journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED - 1))
    assertEquals(JournalOutcome.NotDue, env.updater.updateIfDue())
    assertTrue(env.client.calls.isEmpty())
    assertTrue(env.journal.saved.isEmpty())
  }

  @Test
  fun `five new completed workouts save a trimmed journal with the covered count`() = runTest {
    val env = JournalEnv(journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED))
    assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())
    assertEquals(
      journalEntry("A synthetic journal.", JOURNAL_EVERY_COMPLETED)
        .copy(createdAt = Instant.fromEpochMilliseconds(journalClock.millis())),
      env.journal.saved.single(),
    )
    assertEquals(1, env.client.calls.size)
    assertEquals(Int.MAX_VALUE, env.workouts.recentLimit)
  }

  @Test
  fun `an existing journal waits for five more completed workouts`() = runTest {
    val env =
      JournalEnv(
        journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED + JOURNAL_EVERY_COMPLETED - 1),
        latest = journalEntry("Previous synthetic journal", JOURNAL_EVERY_COMPLETED),
      )
    assertEquals(JournalOutcome.NotDue, env.updater.updateIfDue())
    assertTrue(env.client.calls.isEmpty())
  }

  @Test
  fun `an existing journal is given only the new workouts oldest first`() = runTest {
    val env =
      JournalEnv(
        journalHistory = journalHistory(2 * JOURNAL_EVERY_COMPLETED),
        latest = journalEntry("Previous synthetic journal", JOURNAL_EVERY_COMPLETED),
      )
    assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())
    assertEquals(JOURNAL_EVERY_COMPLETED * 2, env.journal.saved.single().coveredCompletedCount)
    val user = env.userMessage()
    assertTrue("Previous synthetic journal" in user)
    assertTrue("Completed workouts: 10" in user)
    assertTrue(user.indexOf("Workout 05") < user.indexOf("Workout 06"))
    assertTrue(user.indexOf("Workout 08") < user.indexOf("Workout 09"))
    assertFalse("Workout 04" in user)
  }

  @Test
  fun `first entry works without a previous journal`() = runTest {
    val env = JournalEnv(journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED))
    assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())
    val expected =
      """
      ## Previous journal

      None

      ## History summary
      """
        .trimIndent()
    assertTrue(expected in env.userMessage())
    assertEquals(JOURNAL_EVERY_COMPLETED, env.journal.saved.single().coveredCompletedCount)
  }

  @Test
  fun `missing or blank configuration does not call the client`() = runTest {
    listOf(
        JournalEnv(key = null, journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED)),
        JournalEnv(key = " ", journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED)),
        JournalEnv(
          settings = journalAi.copy(baseUrl = " "),
          journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
        ),
        JournalEnv(
          settings = journalAi.copy(model = ""),
          journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
        ),
      )
      .forEach { env ->
        assertEquals(JournalOutcome.NotConfigured, env.updater.updateIfDue())
        assertTrue(env.client.calls.isEmpty())
        assertTrue(env.journal.saved.isEmpty())
      }
  }

  @Test
  fun `a client error becomes a typed failure without a save`() = runTest {
    val env =
      JournalEnv(
        journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
        answers = listOf(AiResult.Failure(AiError.Network("synthetic offline"))),
      )
    assertEquals(JournalOutcome.Failed(AiFailureKind.Offline), env.updater.updateIfDue())
    assertEquals(AiConfig(journalAi.baseUrl, journalAi.model, JOURNAL_KEY), env.configs.single())
    assertEquals(1, env.client.calls.size)
    assertTrue(env.journal.saved.isEmpty())
  }

  @Test
  fun `a schema rejection retries with the schema in the prompt and unwraps a fenced answer`() =
    runTest {
      val env =
        JournalEnv(
          journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
          answers =
            listOf(
              AiResult.Failure(AiError.Http(400, "response_format not supported")),
              fencedJournalAnswer("A synthetic journal."),
            ),
        )

      assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())

      assertEquals(2, env.client.calls.size)
      val primary = env.client.calls[0]
      assertTrue(primary.withResponseFormat)
      assertEquals(JsonSchema.of(JournalAnswer.serializer()), primary.schema)
      val fallback = env.client.calls[1]
      assertFalse(fallback.withResponseFormat)
      assertEquals(JsonObject(emptyMap()), fallback.schema)
      assertEquals(8192, fallback.maxTokens)
      assertEquals(2, fallback.messages.size)
      assertEquals(primary.messages[0], fallback.messages[0])
      val expectedUser =
        """
        |${primary.messages[1].content}
        |
        |$SCHEMA_IN_PROMPT
        |${JsonSchema.of(JournalAnswer.serializer())}
        """
          .trimMargin()
      assertEquals(ChatMessage(ChatRole.USER, expectedUser), fallback.messages[1])
      assertEquals("A synthetic journal.", env.journal.saved.single().text)
    }

  @Test
  fun `a known unsupported pair starts in fallback mode while another model tries the schema`() =
    runTest {
      val cache = SchemaSupportCache()
      val count = 2 * JOURNAL_EVERY_COMPLETED
      val env =
        JournalEnv(
          settings = journalAi.copy(tokenBudget = journalRequestTokens(count) - 1),
          journalHistory = journalHistory(count),
          answers =
            listOf(AiResult.Failure(AiError.Http(400, "json_schema not supported"))) +
              (0 until count).map { fencedJournalAnswer("Synthetic journal $it") },
          schemaSupport = cache,
        )

      assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())

      assertTrue(env.client.calls.size >= 2)
      assertEquals(1, env.client.calls.count { it.withResponseFormat })
      assertTrue(env.client.calls[0].withResponseFormat)
      env.client.calls.drop(1).forEach { assertFalse(it.withResponseFormat) }
      assertTrue(cache.isUnsupported(journalAi.baseUrl, journalAi.model))
      assertEquals(count, env.journal.saved.last().coveredCompletedCount)

      val samePair =
        JournalEnv(
          journalHistory = journalHistory(3 * JOURNAL_EVERY_COMPLETED),
          latest = journalEntry("Second synthetic journal.", count),
          answers = listOf(fencedJournalAnswer("Third synthetic journal.")),
          schemaSupport = cache,
        )
      assertEquals(JournalOutcome.Updated, samePair.updater.updateIfDue())
      assertEquals(1, samePair.client.calls.size)
      assertFalse(samePair.client.calls.single().withResponseFormat)

      val otherModel =
        JournalEnv(
          settings = journalAi.copy(model = "other-model"),
          journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
          answers = listOf(journalAnswer("A synthetic journal.")),
          schemaSupport = cache,
        )
      assertEquals(JournalOutcome.Updated, otherModel.updater.updateIfDue())
      assertTrue(otherModel.client.calls.single().withResponseFormat)
    }

  @Test
  fun `other client errors do not enter the fallback path`() = runTest {
    listOf(AiError.Http(400, "invalid api key"), AiError.Http(500, "boom")).forEach { error ->
      val env =
        JournalEnv(
          journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
          answers = listOf(AiResult.Failure(error), journalAnswer("A synthetic journal.")),
        )

      assertEquals(JournalOutcome.Failed(error.failureKind()), env.updater.updateIfDue())
      assertEquals(1, env.client.calls.size)
      assertTrue(env.client.calls.single().withResponseFormat)
      assertTrue(env.journal.saved.isEmpty())
    }
  }

  @Test
  fun `primary path still rejects a fenced answer`() = runTest {
    val env =
      JournalEnv(
        journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
        answers = listOf(fencedJournalAnswer("A synthetic journal.")),
      )

    assertEquals(JournalOutcome.Failed(AiFailureKind.InvalidAnswer), env.updater.updateIfDue())
    assertEquals(1, env.client.calls.size)
    assertTrue(env.journal.saved.isEmpty())
  }

  @Test
  fun `invalid answers fail once and are never repaired or saved`() = runTest {
    listOf(
        AiResult.Success(ChatCompletion("{", Usage(1, 1), "stop")),
        journalAnswer(" "),
        journalAnswer("x".repeat(4001)),
      )
      .forEach { invalid ->
        val env =
          JournalEnv(
            journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
            answers = listOf(invalid, journalAnswer("A synthetic journal.")),
          )
        assertEquals(JournalOutcome.Failed(AiFailureKind.InvalidAnswer), env.updater.updateIfDue())
        assertEquals(1, env.client.calls.size)
        assertTrue(env.journal.saved.isEmpty())
      }
  }

  @Test
  fun `request uses the pinned system text, generated schema and fixed limits`() = runTest {
    val env = JournalEnv(journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED))
    assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())
    val call = env.client.calls.single()
    assertEquals(JournalPrompts.system(JournalPrompts.CURRENT), env.systemMessage())
    assertEquals(JsonSchema.of(JournalAnswer.serializer()), call.schema)
    assertEquals("coach_journal", call.schemaName)
    assertEquals(8192, call.maxTokens)
    assertEquals(2, call.messages.size)
  }

  @Test
  fun `one read supplies both the uncovered count and the workouts`() = runTest {
    val env = JournalEnv(journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED))
    assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())
    assertEquals(1, env.workouts.recentCalls)
    assertEquals(Int.MAX_VALUE, env.workouts.recentLimit)
  }

  @Test
  fun `a workout completed before the single read is not lost`() = runTest {
    val workouts =
      StaleCountWorkouts(
        JournalWorkoutsFake(journalHistory(JOURNAL_EVERY_COMPLETED)),
        JOURNAL_EVERY_COMPLETED - 1,
      )
    val client = JournalClientFake(listOf(journalAnswer("A synthetic journal.")))
    val journalStore = JournalStoreFake(null)
    val updater =
      UpdateCoachJournal(
        JournalSettingsFake(journalAi, JOURNAL_KEY),
        workouts,
        journalStore,
        JournalCatalogFake(),
        FakeEquipmentPool(),
        ChatClientProvider { client },
        journalClock,
        journalZone,
        SchemaSupportCache(),
      )
    assertEquals(JournalOutcome.Updated, updater.updateIfDue())
    val user = client.calls.single().messages.single { it.role == ChatRole.USER }.content
    assertTrue("Workout 04" in user)
    assertEquals(JOURNAL_EVERY_COMPLETED, journalStore.saved.single().coveredCompletedCount)
  }

  @Test
  fun `a request over the token budget is split into sequential batches`() = runTest {
    val count = 2 * JOURNAL_EVERY_COMPLETED
    val env =
      JournalEnv(
        settings = journalAi.copy(tokenBudget = journalRequestTokens(count) - 1),
        journalHistory = journalHistory(count),
        answers = (0 until count).map { journalAnswer("Synthetic journal $it") },
      )
    assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())
    assertTrue(env.client.calls.size in 2..count)
    assertEquals(env.client.calls.size, env.journal.saved.size)
    assertEquals(count, env.journal.saved.last().coveredCompletedCount)
    val titlesByCall =
      env.client.calls.map { call ->
        val user = call.messages.single { it.role == ChatRole.USER }.content
        Regex("Workout \\d+").findAll(user).map { it.value }.toList()
      }
    assertTrue(titlesByCall.all { it.size <= JOURNAL_EVERY_COMPLETED })
    assertEquals(
      (0 until count).map { "Workout ${it.toString().padStart(2, '0')}" },
      titlesByCall.flatten(),
    )
  }

  @Test
  fun `concurrent calls produce one request and one save`() = runTest {
    val entered = CompletableDeferred<Unit>()
    val release = CompletableDeferred<Unit>()
    val env =
      JournalEnv(
        journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
        gate = {
          entered.complete(Unit)
          release.await()
        },
      )
    val first = async { env.updater.updateIfDue() }
    entered.await()
    val second = async { env.updater.updateIfDue() }
    release.complete(Unit)
    assertEquals(JournalOutcome.Updated, first.await())
    assertEquals(JournalOutcome.NotDue, second.await())
    assertEquals(1, env.client.calls.size)
    assertEquals(1, env.journal.saved.size)
  }

  @Test
  fun `answer whitespace is trimmed before the 4000 character boundary`() = runTest {
    listOf(
        "z".repeat(4000) to JournalOutcome.Updated,
        "z".repeat(4001) to JournalOutcome.Failed(AiFailureKind.InvalidAnswer),
      )
      .forEach { (text, expected) ->
        val env =
          JournalEnv(
            journalHistory = journalHistory(JOURNAL_EVERY_COMPLETED),
            answers = listOf(journalAnswer("  $text  ")),
          )
        assertEquals(expected, env.updater.updateIfDue())
        val savedTexts = env.journal.saved.map { it.text }
        assertEquals(
          if (expected == JournalOutcome.Updated) listOf(text) else emptyList(),
          savedTexts,
        )
      }
  }

  @Test
  fun `a count above the completed workouts waits for five new ones and sends only them`() =
    runTest {
      // Three covered workouts were deleted before the count followed deletions.
      val damaged = JournalEnv(journalHistory = journalHistory(7), latest = journalEntry("Old", 10))
      assertEquals(JournalOutcome.NotDue, damaged.updater.updateIfDue())
      assertTrue(damaged.client.calls.isEmpty())
      val repaired = damaged.journal.latest()
      assertEquals(journalEntry("Old", 7), repaired)

      // The repair happens once: an unchanged history adds nothing.
      assertEquals(JournalOutcome.NotDue, damaged.updater.updateIfDue())
      assertEquals(1, damaged.journal.saved.size)

      val four = JournalEnv(journalHistory = journalHistory(11), latest = repaired)
      assertEquals(JournalOutcome.NotDue, four.updater.updateIfDue())

      val five = JournalEnv(journalHistory = journalHistory(12), latest = repaired)
      assertEquals(JournalOutcome.Updated, five.updater.updateIfDue())
      assertEquals(
        listOf("Workout 07", "Workout 08", "Workout 09", "Workout 10", "Workout 11"),
        Regex("Workout \\d+").findAll(five.userMessage()).map { it.value }.toList(),
      )
      assertEquals(12, five.journal.saved.single().coveredCompletedCount)
    }

  @Test
  fun `each batch names the oldest workouts that its entry covers`() = runTest {
    val env =
      JournalEnv(
        journalHistory = journalHistory(12),
        latest = journalEntry("Previous synthetic journal", 2),
        answers = listOf(journalAnswer("First batch"), journalAnswer("Second batch")),
      )

    assertEquals(JournalOutcome.Updated, env.updater.updateIfDue())

    assertEquals(listOf(7, 12), env.journal.saved.map { it.coveredCompletedCount })
    assertEquals(listOf(workoutIds(7), workoutIds(12)), env.journal.coveredIds)
  }

  @Test
  fun `a corrected count names every completed workout`() = runTest {
    val env = JournalEnv(journalHistory = journalHistory(7), latest = journalEntry("Old", 10))

    assertEquals(JournalOutcome.NotDue, env.updater.updateIfDue())

    assertEquals(listOf(workoutIds(7)), env.journal.coveredIds)
  }

  /** Ids of the [count] oldest workouts of [journalHistory]. */
  private fun workoutIds(count: Int): Set<String> = List(count) { "w$it" }.toSet()
}

private class StaleCountWorkouts(
  private val delegate: JournalWorkoutsFake,
  private val staleCount: Int,
) : WorkoutRepository by delegate {
  override suspend fun completedCount(): Int = staleCount
}

/** Tokens of one request that carries [count] rendered workouts and no previous journal. */
private fun journalRequestTokens(count: Int): Int {
  val history = journalHistory(count)
  val digests = history.asReversed().map { WorkoutDigestRenderer.render(it, journalZone) }
  val exercise = journalExercise()
  val summary =
    HistorySummaryRenderer.render(
      HistorySummaryCalculator.calculate(
        history,
        mapOf(exercise.id.value to exercise.pattern),
        journalZone,
        LocalDate.parse("2026-12-06"),
      ),
    )
  return TokenEstimator.estimate(
    JournalPrompts.system() + JournalPrompts.user(null, summary, digests),
  )
}
