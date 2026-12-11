package com.nullnumber1.aifit.features.checkin.vm

import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.ai.usecase.WorkoutGenerator
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.AppearanceSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutCommands
import com.nullnumber1.aifit.core.data.workout.WorkoutQueries
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** Static collaborators for the route previews; no network, storage or real keys. */
internal object PreviewWorkouts :
  WorkoutRepository,
  WorkoutQueries by PreviewWorkoutQueries,
  WorkoutCommands by PreviewWorkoutCommands {
  override suspend fun insertIfAbsent(record: WorkoutRecord): Boolean = previewUnsupported()
}

internal object PreviewWorkoutQueries : WorkoutQueries {
  override fun observeAll(): Flow<List<WorkoutRecord>> = flowOf(emptyList())

  override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(null)

  override suspend fun get(id: String): WorkoutRecord? = null

  override fun observeNext(): Flow<WorkoutRecord?> = flowOf(null)

  override suspend fun recent(limit: Int): List<WorkoutRecord> = emptyList()

  override suspend fun completedCount(): Int = 0

  override suspend fun all(): List<WorkoutRecord> = emptyList()
}

internal object PreviewWorkoutCommands : WorkoutCommands {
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

internal object PreviewSettings : SettingsRepository {
  override val appearance: Flow<AppearanceSettings>
    get() = flowOf(AppearanceSettings())

  override suspend fun setAppearance(value: AppearanceSettings) = previewUnsupported()

  override val ai: Flow<AiSettings>
    get() = flowOf(AiSettings("https://synthetic.invalid/v1", "synthetic-model", 16_000, true))

  override suspend fun setAiEndpoint(baseUrl: String, model: String) = previewUnsupported()

  override suspend fun setTokenBudget(tokens: Int) = previewUnsupported()

  override suspend fun apiKey(): String? = null

  override suspend fun setApiKey(key: String) = previewUnsupported()

  override suspend fun clearApiKey() = previewUnsupported()

  override val onboardingCompleted: Flow<Boolean>
    get() = flowOf(true)

  override suspend fun setOnboardingCompleted() = previewUnsupported()
}

internal object PreviewGenerator : WorkoutGenerator {
  override suspend fun generate(checkin: Checkin?): GenerationOutcome =
    GenerationOutcome.Generated("preview")

  override suspend fun generate(checkin: Checkin?, place: Place?): GenerationOutcome =
    generate(checkin)
}

private fun previewUnsupported(): Nothing = error("Not used by previews")
