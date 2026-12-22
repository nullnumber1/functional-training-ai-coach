package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.client.AiError
import com.nullnumber1.aifit.core.ai.client.AiResult
import com.nullnumber1.aifit.core.ai.client.ChatClient
import com.nullnumber1.aifit.core.ai.client.ChatCompletion
import com.nullnumber1.aifit.core.ai.client.ChatMessage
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
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.ReviewRow
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.FakeDictation
import com.nullnumber1.aifit.features.summary.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import java.lang.reflect.Proxy
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonObject

/** Review row of the run item; the block score has its own row. */
internal const val RUN_ROW = "s:0:0:0"

/** Provider answers in the wire format of the debrief schema. */
internal const val RUN_FACT_ONLY =
  """{"sets":[],"blocks":[],"runs":[{"blockIndex":0,"itemIndex":0,"distanceM":5000.0,"timeSec":1500}],"missing":[],"question":null}"""

internal const val SET_AND_RUN_FACT =
  """{"sets":[{"blockIndex":0,"itemIndex":0,"setIndex":0,"done":true}],"blocks":[],"runs":[{"blockIndex":0,"itemIndex":0,"distanceM":5000.0,"timeSec":1500}],"missing":[],"question":null}"""

internal const val NO_FACTS = """{"sets":[],"blocks":[],"runs":[],"missing":[],"question":null}"""

private val timer = TimerSpec(null, null, null, null, null, null)

/** One item in one block. With the defaults it is the plan of a run started from Today. */
internal fun singleItemPlan(
  exerciseId: String = "outdoor_run",
  format: BlockFormat = BlockFormat.ForTime,
  reps: Int? = null,
  timeSec: Int? = null,
  distanceM: Int? = null,
  kg: Double? = null,
): WorkoutPlan =
  WorkoutPlan(
    title = "Run",
    rationale = "",
    estimatedMinutes = 60,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Metcon,
          format = format,
          timer = timer,
          items =
            listOf(
              Item(
                exerciseId = exerciseId,
                newExercise = null,
                sets = 1,
                reps = reps,
                timeSec = timeSec,
                distanceM = distanceM,
                calories = null,
                load = kg?.let { Load(it, null, null) },
                restSec = null,
                note = null,
              ),
            ),
          note = null,
        ),
      ),
  )

/**
 * The real path from a provider answer to the stored facts: extraction, ViewModel and save. Only
 * the provider, the settings and the storage are synthetic. Requests after the last answer fail.
 */
internal class FreeRunDebrief(
  appScope: CoroutineScope,
  vararg answers: String,
  savedState: SavedStateHandle = SavedStateHandle(),
  catalog: CatalogRepository? = null,
) {
  private val record = SummaryPreviewFixtures.record.copy(plan = singleItemPlan())
  private val client = ScriptedProvider(answers.toList())
  private val workouts = RecordingWorkouts(record)

  val viewModel =
    SummaryViewModel(
      workoutId = record.id,
      workouts = workouts,
      journal = CoachJournalUpdater { JournalOutcome.NotDue },
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      debriefRunnerFactory =
        ExtractDebriefFactory(syntheticSettings(), ChatClientProvider { client }),
      catalog = catalog,
    )

  val requests: Int
    get() = client.requests

  val stored: List<DebriefFacts>
    get() = workouts.facts

  val completions: Int
    get() = workouts.completions

  val ready: SummaryVmUiState.Ready
    get() = viewModel.state.value as SummaryVmUiState.Ready

  val runRow: ReviewRow
    get() = (ready.summary.debrief as DebriefUiState.Review).rows.single { it.key == RUN_ROW }

  fun describeRun() {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged("Synthetic run note."))
    viewModel.onEvent(Event.Continue)
  }
}

private class ScriptedProvider(private val answers: List<String>) : ChatClient {
  var requests = 0
    private set

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> {
    val answer = answers.getOrNull(requests)
    requests++
    return if (answer == null) AiResult.Failure(AiError.Timeout)
    else AiResult.Success(ChatCompletion(answer, null, "stop"))
  }

  override fun close() = Unit
}

private class RecordingWorkouts(private val record: WorkoutRecord) :
  WorkoutRepository by SummaryPreviewFixtures.workouts {
  val facts = mutableListOf<DebriefFacts>()
  var completions = 0
    private set

  override suspend fun get(id: String): WorkoutRecord? = record.takeIf { it.id == id }

  override suspend fun saveDebriefFacts(id: String, facts: DebriefFacts) {
    this.facts += facts
  }

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) {
    completions++
  }
}

private fun syntheticSettings(): SettingsRepository {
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

/** A catalog that no longer knows the run exercise of the stored plan. */
internal object EmptyCatalog : CatalogRepository {
  override fun observeAll(): Flow<List<Exercise>> = flowOf(emptyList())

  override suspend fun all(): List<Exercise> = emptyList()

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise): ExerciseId =
    error("not used by the debrief")

  override suspend fun replaceCustom(exercises: List<Exercise>) = error("not used by the debrief")
}
