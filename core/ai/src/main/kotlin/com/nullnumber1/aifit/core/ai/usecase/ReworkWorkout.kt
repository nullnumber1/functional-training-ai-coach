package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.debrief.AlwaysOnline
import com.nullnumber1.aifit.core.ai.debrief.NetworkStatus
import com.nullnumber1.aifit.core.ai.prompt.ReworkMessages
import com.nullnumber1.aifit.core.ai.structured.StructuredWorkoutRequest
import com.nullnumber1.aifit.core.ai.structured.StructuredWorkoutResult
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.weather.WeatherClient
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Edit
import com.nullnumber1.aifit.core.model.history.EditSource
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.acceptsRework
import com.nullnumber1.aifit.core.model.history.lockedBlocks
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** Result of one feedback rework (F6). */
sealed interface ReworkOutcome {
  data object Reworked : ReworkOutcome

  data object NotConfigured : ReworkOutcome

  /** Every block has a recorded fact, so there is nothing the model may change. */
  data object NothingToRework : ReworkOutcome

  data class Failed(val kind: AiFailureKind, val errors: List<String>) : ReworkOutcome
}

/** Rewrites the unfinished blocks of one stored workout from a single feedback line (F6). */
fun interface WorkoutReworker {
  suspend fun rework(workoutId: String, feedback: String): ReworkOutcome

  suspend fun rework(
    workoutId: String,
    feedback: String,
    onProgress: suspend (WorkoutStreamProgress) -> Unit,
  ): ReworkOutcome = rework(workoutId, feedback)
}

internal const val STALE_RECORD_ERROR =
  "the workout changed while the rework was requested; nothing was saved"

/** Repair text for an answer that changed or shifted a block with a recorded fact (F6, D19). */
internal fun lockedBlocksError(locked: Set<Int>): String =
  "blocks ${locked.sorted().joinToString(", ")} have recorded results: return each of them " +
    "unchanged at the same index and do not insert, remove or reorder blocks before them"

/**
 * Reworks with the generation context and saves one [EditSource.AiFeedback] edit. The answer is
 * accepted only through [acceptsRework]; a changed or shifted locked block is a repairable error
 * inside the shared [StructuredWorkoutRequest] budget. The record is read again before saving, so a
 * fact recorded while the model was answering is never overwritten.
 */
class ReworkWorkout(
  private val settings: SettingsRepository,
  private val profile: ProfileRepository,
  private val places: PlaceRepository,
  private val equipmentPool: EquipmentPoolRepository,
  private val catalog: CatalogRepository,
  private val workouts: WorkoutRepository,
  private val journal: CoachJournalRepository,
  private val clients: ChatClientProvider,
  private val weather: WeatherClient,
  private val clock: Clock,
  private val zone: ZoneId,
  private val network: NetworkStatus = AlwaysOnline,
) : WorkoutReworker {
  override suspend fun rework(workoutId: String, feedback: String): ReworkOutcome =
    rework(workoutId, feedback) {}

  override suspend fun rework(
    workoutId: String,
    feedback: String,
    onProgress: suspend (WorkoutStreamProgress) -> Unit,
  ): ReworkOutcome {
    val record =
      workouts.get(workoutId) ?: throw IllegalArgumentException("Unknown workout id: $workoutId")
    require(record.status == WorkoutStatus.Generated || record.status == WorkoutStatus.InProgress) {
      "Cannot rework a ${record.status} workout: $workoutId"
    }
    require(feedback.isNotBlank()) { "Feedback must not be blank" }
    val frozen = record.lockedBlocks()
    if (frozen.size >= record.plan.blocks.size) return ReworkOutcome.NothingToRework
    val setup =
      assembleAiRequest(
        settings,
        profile,
        places,
        equipmentPool,
        catalog,
        workouts,
        journal,
        weather,
        clock,
        zone,
        record.checkin,
        recordPlaceId = record.placeId,
      )
    return when {
      setup == null -> ReworkOutcome.NotConfigured
      // The same pre-send refusal as generation: an empty catalog cannot yield a valid plan.
      setup.context.catalogUnavailable ->
        ReworkOutcome.Failed(
          AiFailureKind.CatalogUnavailable,
          listOf("No exercises are available for a workout; check the catalog and gym inventory"),
        )
      else -> requestRework(workoutId, feedback, record, frozen, setup, onProgress)
    }
  }

  private suspend fun requestRework(
    workoutId: String,
    feedback: String,
    record: WorkoutRecord,
    frozen: Set<Int>,
    setup: AiRequestSetup,
    onProgress: suspend (WorkoutStreamProgress) -> Unit,
  ): ReworkOutcome {
    val client = clients.get(AiConfig(setup.ai.baseUrl, setup.ai.model, setup.key))
    val messages =
      ReworkMessages.build(setup.context, record, frozen, feedback, setup.today, catalog.language())
    // A record without a check-in (backup restore, pre-check-in data) still has a plan duration.
    val targetMinutes = record.checkin?.minutes ?: record.plan.estimatedMinutes
    val result =
      StructuredWorkoutRequest(client, setup.validator, setup.ai.baseUrl, setup.ai.model)(
        messages = messages,
        targetMinutes = targetMinutes,
        check = {
          if (record.acceptsRework(it)) emptyList() else listOf(lockedBlocksError(frozen))
        },
        lockedBlocks = frozen,
        onProgress = onProgress,
      )
    return when (result) {
      is StructuredWorkoutResult.Failure ->
        ReworkOutcome.Failed(
          result.reason.failureKind().withConnectivity(network.online.first()),
          result.errors,
        )
      is StructuredWorkoutResult.Success -> save(workoutId, feedback, record, result.plan, setup)
    }
  }

  /**
   * Saves [after] only if the stored record still has the plan and facts it was checked against.
   */
  private suspend fun save(
    workoutId: String,
    feedback: String,
    record: WorkoutRecord,
    after: WorkoutPlan,
    setup: AiRequestSetup,
  ): ReworkOutcome {
    val fresh = workouts.get(workoutId)
    val unchanged =
      fresh != null &&
        (fresh.status == WorkoutStatus.Generated || fresh.status == WorkoutStatus.InProgress) &&
        fresh.plan == record.plan &&
        fresh.acceptsRework(after)
    if (!unchanged) {
      return ReworkOutcome.Failed(AiFailureKind.InvalidAnswer, listOf(STALE_RECORD_ERROR))
    }
    workouts.applyEdit(
      workoutId,
      Edit(setup.now, EditSource.AiFeedback, feedback.trim(), record.plan, after),
    )
    return ReworkOutcome.Reworked
  }
}
