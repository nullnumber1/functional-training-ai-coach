package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.client.AiConfig
import com.nullnumber1.aifit.core.ai.debrief.AlwaysOnline
import com.nullnumber1.aifit.core.ai.debrief.NetworkStatus
import com.nullnumber1.aifit.core.ai.prompt.GenerationMessages
import com.nullnumber1.aifit.core.ai.prompt.PromptVersion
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
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.CheckinOptionsSource
import com.nullnumber1.aifit.core.model.history.EmptyCheckinOptionsSource
import java.time.Clock
import java.time.ZoneId
import kotlinx.coroutines.flow.first

/** Result of one generation attempt, with a stable id for a saved workout. */
sealed interface GenerationOutcome {
  data class Generated(val workoutId: String) : GenerationOutcome

  data object NotConfigured : GenerationOutcome

  data class Failed(val kind: AiFailureKind, val errors: List<String>) : GenerationOutcome
}

/** Generates a workout with or without a check-in (F4, F9). */
fun interface WorkoutGenerator : CheckinOptionsSource {
  suspend fun generate(checkin: Checkin?): GenerationOutcome

  /** Pre-generation has no check-in but still knows the place (F9). */
  suspend fun generate(checkin: Checkin?, place: Place? = null): GenerationOutcome =
    generate(checkin)

  suspend fun generate(
    checkin: Checkin?,
    onProgress: suspend (WorkoutStreamProgress) -> Unit,
    place: Place? = null,
  ): GenerationOutcome = generate(checkin, place)
}

/**
 * Builds a bounded context from settings, profile, inventory, catalog and history, asks the model
 * for a validated plan and stores it. Only the filtered catalog is given to both the context and
 * the validator, so the model cannot be told about an exercise it may not use.
 */
class GenerateWorkout(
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
  private val checkinSource: CheckinOptionsSource = EmptyCheckinOptionsSource,
  private val network: NetworkStatus = AlwaysOnline,
) : WorkoutGenerator {
  override suspend fun checkinOptions() = checkinSource.checkinOptions()

  override suspend fun generate(checkin: Checkin?): GenerationOutcome = generate(checkin, {}, null)

  override suspend fun generate(checkin: Checkin?, place: Place?): GenerationOutcome =
    generate(checkin, {}, place)

  override suspend fun generate(
    checkin: Checkin?,
    onProgress: suspend (WorkoutStreamProgress) -> Unit,
    place: Place?,
  ): GenerationOutcome {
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
        checkin,
        explicitPlace = place,
      )
    return when {
      setup == null -> GenerationOutcome.NotConfigured
      // Without a catalog line the model has no valid exercise id and validation would always
      // fail. Report it before creating a client or spending a request.
      setup.context.catalogUnavailable ->
        GenerationOutcome.Failed(
          AiFailureKind.CatalogUnavailable,
          listOf("No exercises are available for a workout; check the catalog and gym inventory"),
        )
      else -> {
        val messages =
          GenerationMessages.build(setup.context, checkin, setup.today, catalog.language())
        val client = clients.get(AiConfig(setup.ai.baseUrl, setup.ai.model, setup.key))
        val result =
          StructuredWorkoutRequest(client, setup.validator, setup.ai.baseUrl, setup.ai.model)(
            messages = messages,
            targetMinutes = checkin?.minutes,
            onProgress = onProgress,
          )
        when (result) {
          is StructuredWorkoutResult.Success -> {
            val id =
              workouts.createGenerated(
                result.plan,
                checkin,
                PromptVersion.CURRENT,
                setup.now,
                placeId = setup.place.id,
              )
            GenerationOutcome.Generated(id)
          }
          is StructuredWorkoutResult.Failure ->
            GenerationOutcome.Failed(
              result.reason.failureKind().withConnectivity(network.online.first()),
              result.errors,
            )
        }
      }
    }
  }
}
