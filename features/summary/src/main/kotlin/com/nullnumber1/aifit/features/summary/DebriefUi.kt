package com.nullnumber1.aifit.features.summary

import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts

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

/** One line of the compact plan-versus-actual table. [key] identifies a fact that can be edited. */
data class ReviewRow(
  val key: String,
  val title: String,
  val plan: ReviewValues,
  val actual: ReviewValues?,
  /** A done set has an editable weight cell; a skipped set has none (F19 clarification). */
  val editableKg: Boolean = false,
)

/** Callbacks the summary screen needs once the debrief is active. */
data class DebriefCallbacks(
  val onContinue: () -> Unit,
  val onAnswer: (String) -> Unit,
  val onSend: () -> Unit,
  val onEnough: () -> Unit,
  val onKgChanged: (String, Double?) -> Unit,
  val onRetry: () -> Unit,
  val onSaveWithoutDetails: () -> Unit,
  val onSave: () -> Unit,
  val onDictate: () -> Unit,
)

/** Builds the review table from the plan and the extracted facts (F19). */
internal fun buildReviewRows(plan: WorkoutPlan, facts: DebriefFacts): List<ReviewRow> = buildList {
  plan.blocks.forEachIndexed { blockIndex, block ->
    block.items.forEachIndexed { itemIndex, item ->
      val title = item.newExercise?.name ?: item.exerciseId ?: "Item"
      repeat(item.sets ?: 0) { setIndex ->
        val fact =
          facts.setLogs.firstOrNull {
            it.blockIndex == blockIndex && it.itemIndex == itemIndex && it.setIndex == setIndex
          }
        add(
          ReviewRow(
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
            editableKg = fact?.done == true,
          ),
        )
      }
    }
    if (block.format in SCORE_FORMATS) {
      val fact = facts.metconResults.firstOrNull { it.blockIndex == blockIndex }
      add(
        ReviewRow(
          key = "b:$blockIndex",
          title = block.format.name,
          plan = ReviewValues(),
          actual =
            fact?.let {
              ReviewValues(
                rounds = it.rounds,
                extraReps = it.extraReps,
                timeSec = it.timeSec,
                cappedOut = it.cappedOut,
              )
            },
        ),
      )
    }
  }
}

private val SCORE_FORMATS =
  setOf(
    BlockFormat.Amrap,
    BlockFormat.Emom,
    BlockFormat.ForTime,
    BlockFormat.Intervals,
    BlockFormat.Tabata,
  )
