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
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.ReviewRow
import com.nullnumber1.aifit.features.summary.ReviewTitle
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.FakeDictation
import com.nullnumber1.aifit.features.summary.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import com.nullnumber1.aifit.features.summary.vm.SummaryVmUiState
import java.lang.reflect.Proxy
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonObject

internal const val OUTDOOR_RUN = "outdoor_run"

/** Provider answers in the wire format of the debrief schema. */
internal const val INTERVALS_TOTAL =
  """{"sets":[],"blocks":[],"runs":[{"blockIndex":0,"itemIndex":0,"distanceM":1600.0,"timeSec":480}],"missing":[],"question":null}"""

internal const val FREE_RUN_AS_SET =
  """{"sets":[{"blockIndex":0,"itemIndex":0,"setIndex":0,"done":true,"distanceM":5000.0,"timeSec":1500}],"blocks":[],"runs":[],"missing":[],"question":null}"""

internal const val NOTHING_EXTRACTED =
  """{"sets":[],"blocks":[],"runs":[],"missing":[],"question":null}"""

/** One item in one block; by default a run without a planned dose. */
internal fun plannedDose(
  exerciseId: String = OUTDOOR_RUN,
  sets: Int?,
  rounds: Int? = null,
  format: BlockFormat = BlockFormat.ForTime,
  reps: Int? = null,
  timeSec: Int? = null,
  distanceM: Int? = null,
  kg: Double? = null,
): WorkoutPlan =
  WorkoutPlan(
    title = "Synthetic session",
    rationale = "",
    estimatedMinutes = 60,
    blocks =
      listOf(
        Block(
          kind = BlockKind.Metcon,
          format = format,
          timer = TimerSpec(null, null, null, null, null, rounds),
          items =
            listOf(
              Item(
                exerciseId = exerciseId,
                newExercise = null,
                sets = sets,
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

/** Rows of one exercise; the score of the timed block has its own row. */
internal fun List<ReviewRow>.of(exerciseId: String): List<ReviewRow> = filter {
  it.title == ReviewTitle.Catalog(exerciseId)
}

/**
 * The real path from a provider answer to the stored facts: extraction, ViewModel and save. Only
 * the provider, the settings and the storage are synthetic.
 */
internal class RunTotalDebrief(
  appScope: CoroutineScope,
  plan: WorkoutPlan,
  answer: String,
  savedState: SavedStateHandle = SavedStateHandle(),
) {
  private val record = SummaryPreviewFixtures.record.copy(plan = plan)
  private val workouts = RunTotalWorkouts(record)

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
        ExtractDebriefFactory(
          runTotalReviewSettings(),
          ChatClientProvider { RunTotalAnswer(answer) },
        ),
    )

  val saves: Int
    get() = workouts.facts.size

  val completions: Int
    get() = workouts.completions

  /** The only review row of the run; several rows or none fail as an assertion. */
  fun runRow(): ReviewRow {
    val ready = assertIs<SummaryVmUiState.Ready>(viewModel.state.value)
    val rows = assertIs<DebriefUiState.Review>(ready.summary.debrief).rows.of(OUTDOOR_RUN)
    assertEquals(1, rows.size, "one row expected for the run, got ${rows.map { it.key }}")
    return rows.first()
  }

  /** The only stored fact of the run. */
  fun storedRun(): SetLog {
    assertEquals(1, saves, "the review is saved once")
    val logs = workouts.facts.first().setLogs
    assertEquals(1, logs.size, "one fact expected for the run, got $logs")
    return logs.first()
  }

  fun describe() {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged("Synthetic run note."))
    viewModel.onEvent(Event.Continue)
  }
}

private class RunTotalAnswer(private val answer: String) : ChatClient {
  private var requests = 0

  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> =
    if (requests++ == 0) AiResult.Success(ChatCompletion(answer, null, "stop"))
    else AiResult.Failure(AiError.Timeout)

  override fun close() = Unit
}

private class RunTotalWorkouts(private val record: WorkoutRecord) :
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

private fun runTotalReviewSettings(): SettingsRepository {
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
