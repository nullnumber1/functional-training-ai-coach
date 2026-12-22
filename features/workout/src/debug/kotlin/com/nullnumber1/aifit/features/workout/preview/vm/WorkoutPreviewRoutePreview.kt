package com.nullnumber1.aifit.features.workout.preview.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ai.usecase.ReworkOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutReworker
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.usecase.NewExerciseConfirmer
import com.nullnumber1.aifit.core.data.workout.WorkoutCommands
import com.nullnumber1.aifit.core.data.workout.WorkoutQueries
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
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
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

/**
 * Synthetic collaborators shared by the route preview and its screenshot test; no real services.
 */
internal object PreviewVmFixtures {
  val exercises =
    listOf(
      Exercise(ExerciseId("cat_cow"), "Cat cow", MovementPattern.Mobility, emptyList()),
      Exercise(ExerciseId("back-squat"), "Back squat", MovementPattern.Squat, emptyList()),
    )

  val record =
    WorkoutRecord(
      id = "preview-workout",
      createdAt = Instant.fromEpochMilliseconds(1_796_000_000_000L),
      status = WorkoutStatus.Generated,
      checkin = null,
      plan =
        WorkoutPlan(
          title = "Synthetic session",
          rationale = "Synthetic rationale for the preview.",
          estimatedMinutes = 45,
          blocks =
            listOf(
              Block(BlockKind.Warmup, BlockFormat.Flow, timer(), listOf(item("cat_cow")), null),
              Block(
                BlockKind.Strength,
                BlockFormat.Sets,
                timer(),
                listOf(item("back-squat")),
                null,
              ),
              Block(
                BlockKind.Mobility,
                BlockFormat.Amrap,
                timer(durationSec = 300),
                listOf(item("hip-stretch")),
                null,
              ),
            ),
        ),
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = null,
      completedAt = null,
    )

  val workouts: WorkoutRepository =
    object :
      WorkoutRepository, WorkoutQueries by PreviewQueries, WorkoutCommands by PreviewCommands {
      override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean = previewUnsupported()
    }

  val catalog: CatalogRepository =
    object : CatalogRepository {
      override fun observeAll(): Flow<List<Exercise>> = flowOf(exercises)

      override suspend fun all(): List<Exercise> = exercises

      override suspend fun custom(): List<Exercise> = emptyList()

      override suspend fun addCustom(newExercise: NewExercise): ExerciseId =
        ExerciseId("custom_synthetic")

      override suspend fun replaceCustom(exercises: List<Exercise>) = previewUnsupported()
    }

  val reworker: WorkoutReworker = WorkoutReworker { _, _ -> ReworkOutcome.Reworked }

  val confirmer: NewExerciseConfirmer = NewExerciseConfirmer { _, _, _ ->
    ExerciseId("custom_synthetic")
  }

  fun viewModel(
    clock: Clock = Clock.System,
    appScope: CoroutineScope = CoroutineScope(Dispatchers.Main.immediate),
    dictation: FakeDictation = FakeDictation(),
    speechModels: FakeSpeechModels = FakeSpeechModels(),
    reworker: WorkoutReworker = PreviewVmFixtures.reworker,
    workouts: WorkoutRepository = PreviewVmFixtures.workouts,
  ): WorkoutPreviewViewModel =
    WorkoutPreviewViewModel(
      workoutId = record.id,
      workouts = workouts,
      catalog = catalog,
      reworker = reworker,
      confirmer = confirmer,
      clock = clock,
      zone = ZoneId.of("UTC"),
      appScope = appScope,
      dictation = dictation,
      speechModels = speechModels,
    )

  private fun item(exerciseId: String) =
    Item(
      exerciseId = exerciseId,
      newExercise = null,
      sets = 3,
      reps = 8,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = null,
      restSec = null,
      note = null,
    )

  private fun timer(durationSec: Int? = null) = TimerSpec(durationSec, null, null, null, null, null)
}

private object PreviewQueries : WorkoutQueries {
  override fun observeAll(): Flow<List<WorkoutRecord>> = flowOf(listOf(PreviewVmFixtures.record))

  override fun observe(id: String): Flow<WorkoutRecord?> =
    flowOf(PreviewVmFixtures.record.takeIf { it.id == id })

  override suspend fun get(id: String): WorkoutRecord? =
    PreviewVmFixtures.record.takeIf { it.id == id }

  override fun observeNext(): Flow<WorkoutRecord?> = flowOf(null)

  override suspend fun recent(limit: Int): List<WorkoutRecord> = emptyList()

  override suspend fun completedCount(): Int = 0

  override suspend fun all(): List<WorkoutRecord> = listOf(PreviewVmFixtures.record)
}

private object PreviewCommands : WorkoutCommands {
  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String = previewUnsupported()

  override suspend fun applyEdit(id: String, edit: Edit) = previewUnsupported()

  override suspend fun start(id: String) = previewUnsupported()

  override suspend fun markBlockCompleted(id: String, blockIndex: Int) = previewUnsupported()

  override suspend fun logSet(id: String, log: SetLog) = previewUnsupported()

  override suspend fun saveMetconResult(id: String, result: MetconResult) = previewUnsupported()

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) = previewUnsupported()

  override suspend fun cancel(id: String) = previewUnsupported()

  override suspend fun restart(id: String) = previewUnsupported()

  override suspend fun delete(id: String) = previewUnsupported()

  override suspend fun replaceAll(records: List<WorkoutRecord>) = previewUnsupported()
}

private fun previewUnsupported(): Nothing = error("Not used by previews")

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

@Preview
@Composable
private fun WorkoutPreviewRoutePreview() {
  val viewModel = remember { PreviewVmFixtures.viewModel() }
  AppTheme { Surface { WorkoutPreviewRoute(viewModel, onBack = {}, onOpenRun = {}) } }
}
