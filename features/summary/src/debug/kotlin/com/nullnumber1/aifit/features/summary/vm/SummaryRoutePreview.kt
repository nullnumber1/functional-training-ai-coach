package com.nullnumber1.aifit.features.summary.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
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
import java.io.IOException
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf

/** Synthetic in-memory fixtures shared by the Route preview and its screenshot test. */
internal object SummaryPreviewFixtures {

  private val timer = TimerSpec(null, null, null, null, null, null)

  val record =
    WorkoutRecord(
      "preview-workout",
      Instant.fromEpochMilliseconds(1_796_000_000_000L),
      WorkoutStatus.InProgress,
      null,
      WorkoutPlan(
        "Morning strength",
        "Synthetic plan.",
        45,
        listOf(
          Block(BlockKind.Strength, BlockFormat.Sets, timer, emptyList(), null),
          Block(BlockKind.Metcon, BlockFormat.ForTime, timer, emptyList(), null),
        ),
      ),
      1,
      emptyList(),
      emptyList(),
      emptyList(),
      null,
      null,
    )

  val workouts: WorkoutRepository =
    object : WorkoutRepository {
      override fun observeAll(): Flow<List<WorkoutRecord>> = flowOf(listOf(record))

      override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(record.takeIf { it.id == id })

      override suspend fun get(id: String): WorkoutRecord? = record.takeIf { it.id == id }

      override fun observeNext(): Flow<WorkoutRecord?> = flowOf(record)

      override suspend fun recent(limit: Int): List<WorkoutRecord> = listOf(record)

      override suspend fun completedCount(): Int = 0

      override suspend fun all(): List<WorkoutRecord> = listOf(record)

      override suspend fun createGenerated(
        plan: WorkoutPlan,
        checkin: Checkin?,
        promptVersion: Int,
        at: Instant,
        placeId: String?,
      ): String = record.id

      override suspend fun applyEdit(id: String, edit: Edit) = Unit

      override suspend fun start(id: String) = Unit

      override suspend fun markBlockCompleted(id: String, blockIndex: Int) = Unit

      override suspend fun logSet(id: String, log: SetLog) = Unit

      override suspend fun saveMetconResult(id: String, result: MetconResult) = Unit

      override suspend fun complete(id: String, feedback: Feedback, at: Instant) = Unit

      override suspend fun cancel(id: String) = Unit

      override suspend fun restart(id: String) = Unit

      override suspend fun delete(id: String) = Unit

      override suspend fun replaceAll(records: List<WorkoutRecord>) = Unit

      override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean = false
    }

  val journal: CoachJournalUpdater = CoachJournalUpdater { JournalOutcome.NotDue }

  val dictation = FakeDictation()

  val speechModels = FakeSpeechModels()

  val failingWorkouts: WorkoutRepository =
    object : WorkoutRepository by workouts {
      override suspend fun complete(id: String, feedback: Feedback, at: Instant) {
        throw IOException("synthetic storage failure")
      }
    }

  val unreadableWorkouts: WorkoutRepository =
    object : WorkoutRepository by workouts {
      override suspend fun get(id: String): WorkoutRecord? {
        throw IOException("synthetic read failure")
      }
    }
}

@Preview
@Composable
private fun SummaryRoutePreview() {
  val scope = rememberCoroutineScope()
  val viewModel = remember {
    SummaryViewModel(
      SummaryPreviewFixtures.record.id,
      SummaryPreviewFixtures.workouts,
      SummaryPreviewFixtures.journal,
      Clock.System,
      ZoneId.of("UTC"),
      SavedStateHandle(),
      scope,
      SummaryPreviewFixtures.dictation,
      SummaryPreviewFixtures.speechModels,
    )
  }
  AppTheme { Surface { SummaryRoute(viewModel, onDone = {}) } }
}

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
