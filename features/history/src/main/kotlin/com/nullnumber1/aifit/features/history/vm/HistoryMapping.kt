package com.nullnumber1.aifit.features.history.vm

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_NAME
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.FollowUpTurn
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.PlanChange
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.actualDurationMinutes
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.history.planChanges
import com.nullnumber1.aifit.core.model.history.runSessionLog
import com.nullnumber1.aifit.core.model.resolveExerciseId
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.sheetTarget
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.detail.CheckinUi
import com.nullnumber1.aifit.features.history.detail.DetailBlockUi
import com.nullnumber1.aifit.features.history.detail.DetailItemUi
import com.nullnumber1.aifit.features.history.detail.EditChangeUi
import com.nullnumber1.aifit.features.history.detail.EditUi
import com.nullnumber1.aifit.features.history.detail.HistoryDetailUiState
import com.nullnumber1.aifit.features.history.detail.SetFact
import com.nullnumber1.aifit.features.history.detail.nameOnlyTechnique
import com.nullnumber1.aifit.features.history.list.HistoryRowUi
import java.time.LocalDate
import java.time.ZoneId
import kotlin.time.toJavaInstant

/** One planned item with its exercise name and logged sets. Skipped logs are not facts. */
data class DetailItemData(
  val name: String,
  val item: Item,
  val sets: List<SetFact>,
  /** English catalog name shown under [name] only when a localized name differs from it. */
  val nameEnglish: String? = null,
  /** Resolved technique already localized by the shared catalog snapshot. */
  val technique: TechniqueContent = nameOnlyTechnique(name),
)

/** One block of the stored plan with its fact and feedback outcome. */
data class DetailBlockData(
  val kind: BlockKind,
  val format: BlockFormat,
  val timer: TimerSpec,
  val items: List<DetailItemData>,
  /** Last logged metcon result for the block; a repeat replaces the earlier one. */
  val metcon: MetconResult?,
  val rating: BlockRating?,
  val completed: Boolean,
)

/**
 * Connected detail state. Unit words are resolved in core:ui, so the screen only maps this into
 * [HistoryDetailUiState] (F13).
 */
sealed interface HistoryDetailVmState {
  data object Loading : HistoryDetailVmState

  data object NotFound : HistoryDetailVmState

  /** A failed read; the Route supplies the resource-backed explanation for the card. */
  data object Error : HistoryDetailVmState

  data class Content(
    val id: String,
    val title: String,
    val date: LocalDate,
    val status: WorkoutStatus,
    val durationMin: Int?,
    val tonnageKg: Double?,
    val rationale: String,
    val checkin: CheckinUi?,
    val blocks: List<DetailBlockData>,
    val edits: List<EditUi>,
    val effort: Int?,
    val howItWent: String?,
    /** Follow-up questions and answers of the debrief in order (F19). */
    val followUp: List<FollowUpTurn> = emptyList(),
    val deleteConfirmation: Boolean = false,
    /** A failed delete keeps the confirmation open so the user can retry or cancel. */
    val deleteError: Boolean = false,
    val place: PlaceLabel? = null,
    val isRunSession: Boolean = false,
    /** Completed with its debrief still waiting for extraction (F19). */
    val debriefPending: Boolean = false,
    /** A "Process now" attempt is running; the action stays disabled until it finishes. */
    val processing: Boolean = false,
    /** The last attempt failed; the debrief stays pending and the action can be retried. */
    val processError: Boolean = false,
  ) : HistoryDetailVmState
}

/**
 * Resolves a stored place id into a display label. A missing, blank or unknown id is no place at
 * all; the default place is localized by the screen only while its stored name is untouched.
 */
internal fun placeLabelOf(
  id: String?,
  placeNames: Map<String, String>,
  placeTypes: Map<String, PlaceType> = emptyMap(),
): PlaceLabel? {
  val name = id?.takeIf { it.isNotBlank() }?.let { placeNames[it] } ?: return null
  return if (id == DEFAULT_PLACE_ID && name == DEFAULT_PLACE_NAME) {
    PlaceLabel.DefaultPlace
  } else {
    PlaceLabel.Named(name, placeTypes[id])
  }
}

/** Place of a workout, taken from the record, never from its check-in. */
internal fun placeLabelOf(
  record: WorkoutRecord,
  placeNames: Map<String, String>,
  placeTypes: Map<String, PlaceType> = emptyMap(),
): PlaceLabel? = placeLabelOf(record.placeId, placeNames, placeTypes)

/** Generated workouts are future sessions, not history rows; the rest are newest first. */
internal fun historyRows(
  records: List<WorkoutRecord>,
  zone: ZoneId,
  placeNames: Map<String, String> = emptyMap(),
  placeTypes: Map<String, PlaceType> = emptyMap(),
): List<HistoryRowUi> =
  records
    .filter { it.status != WorkoutStatus.Generated }
    .sortedByDescending { it.completedAt ?: it.createdAt }
    .map { record ->
      val at = (record.completedAt ?: record.createdAt).toJavaInstant().atZone(zone).toLocalDate()
      HistoryRowUi(
        id = record.id,
        date = at,
        title = record.plan.title,
        // Only a measured session has a duration; the plan estimate is not a fact (#341).
        durationMinutes = record.actualDurationMinutes(),
        blockKinds = record.plan.blocks.map { it.kind },
        effort = record.feedback?.effort,
        status = record.status,
        place = placeLabelOf(record, placeNames, placeTypes),
        isRunSession = record.isRunSession(),
        runLog = record.runSessionLog(),
        debriefPending = record.debriefPending,
        debriefText =
          record.feedback?.howItWent?.takeIf { record.debriefPending && it.isNotBlank() },
      )
    }

/** Pure record-to-state mapping; [names] maps catalog ids to their user-facing names. */
internal fun detailState(
  record: WorkoutRecord,
  names: Map<String, String>,
  zone: ZoneId,
  placeNames: Map<String, String> = emptyMap(),
  placeTypes: Map<String, PlaceType> = emptyMap(),
  englishNames: Map<String, String> = emptyMap(),
  techniques: Map<String, TechniqueContent> = emptyMap(),
): HistoryDetailVmState.Content {
  val blocks =
    record.plan.blocks.mapIndexed { index, block ->
      DetailBlockData(
        kind = block.kind,
        format = block.format,
        timer = block.timer,
        items =
          block.items.mapIndexed { itemIndex, item ->
            DetailItemData(
              name = itemName(item, names),
              nameEnglish = itemEnglishName(item, names, englishNames),
              technique = itemTechnique(item, itemName(item, names), techniques),
              item = item,
              sets =
                record.setLogs
                  .filter { it.blockIndex == index && it.itemIndex == itemIndex && it.done }
                  .sortedBy { it.setIndex }
                  .map { SetFact(it.kg, it.reps, it.timeSec, it.distanceM) },
            )
          },
        metcon = record.metconResults.lastOrNull { it.blockIndex == index },
        rating = record.feedback?.blockRatings?.get(index),
        completed = index in record.completedBlocks,
      )
    }
  val at = (record.completedAt ?: record.createdAt).toJavaInstant().atZone(zone).toLocalDate()
  return HistoryDetailVmState.Content(
    id = record.id,
    title = record.plan.title,
    date = at,
    status = record.status,
    // Measured duration only; a missing start leaves the chip out, like in the list (#341).
    durationMin = record.actualDurationMinutes(),
    // Only completed sets with both weight and reps lift: Σ kg × reps. No pair means no tonnage.
    tonnageKg =
      record.setLogs
        .mapNotNull { log ->
          if (log.done) log.kg?.let { kg -> log.reps?.let { reps -> kg * reps } } else null
        }
        .takeIf { it.isNotEmpty() }
        ?.sum(),
    rationale = record.plan.rationale,
    checkin = record.checkin?.let { CheckinUi(it.minutes, it.energy, it.soreAreas, it.note) },
    blocks = blocks,
    edits =
      record.edits.map {
        EditUi(
          it.at.toJavaInstant().atZone(zone).toLocalDateTime(),
          it.source,
          it.feedbackText,
          editChanges(it.before, it.after, names, techniques),
        )
      },
    effort = record.feedback?.effort,
    howItWent = record.feedback?.howItWent,
    followUp = record.feedback?.followUp.orEmpty(),
    place = placeLabelOf(record, placeNames, placeTypes),
    isRunSession = record.isRunSession(),
    debriefPending = record.debriefPending,
  )
}

/**
 * Maps the connected state onto the stateless screen; dose words live in core:ui (#236).
 * [errorText] is a resource string supplied by the Route, never a raw repository failure.
 */
internal fun HistoryDetailVmState.toUiState(errorText: String): HistoryDetailUiState =
  when (this) {
    HistoryDetailVmState.Loading -> HistoryDetailUiState.Loading
    HistoryDetailVmState.NotFound -> HistoryDetailUiState.NotFound
    HistoryDetailVmState.Error -> HistoryDetailUiState.Error(errorText)
    is HistoryDetailVmState.Content ->
      HistoryDetailUiState.Content(
        id = id,
        title = title,
        date = date,
        status = status,
        durationMin = durationMin,
        tonnageKg = tonnageKg,
        rationale = rationale,
        checkin = checkin,
        blocks = blocks.map { it.toUi() },
        edits = edits,
        effort = effort,
        howItWent = howItWent,
        followUp = followUp,
        place = place,
        isRunSession = isRunSession,
        debriefPending = debriefPending,
        processing = processing,
        processError = processError,
        deleteConfirmation = deleteConfirmation,
        deleteError = deleteError,
      )
  }

private fun DetailBlockData.toUi(): DetailBlockUi =
  DetailBlockUi(
    kind = kind,
    format = format,
    timer = timer,
    items =
      items.map { item ->
        DetailItemUi(item.name, item.item, item.sets, item.nameEnglish, item.technique)
      },
    metconResult = metcon,
    rating = rating,
    completed = completed,
  )

/**
 * Resolved technique of a row, looked up through the current catalog id so an item stored under a
 * merged id opens the kept exercise. A proposed exercise or an id outside the catalog keeps its own
 * name and no catalog content.
 */
private fun itemTechnique(
  item: Item,
  name: String,
  techniques: Map<String, TechniqueContent>,
): TechniqueContent =
  item.exerciseId?.let { techniques[it] ?: techniques[resolveExerciseId(it)] }
    ?: nameOnlyTechnique(name)

/** Coach note a technique sheet shows for one version of an item, as a block item row does. */
private fun itemNote(item: Item): String? = item.note ?: item.newExercise?.description

/** Catalog name for a catalog id, or the proposed name; the raw id is the last fallback. */
private fun itemName(item: Item, names: Map<String, String>): String =
  item.newExercise?.name ?: item.exerciseId?.let { names[it] ?: it }.orEmpty()

/**
 * English caption of a localized catalog name, with the same rule as a run screen plan row. A
 * proposed exercise is already stored under its own name, so it never gets a caption.
 */
private fun itemEnglishName(
  item: Item,
  names: Map<String, String>,
  englishNames: Map<String, String>,
): String? {
  val name = itemName(item, names)
  val english = item.newExercise?.name ?: item.exerciseId?.let { englishNames[it] }
  return english?.takeIf { it.isNotEmpty() && it != name }
}

private fun editChanges(
  before: WorkoutPlan,
  after: WorkoutPlan,
  names: Map<String, String>,
  techniques: Map<String, TechniqueContent>,
): List<EditChangeUi> = planChanges(before, after).map { it.toChangeUi(names, techniques) }

private fun PlanChange.toChangeUi(
  names: Map<String, String>,
  techniques: Map<String, TechniqueContent>,
): EditChangeUi {
  fun name(item: Item) = itemName(item, names)
  fun technique(item: Item) = itemTechnique(item, name(item), techniques)
  return when (this) {
    is PlanChange.ExerciseSwapped ->
      EditChangeUi.ExerciseSwapped(
        from = name(from),
        to = name(to),
        fromTechnique = technique(from),
        toTechnique = technique(to),
        fromNote = itemNote(from),
        toNote = itemNote(to),
      )
    is PlanChange.ItemAdded ->
      EditChangeUi.ItemAdded(name(added), technique(added), itemNote(added))
    is PlanChange.ItemRemoved ->
      EditChangeUi.ItemRemoved(name(removed), technique(removed), itemNote(removed))
    is PlanChange.ItemChanged ->
      EditChangeUi.ItemChanged(name(exercise), technique(exercise), itemNote(exercise))
    is PlanChange.DoseChanged ->
      EditChangeUi.DoseChanged(
        name(exercise),
        field,
        from,
        to,
        technique(exercise),
        itemNote(exercise),
      )
    is PlanChange.LoadChanged ->
      EditChangeUi.LoadChanged(name(exercise), from, to, technique(exercise), itemNote(exercise))
    is PlanChange.BlockAdded -> EditChangeUi.BlockAdded(added.sheetTarget(::technique))
    is PlanChange.BlockRemoved -> EditChangeUi.BlockRemoved(removed.sheetTarget(::technique))
    is PlanChange.BlockChanged -> EditChangeUi.BlockChanged(block + 1)
    PlanChange.PlanTextChanged -> EditChangeUi.PlanTextChanged
  }
}
