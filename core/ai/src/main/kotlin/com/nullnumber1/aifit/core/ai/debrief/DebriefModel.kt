package com.nullnumber1.aifit.core.ai.debrief

import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.MetconResult
import kotlinx.serialization.Serializable

/** One answered follow-up: the question the app asked and what the user replied. */
data class DebriefTurn(val question: String, val answer: String)

/**
 * The whole debrief exchange in order: the user's text, then zero or more question and answer
 * pairs.
 */
data class DebriefExchange(val text: String, val turns: List<DebriefTurn> = emptyList())

/**
 * Input of one debrief extraction request. [plan] keeps the zero-based block, item and set indices
 * used by `SetLog` and `MetconResult`; the renderer writes them into the prompt. [exerciseNames]
 * maps catalog ids to names in [language], so the question can name exercises; an absent name falls
 * back to the id. No fact is written to storage here.
 */
data class DebriefInput(
  val plan: WorkoutPlan,
  val exchange: DebriefExchange,
  val metconDrafts: List<MetconResult> = emptyList(),
  val runElapsedSec: Int? = null,
  val language: TextLanguage = TextLanguage.EN,
  val exerciseNames: Map<String, String> = emptyMap(),
)

/** Actual result of one planned set. A null field means the user did not state it. */
@Serializable
data class SetFact(
  val blockIndex: Int,
  val itemIndex: Int,
  val setIndex: Int,
  val done: Boolean,
  val reps: Int? = null,
  val kg: Double? = null,
  val timeSec: Int? = null,
  val distanceM: Double? = null,
)

/** Score of one timed block. Null fields are reported in [DebriefResult.missing]. */
@Serializable
data class BlockFact(
  val blockIndex: Int,
  val rounds: Int? = null,
  val extraReps: Int? = null,
  val timeSec: Int? = null,
  val cappedOut: Boolean? = null,
)

/** Actual distance and time of a run item, keyed by its block and item indices. */
@Serializable
data class RunFact(
  val blockIndex: Int,
  val itemIndex: Int,
  val distanceM: Double? = null,
  val timeSec: Int? = null,
)

/** Reference to one required field the user has not stated yet. */
@Serializable
data class MissingField(
  val blockIndex: Int,
  val itemIndex: Int? = null,
  val setIndex: Int? = null,
  val field: String,
)

/** Structured answer of the debrief request, including the next follow-up question. */
@Serializable
data class DebriefResult(
  val sets: List<SetFact> = emptyList(),
  val blocks: List<BlockFact> = emptyList(),
  val runs: List<RunFact> = emptyList(),
  val missing: List<MissingField> = emptyList(),
  val question: String? = null,
)
