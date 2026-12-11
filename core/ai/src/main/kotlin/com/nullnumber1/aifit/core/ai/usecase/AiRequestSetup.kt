package com.nullnumber1.aifit.core.ai.usecase

import com.nullnumber1.aifit.core.ai.context.CoachContext
import com.nullnumber1.aifit.core.ai.context.CoachContextInput
import com.nullnumber1.aifit.core.ai.context.ContextBuilder
import com.nullnumber1.aifit.core.ai.prompt.GenerationMessages
import com.nullnumber1.aifit.core.ai.structured.schemaDialectFor
import com.nullnumber1.aifit.core.catalog.available
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.inventory.EquipmentRepository
import com.nullnumber1.aifit.core.data.journal.CoachJournalRepository
import com.nullnumber1.aifit.core.data.profile.ProfileRepository
import com.nullnumber1.aifit.core.data.settings.AiSettings
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.summary.HistorySummaryCalculator
import java.time.Clock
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
)

/**
 * Shared bounded context and validator (F4, F6, §5.3); `null` means no usable provider or profile.
 */
internal suspend fun assembleAiRequest(
  settings: SettingsRepository,
  profile: ProfileRepository,
  equipment: EquipmentRepository,
  catalog: CatalogRepository,
  workouts: WorkoutRepository,
  journal: CoachJournalRepository,
  clock: Clock,
  zone: ZoneId,
  checkin: Checkin?,
  place: Place? = null,
): AiRequestSetup? {
  val ai = settings.ai.first()
  val key = settings.apiKey()?.takeIf { it.isNotBlank() }
  val athlete =
    if (key == null || ai.baseUrl.isBlank() || ai.model.isBlank()) null else profile.get()
  if (key == null || athlete == null) return null
  val inventory = equipment.current()
  val all = catalog.all()
  val available = all.available(inventory)
  val completed = workouts.recent(Int.MAX_VALUE)
  val now = clock.instant()
  val today = now.atZone(zone).toLocalDate()
  val patternsById = all.associate { it.id.value to it.pattern }
  val summary =
    HistorySummaryCalculator.calculate(
      completed,
      patternsById,
      zone,
      today,
      placeNames = workouts.observePlaceNames().first(),
    )
  val context =
    ContextBuilder.build(
      CoachContextInput(
        seed = athlete.seed,
        frequencyPerWeek = athlete.frequencyPerWeek,
        equipment = inventory,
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
            place,
          ),
        usedExerciseIds = usedExerciseIds(completed),
      ),
    )
  return AiRequestSetup(
    ai,
    key,
    Instant.fromEpochMilliseconds(now.toEpochMilli()),
    today,
    context,
    validatorFor(available, inventory),
  )
}

/** Exercises the athlete has already been given, so the context can prefer fresh ones. */
private fun usedExerciseIds(completed: List<WorkoutRecord>): Set<String> =
  completed
    .flatMap { record ->
      record.plan.blocks.flatMap { block -> block.items.mapNotNull { it.exerciseId } }
    }
    .toSet()

/** The validator accepts only catalog exercises whose equipment is available now. */
private fun validatorFor(
  available: List<Exercise>,
  inventory: Map<Equipment, EquipmentStatus>,
): WorkoutValidator =
  WorkoutValidator(
    catalog =
      available.associate { it.id.value to it.equipmentOptions.ifEmpty { listOf(it.equipment) } },
    availableEquipment = inventory.filterValues { it == EquipmentStatus.Available }.keys,
  )
