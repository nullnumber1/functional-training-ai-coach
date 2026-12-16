package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.CoachContextInput
import com.nullnumber1.aifit.core.ai.context.ContextBuilder
import com.nullnumber1.aifit.core.ai.prompt.GenerationMessages
import com.nullnumber1.aifit.core.ai.structured.schemaDialectFor
import com.nullnumber1.aifit.core.ai.weather.WeatherClient
import com.nullnumber1.aifit.core.ai.weather.WeatherSummaryRenderer
import com.nullnumber1.aifit.core.catalog.available
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.availableEquipmentAt
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.summary.HistorySummaryCalculator
import com.nullnumber1.aifit.core.model.placeInventory
import com.nullnumber1.aifit.core.model.withMergedIds
import java.time.Clock
import java.time.Instant as JavaInstant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.Instant
import kotlinx.coroutines.flow.first

/** Everything generation and feedback rework need once configuration is known to be complete. */
internal data class AiRequestSetup(
  val ai: AiSettings,
  val key: String,
  val now: Instant,
  val today: LocalDate,
  val context: CoachContext,
  val validator: WorkoutValidator,
  /** The place resolved from the request, the record, the check-in or the repository. */
  val place: Place,
)

/**
 * Shared bounded context and validator (F4, F6, §5.3); `null` means no usable provider or profile.
 * The place is resolved in priority order: the explicit request place, the record's place, the
 * check-in place, the default place, then the first one. With no place at all there is nothing to
 * plan for, so the caller takes the existing "not configured" path instead of crashing.
 */
internal suspend fun assembleAiRequest(
  settings: SettingsRepository,
  profile: ProfileRepository,
  places: PlaceRepository,
  equipmentPool: EquipmentPoolRepository,
  catalog: CatalogRepository,
  workouts: WorkoutRepository,
  journal: CoachJournalRepository,
  weather: WeatherClient,
  clock: Clock,
  zone: ZoneId,
  checkin: Checkin?,
  explicitPlace: Place? = null,
  recordPlaceId: String? = null,
): AiRequestSetup? {
  val ai = settings.ai.first()
  val key = settings.apiKey()?.takeIf { it.isNotBlank() }
  val athlete =
    if (key == null || ai.baseUrl.isBlank() || ai.model.isBlank()) null else profile.get()
  val allPlaces = places.observeAll().first()
  val place = resolvePlace(allPlaces, explicitPlace, recordPlaceId, checkin)
  if (key == null || athlete == null || place == null) return null
  // Only the items ticked for this session are carried; without a check-in nothing is carried.
  val carried = checkin?.carried ?: emptySet()
  val all = catalog.all()
  val available = all.available(placeInventory(place.inventory, carried)).forCheckin(checkin)
  val completed = workouts.recent(Int.MAX_VALUE)
  val now = clock.instant()
  val today = now.atZone(zone).toLocalDate()
  // An empty catalog makes the request fail before the model is called, so no lookup is spent.
  val weatherLine = weatherLine(weather, place, available.isNotEmpty(), now, zone)
  val patternsById = all.associate { it.id.value to it.pattern }.withMergedIds()
  val placeNames = workouts.observePlaceNames().first()
  val summary =
    HistorySummaryCalculator.calculate(
      completed,
      patternsById,
      zone,
      today,
      placeNames = placeNames,
    )
  val context =
    ContextBuilder.build(
      CoachContextInput(
        seed = athlete.seed,
        frequencyPerWeek = athlete.frequencyPerWeek,
        place = place,
        places = allPlaces,
        customNames = equipmentPool.custom().associate { it.id to it.name },
        carried = carried,
        placeNames = placeNames,
        catalog = available,
        recentWorkouts = completed.take(10),
        summary = summary,
        journal = journal.latest()?.text,
        zone = zone,
        tokenBudget =
          GenerationMessages.contextBudget(
            ai.tokenBudget,
            checkin,
            schemaDialectFor(ai.baseUrl),
          ),
        usedExerciseIds = usedExerciseIds(completed),
        weatherLine = weatherLine,
      ),
    )
  return AiRequestSetup(
    ai,
    key,
    Instant.fromEpochMilliseconds(now.toEpochMilli()),
    today,
    context,
    validatorFor(available, availableEquipmentAt(place.inventory, carried)),
    place,
  )
}

/** One Weather line, or null when the place opts out or no usable forecast can be fetched (F17). */
private suspend fun weatherLine(
  weather: WeatherClient,
  place: Place,
  hasCatalog: Boolean,
  now: JavaInstant,
  zone: ZoneId,
): String? {
  val location = place.location
  if (!hasCatalog || !place.weatherMatters || location == null) return null
  val forecast = weather.forecast(location, zone, now)
  return forecast?.let { WeatherSummaryRenderer.render(it, now, zone) }
    ?: WeatherSummaryRenderer.UNAVAILABLE
}

/** The place of a request, in priority order; `null` only when the user has no place at all. */
private fun resolvePlace(
  allPlaces: List<Place>,
  explicit: Place?,
  recordPlaceId: String?,
  checkin: Checkin?,
): Place? =
  explicit
    ?: recordPlaceId?.let { id -> allPlaces.firstOrNull { it.id == id } }
    ?: checkin?.placeId?.let { id -> allPlaces.firstOrNull { it.id == id } }
    ?: allPlaces.firstOrNull { it.id == DEFAULT_PLACE_ID }
    ?: allPlaces.firstOrNull()

/** Exercises the athlete has already been given, so the context can prefer fresh ones. */
private fun usedExerciseIds(completed: List<WorkoutRecord>): Set<String> =
  completed
    .flatMap { record ->
      record.plan.blocks.flatMap { block -> block.items.mapNotNull { it.exerciseId } }
    }
    .toSet()

/**
 * Partner exercises are opt-in: only a check-in taken with a partner lifts the solo restriction.
 * Rework passes the flag stored with the workout, so an edit mid-run keeps its partner choice.
 */
private fun List<Exercise>.forCheckin(checkin: Checkin?): List<Exercise> =
  if (checkin?.withPartner == true) this else filterNot { it.requiresPartner }

/** The validator accepts only catalog exercises whose equipment is available at this place. */
private fun validatorFor(
  available: List<Exercise>,
  availableEquipment: Set<Equipment>,
): WorkoutValidator =
  WorkoutValidator(
    catalog =
      available.associate { it.id.value to it.equipmentOptions.ifEmpty { listOf(it.equipment) } },
    availableEquipment = availableEquipment,
  )
