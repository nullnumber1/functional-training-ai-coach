package com.nullnumber1.aifit.features.summary.acceptance

import androidx.lifecycle.SavedStateHandle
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
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.vm.FakeDictation
import com.nullnumber1.aifit.features.summary.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.summary.vm.SummaryPreviewFixtures
import com.nullnumber1.aifit.features.summary.vm.SummaryViewModel
import java.lang.reflect.Proxy
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.serialization.json.JsonObject

/** Review rows of [editorPlan], one per kind of editor. */
internal const val SET_ROW = "s:0:0:0"
internal const val PLANNED_RUN_ROW = "s:1:0:0"
internal const val FOR_TIME_ROW = "b:2"
internal const val AMRAP_ROW = "b:3"

/** Facts of every row of [editorPlan], in the wire format of the debrief schema. */
internal const val EVERY_ROW_FACT =
  """{"sets":[{"blockIndex":0,"itemIndex":0,"setIndex":0,"done":true,"reps":8,"kg":60.0}],"blocks":[{"blockIndex":2,"timeSec":540,"cappedOut":false},{"blockIndex":3,"rounds":5,"extraReps":3}],"runs":[{"blockIndex":1,"itemIndex":0,"distanceM":2000.0,"timeSec":600}],"missing":[],"question":null}"""

/** Facts of a plan with a single timed block, so none of the rows above exists. */
internal const val ONLY_AMRAP_FACT =
  """{"sets":[],"blocks":[{"blockIndex":0,"rounds":5,"extraReps":3}],"runs":[],"missing":[],"question":null}"""

private fun editorItem(exerciseId: String, reps: Int?, distanceM: Int?, kg: Double?) =
  Item(
    exerciseId = exerciseId,
    newExercise = null,
    sets = 1,
    reps = reps,
    timeSec = null,
    distanceM = distanceM,
    calories = null,
    load = kg?.let { Load(it, null, null) },
    restSec = null,
    note = null,
  )

private fun editorBlock(kind: BlockKind, format: BlockFormat, vararg items: Item) =
  Block(kind, format, TimerSpec(600, null, null, null, null, null), items.toList(), null)

private val amrap = editorBlock(BlockKind.Metcon, BlockFormat.Amrap)

private fun planOf(vararg blocks: Block) = WorkoutPlan("Synthetic session", "", 60, blocks.toList())

/** A set, a run, a block for time and an AMRAP. */
internal val editorPlan: WorkoutPlan =
  planOf(
    editorBlock(
      BlockKind.Strength,
      BlockFormat.Sets,
      editorItem("synthetic_squat", reps = 8, distanceM = null, kg = 60.0),
    ),
    editorBlock(
      BlockKind.Strength,
      BlockFormat.Sets,
      editorItem("outdoor_run", reps = null, distanceM = 2_000, kg = null),
    ),
    editorBlock(BlockKind.Metcon, BlockFormat.ForTime),
    amrap,
  )

internal val onlyAmrapPlan: WorkoutPlan = planOf(amrap)

/**
 * Summary of [plan] on the real path from the provider answer to the stored facts. Only the
 * provider, the settings and the storage are synthetic.
 */
internal class EditorDebrief(
  appScope: CoroutineScope,
  plan: WorkoutPlan = editorPlan,
  answer: String = EVERY_ROW_FACT,
  val savedState: SavedStateHandle = SavedStateHandle(),
) {
  private val workouts = EditorWorkouts(SummaryPreviewFixtures.record.copy(plan = plan))

  val viewModel =
    SummaryViewModel(
      workoutId = SummaryPreviewFixtures.record.id,
      workouts = workouts,
      journal = CoachJournalUpdater { JournalOutcome.NotDue },
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedStateHandle = savedState,
      appScope = appScope,
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
      debriefRunnerFactory =
        ExtractDebriefFactory(editorSettings(), ChatClientProvider { EditorProvider(answer) }),
    )

  val stored: List<DebriefFacts>
    get() = workouts.facts

  /** Fills Summary and starts the debrief; the single answer leads to the review. */
  fun review() {
    viewModel.onEvent(Event.EffortChanged(7))
    viewModel.onEvent(Event.HowItWentChanged("Synthetic note."))
    viewModel.onEvent(Event.Continue)
  }
}

private class EditorProvider(private val answer: String) : ChatClient {
  override suspend fun complete(
    messages: List<ChatMessage>,
    schema: JsonObject,
    schemaName: String,
    maxTokens: Int,
  ): AiResult<ChatCompletion> = AiResult.Success(ChatCompletion(answer, null, "stop"))

  override fun close() = Unit
}

private class EditorWorkouts(private val record: WorkoutRecord) :
  WorkoutRepository by SummaryPreviewFixtures.workouts {
  val facts = mutableListOf<DebriefFacts>()

  override suspend fun get(id: String): WorkoutRecord? = record.takeIf { it.id == id }

  override suspend fun saveDebriefFacts(id: String, facts: DebriefFacts) {
    this.facts += facts
  }
}

private fun editorSettings(): SettingsRepository {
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
