package com.nullnumber1.aifit.features.checkin.vm

import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

internal fun unused(): Nothing = error("not used by these tests")

/** Deterministic kotlin.time.Clock for the Today host. */
internal class FixedClock(private val value: Instant) : Clock {
  override fun now(): Instant = value
}

internal val testAi = AiSettings("https://synthetic.invalid/v1", "synthetic-model", 16_000, true)

internal class FakeSettings(ai: AiSettings = testAi) : SettingsRepository {
  val aiFlow = MutableStateFlow(ai)
  var aiFailure: Throwable? = null
  var aiFailureAfterFirst: Throwable? = null

  override val appearance: Flow<AppearanceSettings>
    get() = unused()

  override suspend fun setAppearance(value: AppearanceSettings) = unused()

  override val ai: Flow<AiSettings>
    get() =
      aiFailure?.let { failure -> flow { throw failure } }
        ?: aiFailureAfterFirst?.let { failure ->
          flow {
            emit(aiFlow.value)
            throw failure
          }
        }
        ?: aiFlow

  override suspend fun setAiEndpoint(baseUrl: String, model: String) = unused()

  override suspend fun setTokenBudget(tokens: Int) = unused()

  override suspend fun apiKey(): String? = "synthetic-key"

  override suspend fun setApiKey(key: String) = unused()

  override suspend fun clearApiKey() = unused()

  override val onboardingCompleted: Flow<Boolean>
    get() = unused()

  override suspend fun setOnboardingCompleted() = unused()
}

internal class FakeWorkouts(
  initialNext: WorkoutRecord? = null,
  initialAll: List<WorkoutRecord> = emptyList(),
) : WorkoutRepository {
  private val records = initialAll
  val nextFlow = MutableStateFlow(initialNext)
  val allFlow = MutableStateFlow(initialAll)
  var nextFailure: Throwable? = null
  var nextFailureAfterFirst: Throwable? = null
  var allFailure: Throwable? = null

  override fun observeAll(): Flow<List<WorkoutRecord>> =
    allFailure?.let { failure -> flow { throw failure } } ?: allFlow

  override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(records.find { it.id == id })

  override suspend fun get(id: String): WorkoutRecord? = records.find { it.id == id }

  override fun observeNext(): Flow<WorkoutRecord?> =
    nextFailure?.let { failure -> flow { throw failure } }
      ?: nextFailureAfterFirst?.let { failure ->
        flow {
          emit(nextFlow.value)
          throw failure
        }
      }
      ?: nextFlow

  override suspend fun recent(limit: Int): List<WorkoutRecord> = records.take(limit)

  override suspend fun completedCount(): Int = records.count {
    it.status == WorkoutStatus.Completed
  }

  override suspend fun all(): List<WorkoutRecord> = records

  override suspend fun createGenerated(
    plan: WorkoutPlan,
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

internal class FakeGenerator(vararg results: GenerationOutcome) : WorkoutGenerator {
  val calls = mutableListOf<Checkin?>()
  val places = mutableListOf<Place?>()
  private val queued = ArrayDeque(results.toList())
  var options: CheckinOptions = CheckinOptions()
  var optionsFailure: Throwable? = null
  var optionsCalls = 0
  var failOptionsOnce = false

  override suspend fun checkinOptions(): CheckinOptions {
    optionsCalls++
    optionsFailure?.let { throw it }
    if (failOptionsOnce) {
      failOptionsOnce = false
      throw java.io.IOException("synthetic read failure")
    }
    return options
  }

  /** Set to hold a response so in-flight progress can be observed deterministically. */
  var gate: CompletableDeferred<Unit>? = null

  /** Set to simulate a repository failure or a cancellation escaping the generator. */
  var failure: Exception? = null

  /** Progress snapshots published just before the queued outcome. */
  var progressEvents: List<WorkoutStreamProgress> = emptyList()

  /** Hook for publishing progress step by step while the request is in flight. */
  var onRun: (suspend (suspend (WorkoutStreamProgress) -> Unit) -> Unit)? = null

  /** True once a cancellation reached the suspended generator. */
  var cancelled = false
    private set

  override suspend fun generate(checkin: Checkin?): GenerationOutcome = generate(checkin, {}, null)

  override suspend fun generate(checkin: Checkin?, place: Place?): GenerationOutcome =
    generate(checkin, {}, place)

  override suspend fun generate(
    checkin: Checkin?,
    onProgress: suspend (WorkoutStreamProgress) -> Unit,
    place: Place?,
  ): GenerationOutcome {
    calls += checkin
    places += place
    return try {
      gate?.await()
      failure?.let { throw it }
      onRun?.invoke(onProgress)
      for (event in progressEvents) {
        onProgress(event)
      }
      queued.removeFirst()
    } catch (abort: CancellationException) {
      cancelled = true
      throw abort
    }
  }
}

/** Deterministic dictation: commands are recorded and states are published by the test. */
internal class FakeDictation : Dictation {
  private val mutable = MutableStateFlow<DictationState>(DictationState.Idle)
  override val state: StateFlow<DictationState> = mutable.asStateFlow()
  val commands = mutableListOf<String>()

  fun publish(value: DictationState) {
    mutable.value = value
  }

  private fun emit(command: String, value: DictationState) {
    commands += command
    publish(value)
  }

  override fun start() = emit("start", DictationState.Recording(0L))

  override fun stop() = emit("stop", DictationState.Recognizing)

  override fun cancel() = emit("cancel", DictationState.Idle)

  override fun reset() = emit("reset", DictationState.Idle)
}

/** Deterministic speech model manager: downloads only count, no network or disk. */
internal class FakeSpeechModels : SpeechModelManager {
  private val mutable =
    MutableStateFlow<SpeechModelState>(
      SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes),
    )
  override val state: StateFlow<SpeechModelState> = mutable.asStateFlow()
  var downloads = 0
    private set

  fun publish(value: SpeechModelState) {
    mutable.value = value
  }

  override suspend fun download() {
    downloads++
  }

  override suspend fun delete() =
    publish(SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes))
}

internal fun workout(
  id: String,
  status: WorkoutStatus = WorkoutStatus.Generated,
  completedAt: Instant? = null,
  startedAt: Instant? = null,
): WorkoutRecord =
  WorkoutRecord(
    id = id,
    createdAt = Instant.parse("2026-12-06T09:00:00Z"),
    status = status,
    checkin = null,
    plan =
      WorkoutPlan(
        title = "Synthetic session",
        rationale = "Synthetic rationale",
        estimatedMinutes = 45,
        blocks =
          listOf(
            Block(
              kind = BlockKind.Warmup,
              format = BlockFormat.Flow,
              timer = TimerSpec(null, null, null, null, null, null),
              items = emptyList(),
              note = null,
            ),
          ),
      ),
    promptVersion = 1,
    edits = emptyList(),
    setLogs = emptyList(),
    metconResults = emptyList(),
    feedback = if (status == WorkoutStatus.Completed) Feedback(5, null, emptyMap()) else null,
    completedAt = completedAt,
    startedAt = startedAt,
  )
