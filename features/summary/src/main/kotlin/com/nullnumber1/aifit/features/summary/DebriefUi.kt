package com.nullnumber1.aifit.features.summary

import androidx.annotation.StringRes
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.isRun
import com.nullnumber1.aifit.core.model.history.runRepeats
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.technique.TechniqueContent
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget

/**
 * Phases of the bounded voice debrief (F19). Null on the screen means the debrief is not active.
 */
sealed interface DebriefUiState {
  /** Effort and ratings are collected; Continue starts the extraction. */
  data object Idle : DebriefUiState

  /** Waiting for the AI; shown as animation only, with no text placeholder (F19). */
  data object Working : DebriefUiState

  /** One follow-up question above the answer field, with earlier turns kept as a compact list. */
  data class Question(
    val text: String,
    val turns: List<DebriefTurn>,
    val answer: String,
    val followUps: Int,
  ) : DebriefUiState

  /** Plan versus actual table; the facts here are what Save writes. */
  data class Review(val rows: List<ReviewRow>) : DebriefUiState

  /** Extraction failed after the first send. */
  data class Failed(val kind: AiFailureKind) : DebriefUiState
}

/** One number column of a review row. A null field is shown as "Not recorded" (F19). */
data class ReviewValues(
  val kg: Double? = null,
  val reps: Int? = null,
  val timeSec: Int? = null,
  val distanceM: Double? = null,
  val rounds: Int? = null,
  val extraReps: Int? = null,
  val cappedOut: Boolean? = null,
  val done: Boolean = true,
)

/** User-facing title of a review row, resolved in the composition to follow the app language. */
sealed interface ReviewTitle {
  /** Free text of a proposed exercise, authored by the user and never translated. */
  data class Text(val value: String) : ReviewTitle

  /** Catalog exercise by id; the localized name is read at composition time. */
  data class Catalog(val exerciseId: String) : ReviewTitle

  data class Resource(@StringRes val res: Int) : ReviewTitle
}

/** The editor a review row opens: a set, a timed block score or a run. */
enum class ReviewEditorKind {
  Set,
  Metcon,
  Run,
}

/** One line of the compact plan-versus-actual table. [key] identifies a fact that can be edited. */
data class ReviewRow(
  val key: String,
  val title: ReviewTitle,
  val plan: ReviewValues,
  val actual: ReviewValues?,
  /** A done set has an editable weight cell; a skipped set and a run have none (F19, #622). */
  val editableKg: Boolean = false,
  val editor: ReviewEditorKind = ReviewEditorKind.Set,
  /** Format of the block behind a score row; null for set rows. Selects its result fields (F19). */
  val format: BlockFormat? = null,
  /** Whether a set prescribes a load, including RPE and percent of one-rep max. */
  val loadPrescribed: Boolean = false,
  /** Incremented by a full editor save so the inline weight cell refreshes from the new values. */
  val revision: Int = 0,
  /** Non-null for an exercise row: its title opens the shared technique sheet. */
  val technique: TechniqueContent? = null,
  /** Coach note of a suggested exercise, shown inside its technique sheet. */
  val note: String? = null,
)

/** Callbacks the summary screen needs once the debrief is active. */
data class DebriefCallbacks(
  val onContinue: () -> Unit,
  val onAnswer: (String) -> Unit,
  val onSend: () -> Unit,
  val onEnough: () -> Unit,
  val onKgChanged: (String, Double?) -> Unit,
  val onRowEdited: (String, ReviewValues) -> Unit,
  val onRetry: () -> Unit,
  val onSaveWithoutDetails: () -> Unit,
  val onSave: () -> Unit,
  val onDictate: () -> Unit,
  /** Opens the shared technique sheet from a review row's exercise title. */
  val onExerciseClick: (TechniqueSheetTarget) -> Unit = {},
)

private const val SET_KEY_PARTS = 4
private const val BLOCK_KEY_PARTS = 2

/** Parses a set row key into the plan indices of a set fact. */
internal fun setRowIndices(key: String): Triple<Int, Int, Int>? {
  val parts = key.split(':')
  if (parts.size != SET_KEY_PARTS || parts[0] != "s") return null
  val (_, block, item, set) = parts
  val blockIndex = block.toIntOrNull()
  val itemIndex = item.toIntOrNull()
  val setIndex = set.toIntOrNull()
  return if (blockIndex != null && itemIndex != null && setIndex != null) {
    Triple(blockIndex, itemIndex, setIndex)
  } else {
    null
  }
}

/**
 * Identity of the exercise group a review row belongs to. Two different positions can share a
 * localized name, so titles group by plan position rather than by displayed text.
 */
internal fun reviewGroupKey(key: String): String {
  val parts = key.split(':')
  return if (parts.size == SET_KEY_PARTS && parts[0] == "s") {
    "${parts[0]}:${parts[1]}:${parts[2]}"
  } else {
    key
  }
}

/** Position of an exercise in the plan, both parts from zero. */
internal data class ItemPlace(val block: Int, val item: Int)

/**
 * The places in the plan of every title. [titles] are the shown names of [rows], in the same order:
 * two exercises can share a name, and a listener only hears the name.
 */
internal fun placesByTitle(
  rows: List<ReviewRow>,
  titles: List<String>,
): Map<String, Set<ItemPlace>> =
  buildMap<String, MutableSet<ItemPlace>> {
    rows.zip(titles).forEach { (row, title) ->
      setRowIndices(row.key)?.let { (block, item, _) ->
        getOrPut(title) { mutableSetOf() } += ItemPlace(block, item)
      }
    }
  }

/** Parses a block row key into the plan index of a block result. */
internal fun blockRowIndex(key: String): Int? {
  val parts = key.split(':')
  return if (parts.size == BLOCK_KEY_PARTS && parts[0] == "b") parts[1].toIntOrNull() else null
}

/**
 * Builds the review table from the plan and the extracted facts (F19). [names] holds catalog names
 * by exercise id; it feeds the technique fallback only. Titles of catalog exercises carry the id so
 * the composition can resolve the name in the current app language.
 */
internal fun buildReviewRows(
  plan: WorkoutPlan,
  facts: DebriefFacts,
  names: Map<String, String> = emptyMap(),
  techniques: Map<String, TechniqueContent> = emptyMap(),
): List<ReviewRow> = buildList {
  plan.blocks.forEachIndexed { blockIndex, block ->
    block.items.forEachIndexed { itemIndex, item ->
      val title = titleFor(item)
      // A run is one fact with the total of its repeats, so it has one row even without sets.
      val rows = if (item.isRun()) 1 else item.sets ?: 0
      val dose = if (item.isRun()) item.totalDose(block) else item
      repeat(rows) { setIndex ->
        add(setRow(blockIndex, itemIndex, setIndex, dose, facts, title, names, techniques))
      }
    }
    if (block.format in SCORE_FORMATS) add(scoreRow(blockIndex, block, facts))
  }
}

/** The planned distance and time of a run over all its sets, or over the rounds of the timer. */
private fun Item.totalDose(block: Block): Item {
  val repeats = runRepeats(block.timer)
  return copy(timeSec = timeSec?.times(repeats), distanceM = distanceM?.times(repeats))
}

private fun titleFor(item: Item): ReviewTitle {
  val exerciseId = item.exerciseId
  if (exerciseId != null) return ReviewTitle.Catalog(exerciseId)
  val proposed = item.newExercise?.name?.takeIf { it.isNotBlank() }
  return if (proposed != null) ReviewTitle.Text(proposed)
  else ReviewTitle.Resource(R.string.summary_debrief_exercise_unknown)
}

private fun setRow(
  blockIndex: Int,
  itemIndex: Int,
  setIndex: Int,
  item: Item,
  facts: DebriefFacts,
  title: ReviewTitle,
  names: Map<String, String>,
  techniques: Map<String, TechniqueContent>,
): ReviewRow {
  val technique =
    item.exerciseId?.let { techniques[it] }
      ?: item.newExercise?.name?.let { TechniqueContent(it, emptyList(), emptyList()) }
      ?: item.exerciseId?.let { names[it] }?.let { TechniqueContent(it, emptyList(), emptyList()) }
  val fact =
    facts.setLogs.firstOrNull {
      it.blockIndex == blockIndex && it.itemIndex == itemIndex && it.setIndex == setIndex
    }
  return ReviewRow(
    key = "s:$blockIndex:$itemIndex:$setIndex",
    title = title,
    plan =
      ReviewValues(
        kg = item.load?.kg,
        reps = item.reps,
        timeSec = item.timeSec,
        distanceM = item.distanceM?.toDouble(),
      ),
    actual =
      fact?.let {
        ReviewValues(
          kg = it.kg,
          reps = it.reps,
          timeSec = it.timeSec,
          distanceM = it.distanceM,
          done = it.done,
        )
      },
    // A run has no weight. Its cell would also take the tap that opens the run editor.
    editableKg = fact?.done == true && !item.isRun(),
    // A run started from Today has no planned distance, so the exercise decides as well (#622).
    editor =
      if (item.distanceM != null || item.isRun()) ReviewEditorKind.Run else ReviewEditorKind.Set,
    loadPrescribed = item.load != null,
    technique = technique,
    note = item.note ?: item.newExercise?.description,
  )
}

private fun scoreRow(blockIndex: Int, block: Block, facts: DebriefFacts): ReviewRow {
  val fact = facts.metconResults.firstOrNull { it.blockIndex == blockIndex }
  return ReviewRow(
    key = "b:$blockIndex",
    title = ReviewTitle.Resource(block.format.labelRes()),
    plan =
      ReviewValues(
        rounds = block.timer.rounds,
        timeSec = block.timer.durationSec ?: block.timer.timeCapSec,
      ),
    actual =
      fact?.let {
        ReviewValues(
          rounds = it.rounds,
          extraReps = it.extraReps,
          timeSec = it.timeSec,
          cappedOut = it.cappedOut,
        )
      },
    editor = ReviewEditorKind.Metcon,
    format = block.format,
  )
}

private val SCORE_FORMATS =
  setOf(
    BlockFormat.Amrap,
    BlockFormat.Emom,
    BlockFormat.ForTime,
    BlockFormat.Intervals,
    BlockFormat.Tabata,
  )
