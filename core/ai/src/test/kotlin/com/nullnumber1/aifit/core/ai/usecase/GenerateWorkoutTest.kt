package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.client.KtorChatClient
import com.nullnumber1.aifit.core.ai.client.Usage
import com.nullnumber1.aifit.core.ai.prompt.GenerationMessages
import com.nullnumber1.aifit.core.ai.prompt.PromptVersion
import com.nullnumber1.aifit.core.ai.prompt.WITH_PARTNER_LINE
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ai.weather.FakeWeather
import com.nullnumber1.aifit.core.ai.weather.sampleForecast
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalEntry
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteReadChannel
import java.time.Clock
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

internal val zone = ZoneId.of("UTC")
internal val fixedClock = Clock.fixed(java.time.Instant.parse("2026-12-06T10:00:00Z"), zone)
internal const val KEY = "synthetic-key"
internal val ai = AiSettings("https://synthetic.invalid/v1", "synthetic-model", 16_000, true)
internal val profile = Profile("synthetic seed", 3)
internal val checkin = Checkin(40, 4, listOf(BodyArea.Shoulders), "synthetic note")

private fun exercise(id: String, equipment: Equipment = Equipment.Barbell) =
  Exercise(ExerciseId(id), id, MovementPattern.Squat, listOf(equipment))

internal val catalog = listOf(exercise("squat"), exercise("excluded_lift", Equipment.Rower))
internal val inventory =
  mapOf(Equipment.Barbell to EquipmentStatus.Available, Equipment.Rower to EquipmentStatus.Missing)

private fun plan(
  title: String = "Synthetic session",
  exerciseId: String = "squat",
  minutes: Int = 40,
) =
  WorkoutPlan(
    title,
    "Synthetic rationale.",
    minutes,
    listOf(
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(Item(exerciseId, null, 3, 8, null, null, null, Load(40.0, null, null), 90, null)),
        null,
      ),
    ),
  )

private fun planJson(exerciseId: String = "squat", minutes: Int = 40) =
  Json.encodeToString(plan(exerciseId = exerciseId, minutes = minutes))

private val runExercise = exercise("run", Equipment.RunningRoute)

private fun runPlan(minutes: Int = 40) =
  WorkoutPlan(
    "Outdoor session",
    "Synthetic rationale.",
    minutes,
    listOf(
      Block(
        BlockKind.Metcon,
        BlockFormat.ForTime,
        TimerSpec(null, 600, null, null, null, null),
        listOf(Item("run", null, null, null, null, 3_000, null, null, null, null)),
        null,
      ),
    ),
  )

private fun runPlanJson() = Json.encodeToString(runPlan())

private fun runSessionJson(id: String = "outdoor_run") =
  Json.encodeToString(
    WorkoutPlan(
      "Easy Run",
      "Cardio week.",
      40,
      listOf(
        Block(
          BlockKind.Metcon,
          BlockFormat.ForTime,
          TimerSpec(null, 1_800, null, null, null, null),
          listOf(Item(id, null, 1, null, null, 5_000, null, null, null, null)),
          null,
        ),
      ),
    ),
  )

private fun placeOf(
  name: String,
  type: PlaceType,
  vararg status: Pair<Equipment, EquipmentStatus>,
) =
  Place(
    name,
    name,
    type,
    buildMap<EquipmentRef, EquipmentStatus> {
      status.forEach { (equipment, value) -> put(EquipmentRef.BuiltIn(equipment), value) }
    },
  )

internal fun success(json: String = planJson()) =
  AiResult.Success(ChatCompletion(json, Usage(10, 20), "stop"))

internal fun sseStreamPayload(content: String, chunkSize: Int = 60): String = buildString {
  content.chunked(chunkSize).forEach { chunk ->
    append("""data: {"choices":[{"delta":{"content":""")
    append(Json.encodeToString(chunk))
    append("}}]}\n\n")
  }
  append("""data: {"choices":[{"delta":{},"finish_reason":"stop"}],""")
  appendLine(""" "usage":{"prompt_tokens":10,"completion_tokens":20}}""")
  appendLine()
  appendLine("data: [DONE]")
  appendLine()
}

internal fun sseChatClient(
  content: String,
  chunkSize: Int = 60,
  dispatcher: CoroutineDispatcher = Dispatchers.Default,
): KtorChatClient {
  val sseHeaders = headersOf(HttpHeaders.ContentType, ContentType.Text.EventStream.toString())
  val engine =
    MockEngine(
      MockEngineConfig().apply {
        this.dispatcher = dispatcher
        addHandler {
          respond(
            ByteReadChannel(sseStreamPayload(content, chunkSize)),
            HttpStatusCode.OK,
            sseHeaders,
          )
        }
      },
    )
  return KtorChatClient(AiConfig(ai.baseUrl, ai.model, KEY), engine) {}
}

internal fun unused(): Nothing = error("not used by generation")

internal data class Saved(
  val plan: WorkoutPlan,
  val checkin: Checkin?,
  val promptVersion: Int,
  val at: Instant,
  val placeId: String? = null,
)

internal class QueuedChatClient(private val answers: List<AiResult<ChatCompletion>>) : ChatClient {
  val calls = mutableListOf<List<ChatMessage>>()
  private var next = 0

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    calls += messages
    check(next < answers.size) { "unexpected extra client call" }
    return answers[next++]
  }

  override fun errorDetail(text: String): String = text

  override fun close() = Unit
}

internal class FakeSettings(private val value: AiSettings, private val key: String?) :
  SettingsRepository {
  override val appearance: Flow<AppearanceSettings>
    get() = unused()

  override suspend fun setAppearance(value: AppearanceSettings) = unused()

  override val ai: Flow<AiSettings>
    get() = flowOf(value)

  override suspend fun setAiEndpoint(baseUrl: String, model: String) = unused()

  override suspend fun setTokenBudget(tokens: Int) = unused()

  override suspend fun apiKey(): String? = key

  override suspend fun setApiKey(key: String) = unused()

  override suspend fun clearApiKey() = unused()

  override val onboardingCompleted: Flow<Boolean>
    get() = unused()

  override suspend fun setOnboardingCompleted() = unused()
}

internal class FakeProfile(private val value: Profile?) : ProfileRepository {
  override fun observe(): Flow<Profile?> = flowOf(value)

  override suspend fun get(): Profile? = value

  override suspend fun save(profile: Profile) = unused()
}

internal class FakePlaces(private val rows: List<Place>) : PlaceRepository {
  override fun observeAll(): Flow<List<Place>> = flowOf(rows)

  override suspend fun get(id: String): Place? = rows.firstOrNull { it.id == id }

  override suspend fun firstGym(): Place? = rows.firstOrNull { it.type == PlaceType.Gym }

  override suspend fun upsert(place: Place) = unused()

  override suspend fun delete(id: String) = unused()

  override suspend fun setItemStatus(placeId: String, ref: EquipmentRef, status: EquipmentStatus) =
    unused()

  override suspend fun addItem(placeId: String, ref: EquipmentRef, status: EquipmentStatus) =
    unused()

  override suspend fun removeItem(placeId: String, ref: EquipmentRef) = unused()
}

internal class FakeEquipmentPool(private val items: List<CustomEquipment> = emptyList()) :
  EquipmentPoolRepository {
  override fun observe(): Flow<List<EquipmentRef>> =
    flowOf(items.map { EquipmentRef.Custom(it.id) })

  override suspend fun all(): List<EquipmentRef> = items.map { EquipmentRef.Custom(it.id) }

  override suspend fun custom(): List<CustomEquipment> = items

  override suspend fun add(name: String): CustomEquipment = unused()
}

internal fun placeWith(statuses: Map<Equipment, EquipmentStatus>): Place =
  Place(
    DEFAULT_PLACE_ID,
    "Gym",
    PlaceType.Gym,
    statuses.mapKeys { (equipment, _) -> EquipmentRef.BuiltIn(equipment) },
  )

internal val defaultPlaces = FakePlaces(listOf(placeWith(inventory)))

internal class FakeCatalog(
  private val exercises: List<Exercise>,
  private val language: TextLanguage = TextLanguage.EN,
) : CatalogRepository {
  override fun observeAll(): Flow<List<Exercise>> = flowOf(exercises)

  override fun language(): TextLanguage = language

  override suspend fun all(): List<Exercise> = exercises

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId = unused()

  override suspend fun replaceCustom(exercises: List<Exercise>) = unused()
}

internal class FakeWorkouts(
  private val history: List<WorkoutRecord>,
  private val saved: MutableList<Saved>,
  private val edits: MutableList<Pair<String, Edit>>? = null,
  private val placeNames: Map<String, String> = emptyMap(),
) : WorkoutRepository {
  var recentLimit: Int? = null
    private set

  override fun observePlaceNames(): Flow<Map<String, String>> = flowOf(placeNames)

  override fun observeAll(): Flow<List<WorkoutRecord>> = flowOf(history)

  override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(history.find { it.id == id })

  override fun observeNext(): Flow<WorkoutRecord?> = flowOf(history.firstOrNull())

  override suspend fun get(id: String): WorkoutRecord? = history.find { it.id == id }

  override suspend fun recent(limit: Int): List<WorkoutRecord> = history.also {
    recentLimit = limit
  }

  override suspend fun completedCount(): Int = history.count {
    it.status == WorkoutStatus.Completed
  }

  override suspend fun all(): List<WorkoutRecord> = history

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String {
    saved += Saved(plan, checkin, promptVersion, at, placeId)
    return "saved-${saved.size}"
  }

  override suspend fun applyEdit(id: String, edit: Edit) {
    if (edits == null) unused() else edits.add(id to edit)
  }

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

internal class FakeJournal(private val text: String?) : CoachJournalRepository {
  private fun entry() = text?.let { CoachJournalEntry(it, Instant.fromEpochMilliseconds(0), 0) }

  override fun observeLatest(): Flow<CoachJournalEntry?> = flowOf(entry())

  override suspend fun latest(): CoachJournalEntry? = entry()

  override suspend fun <T> latestWith(read: suspend () -> T): Pair<CoachJournalEntry?, T> = unused()

  override suspend fun save(entry: CoachJournalEntry) = unused()

  override suspend fun saveCovering(entry: CoachJournalEntry, workoutIds: Set<String>) = unused()

  override suspend fun all(): List<CoachJournalEntry> = emptyList()

  override suspend fun replaceAll(entries: List<CoachJournalEntry>) = unused()
}

private class Env(
  settings: AiSettings = ai,
  key: String? = KEY,
  athlete: Profile? = profile,
  exercises: List<Exercise> = catalog,
  statuses: Map<Equipment, EquipmentStatus> = inventory,
  places: PlaceRepository = FakePlaces(listOf(placeWith(statuses))),
  pool: EquipmentPoolRepository = FakeEquipmentPool(),
  placeNames: Map<String, String> = emptyMap(),
  history: List<WorkoutRecord> = emptyList(),
  journal: String? = null,
  answers: List<AiResult<ChatCompletion>> = listOf(success()),
  val weather: FakeWeather = FakeWeather(),
  language: TextLanguage = TextLanguage.EN,
) {
  val client = QueuedChatClient(answers)
  val saved = mutableListOf<Saved>()
  val workouts = FakeWorkouts(history, saved, placeNames = placeNames)
  val generator =
    GenerateWorkout(
      FakeSettings(settings, key),
      FakeProfile(athlete),
      places,
      pool,
      FakeCatalog(exercises, language),
      workouts,
      FakeJournal(journal),
      ChatClientProvider { client },
      weather,
      fixedClock,
      zone,
    )

  fun userMessage(): String = client.calls.first().last { it.role == ChatRole.USER }.content
}

private fun completed(index: Int, exerciseId: String = "squat"): WorkoutRecord {
  val at = Instant.fromEpochMilliseconds(1_794_000_000_000L + index * 86_400_000L)
  return WorkoutRecord(
    "w$index",
    at,
    WorkoutStatus.Completed,
    null,
    plan("Workout ${index.toString().padStart(2, '0')}", exerciseId),
    1,
    emptyList(),
    emptyList(),
    emptyList(),
    Feedback(6, "ok", emptyMap()),
    at,
  )
}

class GenerateWorkoutTest {
  @Test
  fun `success saves the validated plan with the checkin and current prompt version`() = runTest {
    val env = Env()
    val outcome = env.generator.generate(checkin)
    assertEquals(GenerationOutcome.Generated("saved-1"), outcome)
    assertEquals(plan(), env.saved.single().plan)
    assertEquals(checkin, env.saved.single().checkin)
    assertEquals(10, env.saved.single().promptVersion)
    assertEquals(PromptVersion.CURRENT, env.saved.single().promptVersion)
    assertEquals(Instant.fromEpochMilliseconds(fixedClock.millis()), env.saved.single().at)
    assertEquals(Int.MAX_VALUE, env.workouts.recentLimit)
    assertEquals(1, env.client.calls.size)
  }

  @Test
  fun `without a checkin the validator has no target minutes`() = runTest {
    val env = Env(answers = listOf(success(planJson(minutes = 25))))
    val outcome = env.generator.generate(null)
    assertTrue(outcome is GenerationOutcome.Generated)
    assertNull(env.saved.single().checkin)
    assertEquals(25, env.saved.single().plan.estimatedMinutes)
  }

  @Test
  fun `a place without a checkin is saved beside an implicit request`() = runTest {
    val env = Env(answers = listOf(success(planJson(minutes = 25))))
    val place =
      Place(
        "home",
        "Home",
        PlaceType.Home,
        mapOf(EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available),
      )

    val outcome = env.generator.generate(null, place)

    assertTrue(outcome is GenerationOutcome.Generated)
    assertNull(env.saved.single().checkin)
    assertEquals("home", env.saved.single().placeId)
  }

  @Test
  fun `incomplete configuration and a missing profile do not call the client`() = runTest {
    listOf(
        Env(key = null),
        Env(key = " "),
        Env(settings = ai.copy(baseUrl = " ")),
        Env(settings = ai.copy(model = "")),
        Env(athlete = null),
      )
      .forEach { env ->
        assertEquals(GenerationOutcome.NotConfigured, env.generator.generate(checkin))
        assertTrue(env.client.calls.isEmpty())
        assertTrue(env.saved.isEmpty())
      }
  }

  @Test
  fun `a client network error becomes an Offline failure`() = runTest {
    val env = Env(answers = listOf(AiResult.Failure(AiError.Network("offline"))))
    val outcome = env.generator.generate(checkin)
    assertEquals(GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()), outcome)
    assertEquals(1, env.client.calls.size)
    assertTrue(env.saved.isEmpty())
  }

  @Test
  fun `an answer using equipment that was filtered out is an InvalidAnswer failure`() = runTest {
    val rejected = planJson(exerciseId = "excluded_lift")
    val env =
      Env(
        answers = listOf(success(rejected), success(rejected), success(rejected)),
        history = listOf(completed(0)),
        journal = "synthetic journal",
      )
    val outcome = env.generator.generate(checkin)
    assertTrue(outcome is GenerationOutcome.Failed, "$outcome")
    assertEquals(AiFailureKind.InvalidAnswer, outcome.kind)
    assertEquals(3, env.client.calls.size)
    assertTrue(outcome.errors.any { "excluded_lift" in it }, "${outcome.errors}")
    assertTrue(env.saved.isEmpty())
    val user = env.userMessage()
    assertFalse("excluded_lift" in user)
    assertTrue("squat" in user)
    assertTrue("synthetic note" in user)
    assertTrue("shoulders" in user)
    assertTrue("synthetic journal" in user)
    assertTrue("2026-12-06" in user)
  }

  @Test
  fun `partner exercises stay out of the catalog text and the validator`() = runTest {
    val setup =
      assembleAiRequest(
        FakeSettings(ai, KEY),
        FakeProfile(profile),
        FakePlaces(listOf(placeWith(inventory))),
        FakeEquipmentPool(),
        FakeCatalog(
          listOf(exercise("squat"), exercise("Lying_Hamstring").copy(requiresPartner = true)),
        ),
        FakeWorkouts(emptyList(), mutableListOf()),
        FakeJournal(null),
        FakeWeather(),
        fixedClock,
        zone,
        checkin,
      )
    assertNotNull(setup)
    val prompt = setup.context.render()
    assertFalse("Lying_Hamstring" in prompt)
    assertTrue("squat" in prompt)
    assertTrue(
      setup.validator.validate(plan(exerciseId = "Lying_Hamstring"), null).any {
        "Lying_Hamstring" in it
      },
    )
    assertEquals(emptyList(), setup.validator.validate(plan(), null))
  }

  @Test
  fun `a partner check-in includes partner exercises in the catalog and the validator`() = runTest {
    val withPartner = checkin.copy(withPartner = true)
    val setup =
      assembleAiRequest(
        FakeSettings(ai, KEY),
        FakeProfile(profile),
        FakePlaces(listOf(placeWith(inventory))),
        FakeEquipmentPool(),
        FakeCatalog(
          listOf(exercise("squat"), exercise("Lying_Hamstring").copy(requiresPartner = true)),
        ),
        FakeWorkouts(emptyList(), mutableListOf()),
        FakeJournal(null),
        FakeWeather(),
        fixedClock,
        zone,
        withPartner,
      )
    assertNotNull(setup)
    val prompt = setup.context.render()
    assertTrue("Lying_Hamstring" in prompt)
    assertTrue("squat" in prompt)
    assertTrue(
      WITH_PARTNER_LINE in
        GenerationMessages.build(setup.context, withPartner, setup.today)[1].content,
    )
    assertEquals(emptyList(), setup.validator.validate(plan(exerciseId = "Lying_Hamstring"), null))
  }

  @Test
  fun `a plan naming a partner exercise is repaired like any unavailable one`() = runTest {
    val env =
      Env(
        exercises =
          listOf(exercise("squat"), exercise("Lying_Hamstring").copy(requiresPartner = true)),
        answers = listOf(success(planJson(exerciseId = "Lying_Hamstring")), success()),
      )

    val outcome = env.generator.generate(checkin)

    assertEquals(GenerationOutcome.Generated("saved-1"), outcome)
    assertEquals(2, env.client.calls.size)
    assertEquals("squat", env.saved.single().plan.blocks.single().items.single().exerciseId)
    assertFalse("Lying_Hamstring" in env.userMessage())
  }

  @Test
  fun `an over-budget context is trimmed but still generates`() = runTest {
    val env = Env(settings = ai.copy(tokenBudget = 0), history = listOf(completed(0)))
    val outcome = env.generator.generate(checkin)
    assertTrue(outcome is GenerationOutcome.Generated, "$outcome")
    assertFalse("Workout 00" in env.userMessage())
  }

  @Test
  fun `a long seed keeps the catalog section of the request non empty`() = runTest {
    val env =
      Env(
        athlete = Profile("synthetic seed ".repeat(1_000), 3),
        settings = ai.copy(tokenBudget = 2_000),
      )

    val outcome = env.generator.generate(checkin)

    assertTrue(outcome is GenerationOutcome.Generated, "$outcome")
    val catalog = env.userMessage().substringAfter("## Catalog\n").substringBefore("\n\n## ")
    assertTrue(catalog.isNotBlank(), "The request went out with an empty catalog")
    assertTrue(" | " in catalog)
  }

  @Test
  fun `an empty catalog fails before a request is sent`() = runTest {
    val env = Env(exercises = emptyList(), answers = List(3) { success() })

    val outcome = env.generator.generate(checkin)

    assertTrue(outcome is GenerationOutcome.Failed, "$outcome")
    // A local refusal must not be reported as a bad answer from the coach.
    assertEquals("CatalogUnavailable", outcome.kind.name)
    assertTrue(outcome.errors.any { "exercise" in it }, "${outcome.errors}")
    assertTrue(env.client.calls.isEmpty())
    assertTrue(env.saved.isEmpty())
  }

  @Test
  fun `an exercise from history survives a catalog that does not fit the budget`() = runTest {
    val exercises = (0 until 200).map { exercise("ex-$it") }
    val env =
      Env(
        settings = ai.copy(tokenBudget = 3_000),
        exercises = exercises,
        history = listOf(completed(0, "ex-150")),
        answers = listOf(success(planJson(exerciseId = "ex-0"))),
      )

    val outcome = env.generator.generate(checkin)

    assertTrue(outcome is GenerationOutcome.Generated, "$outcome")
    val catalog = env.userMessage().substringAfter("## Catalog\n").substringBefore("\n\n## ")
    assertTrue("ex-150" in catalog, "The history exercise is missing from the catalog section")
    assertFalse("ex-199" in catalog, "The catalog was not trimmed")
  }

  @Test
  fun `realistic catalog and history keep the three newest of ten workouts`() = runTest {
    val exercises = (0 until 300).map { exercise("ex-$it") }
    val env =
      Env(
        exercises = exercises,
        history = (0 until 12).map { completed(it) }.reversed(),
        answers = listOf(success(planJson(exerciseId = "ex-0"))),
      )
    val outcome = env.generator.generate(null)
    assertTrue(outcome is GenerationOutcome.Generated, "$outcome")
    val user = env.userMessage()
    listOf("Workout 11", "Workout 10", "Workout 09").forEach {
      assertTrue(it in user, "$it is missing from the context")
    }
    assertFalse("Workout 00" in user)
    assertFalse("Workout 01" in user)
  }

  @Test
  fun `generate with onProgress delivers streaming progress events from sse client`() = runTest {
    val body = planJson()
    val streamClient = sseChatClient(body, dispatcher = StandardTestDispatcher(testScheduler))
    val saved = mutableListOf<Saved>()
    val generator =
      GenerateWorkout(
        FakeSettings(ai, KEY),
        FakeProfile(profile),
        defaultPlaces,
        FakeEquipmentPool(),
        FakeCatalog(catalog),
        FakeWorkouts(emptyList(), saved),
        FakeJournal(null),
        ChatClientProvider { streamClient },
        FakeWeather(),
        fixedClock,
        zone,
      )
    val progress = mutableListOf<WorkoutStreamProgress>()
    try {
      val outcome = generator.generate(checkin, onProgress = { progress += it })

      assertEquals(GenerationOutcome.Generated("saved-1"), outcome)
      assertEquals(plan(), saved.single().plan)
      assertEquals(WorkoutStreamProgress(WorkoutStreamStage.Connecting, 0, 0), progress.first())
      assertEquals(
        WorkoutStreamProgress(WorkoutStreamStage.Validating, body.length, 1),
        progress.last(),
      )
      val receiving = progress.drop(1).dropLast(1)
      assertTrue(receiving.isNotEmpty())
      assertTrue(receiving.all { it.stage == WorkoutStreamStage.Receiving })
      assertEquals(1, receiving.last().completedBlocks)
    } finally {
      streamClient.close()
    }
  }

  @Test
  fun `workout generator sam lambda supports default progress overload`() = runTest {
    val sam = WorkoutGenerator { GenerationOutcome.Generated("sam-1") }
    val outcome = sam.generate(checkin, onProgress = {})
    assertEquals(GenerationOutcome.Generated("sam-1"), outcome)
  }

  @Test
  fun `a run is accepted at an outdoor place with a running route`() = runTest {
    val park =
      placeOf(
        "park",
        PlaceType.Outdoors,
        Equipment.RunningRoute to EquipmentStatus.Available,
      )
    val env =
      Env(
        exercises = listOf(exercise("squat"), runExercise),
        places = FakePlaces(listOf(park)),
        answers = listOf(success(runPlanJson())),
      )

    val outcome = env.generator.generate(checkin)

    assertEquals(GenerationOutcome.Generated("saved-1"), outcome)
    val user = env.userMessage()
    assertTrue("## Place\nName: park" in user, user)
    assertTrue("Type: outdoors" in user, user)
    assertTrue("Available: Running Route" in user, user)
  }

  @Test
  fun `a run using a route the gym lacks is rejected`() = runTest {
    val env =
      Env(
        exercises = listOf(exercise("squat"), runExercise),
        answers = List(3) { success(runPlanJson()) },
      )

    val outcome = env.generator.generate(checkin)

    assertTrue(outcome is GenerationOutcome.Failed, "$outcome")
    assertEquals(AiFailureKind.InvalidAnswer, outcome.kind)
    assertTrue(outcome.errors.any { "run" in it }, "${outcome.errors}")
    assertEquals(3, env.client.calls.size)
    assertTrue(env.saved.isEmpty())
  }

  @Test
  fun `a generated workout stores the place resolved from the repository`() = runTest {
    val env = Env()
    val outcome = env.generator.generate(checkin)

    assertEquals(GenerationOutcome.Generated("saved-1"), outcome)
    assertEquals(DEFAULT_PLACE_ID, env.saved.single().placeId)
  }

  @Test
  fun `a generated one block run session is saved at a place with a running route`() = runTest {
    val park =
      placeOf(
        "park",
        PlaceType.Outdoors,
        Equipment.RunningRoute to EquipmentStatus.Available,
      )
    val env =
      Env(
        exercises = listOf(exercise("outdoor_run", Equipment.RunningRoute)),
        places = FakePlaces(listOf(park)),
        answers = listOf(success(runSessionJson())),
      )

    val outcome = env.generator.generate(checkin)

    assertEquals(GenerationOutcome.Generated("saved-1"), outcome)
    assertTrue(env.saved.single().plan.isRunSession())
    assertEquals(PromptVersion.CURRENT, env.saved.single().promptVersion)
  }

  @Test
  fun `a generated run session at a place with no route and no treadmill is rejected`() = runTest {
    val env =
      Env(
        exercises =
          listOf(
            exercise("squat"),
            exercise("outdoor_run", Equipment.RunningRoute),
            exercise("treadmill_run", Equipment.Treadmill),
          ),
        answers = List(3) { success(runSessionJson()) },
      )

    val outcome = env.generator.generate(checkin)

    assertTrue(outcome is GenerationOutcome.Failed, "$outcome")
    assertEquals(AiFailureKind.InvalidAnswer, outcome.kind)
    assertTrue(
      outcome.errors.any { "'outdoor_run' needs a running route at this place" in it },
      "${outcome.errors}",
    )
    assertTrue(env.saved.isEmpty())
  }

  @Test
  fun `carried equipment enables an exercise missing at the place`() = runTest {
    val withKettlebell = checkin.copy(carried = setOf(EquipmentRef.BuiltIn(Equipment.Kettlebell)))
    val env =
      Env(
        exercises = listOf(exercise("kb_swing", Equipment.Kettlebell)),
        answers = listOf(success(Json.encodeToString(plan(exerciseId = "kb_swing")))),
      )

    val outcome = env.generator.generate(withKettlebell)

    assertEquals(GenerationOutcome.Generated("saved-1"), outcome)
    val user = env.userMessage()
    assertTrue("Available: Barbell, Kettlebell" in user, user)
    assertTrue("Carried: Kettlebell" in user, user)
  }

  @Test
  fun `without a checkin the default place supplies the equipment`() = runTest {
    val env = Env(answers = listOf(success(planJson(minutes = 25))))

    val outcome = env.generator.generate(null)

    assertTrue(outcome is GenerationOutcome.Generated, "$outcome")
    assertTrue("Name: Gym" in env.userMessage())
  }

  private fun outdoor() =
    placeWith(inventory)
      .copy(
        id = "park",
        name = "Park",
        type = PlaceType.OutdoorPark,
        location = GeoPoint(52.52001, 13.40499),
        weatherMatters = true,
      )

  @Test
  fun `weather is the last place line and no coordinate reaches the context`() = runTest {
    val env = Env(places = FakePlaces(listOf(outdoor())), weather = FakeWeather(sampleForecast()))

    assertEquals(GenerationOutcome.Generated("saved-1"), env.generator.generate(checkin))

    val user = env.userMessage()
    val section = user.substringAfter("## Place\n").substringBefore("\n\n")
    assertTrue(section.lines().last().startsWith("Weather at 10:00: 28 °C"), section)
    assertTrue("feels 31 °C, wind 6 m/s gusts 11, rain 10 %, UV 7, sunset 21:40" in section)
    listOf("52.52", "13.4", "52.52001", "13.40499").forEach {
      assert(it !in user) { "$it leaked into the context" }
    }
    assertEquals(1, env.weather.calls)
    assertEquals(GeoPoint(52.52001, 13.40499), env.weather.lastPoint)
  }

  @Test
  fun `no weather call or line when the place opts out or has no location`() = runTest {
    val off = outdoor().copy(weatherMatters = false)
    val noLocation = outdoor().copy(location = null)
    for (place in listOf(off, noLocation)) {
      val weather = FakeWeather(sampleForecast())
      val env = Env(places = FakePlaces(listOf(place)), weather = weather)
      env.generator.generate(checkin)
      assertEquals(0, weather.calls)
      assert("Weather" !in env.userMessage())
    }
  }

  @Test
  fun `an unavailable forecast renders the unavailable line`() = runTest {
    val env = Env(places = FakePlaces(listOf(outdoor())), weather = FakeWeather(null))

    assertTrue(env.generator.generate(checkin) is GenerationOutcome.Generated)
    val section = env.userMessage().substringAfter("## Place\n").substringBefore("\n\n")
    assertEquals("Weather: unavailable", section.lines().last())
    assertEquals(1, env.weather.calls)
  }

  @Test
  fun `an unconfigured provider makes no weather call`() = runTest {
    val weather = FakeWeather(sampleForecast())
    val env = Env(key = null, places = FakePlaces(listOf(outdoor())), weather = weather)

    assertEquals(GenerationOutcome.NotConfigured, env.generator.generate(checkin))
    assertEquals(0, weather.calls)
  }

  @Test
  fun `pre-generation fetches weather for the explicit place`() = runTest {
    val place = outdoor()
    val weather = FakeWeather(sampleForecast())
    val env = Env(places = FakePlaces(listOf(place)), weather = weather)

    assertTrue(env.generator.generate(null, place) is GenerationOutcome.Generated)
    assertEquals(1, weather.calls)
    assertEquals(GeoPoint(52.52001, 13.40499), weather.lastPoint)
  }

  @Test
  fun `generation and pre-generation carry the app language into the request`() = runTest {
    val env = Env(language = TextLanguage.RU, answers = List(2) { success() })

    assertTrue(env.generator.generate(checkin) is GenerationOutcome.Generated)
    assertTrue(env.generator.generate(null, placeWith(inventory)) is GenerationOutcome.Generated)

    assertEquals(2, env.client.calls.size)
    env.client.calls.forEach { messages ->
      assertEquals(
        "Response language: Russian",
        messages.last { it.role == ChatRole.USER }.content.lines().first(),
      )
    }
  }

  @Test
  fun `a plan in russian is validated and stored unchanged`() = runTest {
    val answer =
      Json.encodeToString(
        WorkoutPlan(
          "Силовая тренировка всего тела",
          "Проверка ответа на русском языке.",
          40,
          listOf(
            Block(
              BlockKind.Strength,
              BlockFormat.Sets,
              TimerSpec(null, null, null, null, null, null),
              listOf(
                Item(
                  "squat",
                  null,
                  3,
                  8,
                  null,
                  null,
                  null,
                  Load(40.0, null, null),
                  90,
                  "Держите спину прямой.",
                ),
              ),
              "Начните с лёгкого веса.",
            ),
          ),
        ),
      )
    val env = Env(language = TextLanguage.RU, answers = listOf(success(answer)))

    val outcome = env.generator.generate(checkin)

    assertEquals(GenerationOutcome.Generated("saved-1"), outcome)
    assertEquals(Json.decodeFromString<WorkoutPlan>(answer), env.saved.single().plan)
    assertEquals("Response language: Russian", env.userMessage().lines().first())
  }
}
