package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
import com.nullnumber1.aifit.core.ai.client.ChatRole
import com.nullnumber1.aifit.core.ai.usecase.ChatClientProvider
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.ExtractDebriefFactory
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.FakeDictation
import com.nullnumber1.aifit.features.summary.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import java.io.IOException
import java.lang.reflect.Proxy
import java.time.ZoneId
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonObject

internal const val LANGUAGE_EXERCISE = "synthetic_squat"
internal const val ENGLISH_NAME = "Squat"
internal const val RUSSIAN_NAME = "Присед"
internal const val LANGUAGE_NOTE = "Synthetic note about the squats."

/** Provider answers in the wire format of the debrief schema; null stands for a lost connection. */
internal const val ALL_FACTS =
  """{"sets":[{"blockIndex":0,"itemIndex":0,"setIndex":0,"done":true,"reps":8,"kg":60.0}],"blocks":[],"runs":[],"missing":[],"question":null}"""

internal fun asksAboutReps(question: String): String =
  """{"sets":[],"blocks":[],"runs":[],"missing":[{"blockIndex":0,"itemIndex":0,"setIndex":0,"field":"reps"}],"question":"$question"}"""

/**
 * Summary of one squat set on the real path from the ViewModel to the messages the provider gets.
 * Only the provider, the settings, the storage and the catalog are synthetic, so a test reads the
 * language where it matters: in the request.
 */
internal class LanguageDebrief(
  appScope: CoroutineScope,
  val catalog: SwitchableCatalog,
  vararg answers: String?,
  savedState: SavedStateHandle = SavedStateHandle(),
) {
  val provider = RecordingProvider(answers.toList())

  val viewModel =
    SummaryViewModel(
      workoutId = squatRecord.id,
      workouts = SquatWorkouts,
      journal = CoachJournalUpdater { JournalOutcome.NotDue },
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      debriefRunnerFactory =
        ExtractDebriefFactory(languageSettings(), ChatClientProvider { provider }),
      catalog = catalog,
    )

  val ready: SummaryVmUiState.Ready
    get() = viewModel.state.value as SummaryVmUiState.Ready

  val phase: DebriefUiState?
    get() = ready.summary.debrief

  fun describe() {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged(LANGUAGE_NOTE))
  }

  fun answer(text: String) {
    viewModel.onEvent(Event.DebriefAnswerChanged(text))
    viewModel.onEvent(Event.SendAnswer)
  }
}

/** One request as the provider received it. */
internal class SentRequest(private val messages: List<ChatMessage>) {
  /** Languages the request asks the question in; a correct request names exactly one. */
  val questionLanguages: Set<TextLanguage>
    get() {
      val system = messages.first { it.role == ChatRole.SYSTEM }.content
      return buildSet {
        if ("Write the question in English." in system) add(TextLanguage.EN)
        if ("Write the question in Russian." in system) add(TextLanguage.RU)
      }
    }

  /** Name of the only planned exercise. */
  val exerciseName: String
    get() = user.substringAfter("Item 0: \"").substringBefore('"')

  private val user: String
    get() = messages.first { it.role == ChatRole.USER }.content

  operator fun contains(text: String): Boolean = text in user
}

internal class RecordingProvider(private val answers: List<String?>) : ChatClient {
  private val sent = mutableListOf<SentRequest>()

  /** While set, a request stays in flight until the gate is completed. */
  var gate: CompletableDeferred<Unit>? = null

  val requests: Int
    get() = sent.size

  /** The request number [index]; a missing one fails as an assertion. */
  fun request(index: Int): SentRequest {
    assertTrue(index < sent.size, "expected request ${index + 1}, sent ${sent.size}")
    return sent[index]
  }

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    val answer = answers.getOrNull(sent.size)
    sent += SentRequest(messages)
    gate?.await()
    return if (answer == null) AiResult.Failure(AiError.Timeout)
    else AiResult.Success(ChatCompletion(answer, null, "stop"))
  }

  override fun close() = Unit
}

/**
 * A bilingual catalog of one exercise that follows the app language, as the production one does.
 */
internal class SwitchableCatalog(initial: TextLanguage) : CatalogRepository {
  private val selected = MutableStateFlow(initial)

  /** Reading the text of this language fails. */
  var unreadable: TextLanguage? = null

  /** While set, every read of the catalog waits. */
  var readGate: CompletableDeferred<Unit>? = null

  /** The user picks another app language in Settings. */
  fun switchTo(language: TextLanguage) {
    selected.value = language
  }

  override fun language(): TextLanguage = selected.value

  override fun observeLanguage(): Flow<TextLanguage> = selected

  override fun observeAll(): Flow<List<Exercise>> = flowOf(listOf(squat))

  override suspend fun all(): List<Exercise> {
    readGate?.await()
    return listOf(squat)
  }

  override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> {
    readGate?.await()
    return mapOf(LANGUAGE_EXERCISE to textIn(language))
  }

  override suspend fun text(id: String, language: TextLanguage): ExerciseText {
    readGate?.await()
    return textIn(language)
  }

  private fun textIn(language: TextLanguage): ExerciseText {
    if (language == unreadable) throw IOException("synthetic catalog failure")
    return when (language) {
      TextLanguage.EN -> ExerciseText("", ENGLISH_NAME, listOf("Step"), TextLanguage.EN)
      TextLanguage.RU -> ExerciseText(RUSSIAN_NAME, ENGLISH_NAME, listOf("Шаг"), TextLanguage.RU)
    }
  }

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId =
    error("not used by the debrief")

  override suspend fun replaceCustom(exercises: List<Exercise>) = error("not used by the debrief")
}

private val squat =
  Exercise(
    ExerciseId(LANGUAGE_EXERCISE),
    ENGLISH_NAME,
    MovementPattern.Squat,
    listOf(Equipment.Bodyweight),
    instructions = listOf("Step"),
  )

private val squatRecord: WorkoutRecord =
  SummaryPreviewFixtures.record.copy(
    plan =
      WorkoutPlan(
        title = "Synthetic session",
        rationale = "",
        estimatedMinutes = 30,
        blocks =
          listOf(
            Block(
              kind = BlockKind.Strength,
              format = BlockFormat.Sets,
              timer = TimerSpec(null, null, null, null, null, null),
              items =
                listOf(
                  Item(
                    exerciseId = LANGUAGE_EXERCISE,
                    newExercise = null,
                    sets = 1,
                    reps = 8,
                    timeSec = null,
                    distanceM = null,
                    calories = null,
                    load = Load(60.0, null, null),
                    restSec = null,
                    note = null,
                  ),
                ),
              note = null,
            ),
          ),
      ),
  )

private object SquatWorkouts : WorkoutRepository by SummaryPreviewFixtures.workouts {
  override suspend fun get(id: String): WorkoutRecord? = squatRecord.takeIf { it.id == id }
}

private fun languageSettings(): SettingsRepository {
  val unused =
    Proxy.newProxyInstance(
      SettingsRepository::class.java.classLoader,
      arrayOf(SettingsRepository::class.java),
    ) { _, method, _ ->
      error("${method.name} is not used by the debrief")
    } as SettingsRepository
  return object : SettingsRepository by unused {
    override val ai: Flow<AiSettings> =
      flowOf(AiSettings("https://example.test/v1/", "synthetic-model", 20_000, true))

    override suspend fun apiKey(): String = "synthetic-key"
  }
}
