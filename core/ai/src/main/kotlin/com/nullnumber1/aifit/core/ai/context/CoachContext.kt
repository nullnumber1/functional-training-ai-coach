package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import java.time.ZoneId

/**
 * Raw material for one AI request: profile, inventory, catalog and the three history layers (§5.3).
 */
data class CoachContextInput(
  val seed: String,
  val frequencyPerWeek: Int,
  val equipment: Map<Equipment, EquipmentStatus>,
  /** Already filtered by the owner's inventory. */
  val catalog: List<Exercise>,
  /** Layer 1, newest first. */
  val recentWorkouts: List<WorkoutRecord>,
  /** Layer 2. */
  val summary: HistorySummary,
  /** Layer 3; null when the coach has not written a journal yet. */
  val journal: String?,
  val zone: ZoneId,
  /** Maximum number of tokens the assembled context may occupy. */
  val tokenBudget: Int,
  /** Exercise ids seen in the owner's history; kept first when the catalog must be trimmed. */
  val usedExerciseIds: Set<String> = emptySet(),
)

/** One titled block of the prompt. */
data class ContextSection(val title: String, val body: String)

/**
 * A bounded prompt context: sections in a fixed order, the ids of the workouts that survived
 * trimming and the measured cost of [render].
 */
data class CoachContext(
  val sections: List<ContextSection>,
  val includedWorkoutIds: List<String>,
  val estimatedTokens: Int,
  val overBudget: Boolean,
  /** True when no exercise is available at all, so a valid plan cannot be requested. */
  val catalogUnavailable: Boolean = false,
) {
  fun render(): String = sections.renderSections()
}

/** Sections render as Markdown headers separated by a blank line. */
internal fun List<ContextSection>.renderSections(): String =
  joinToString("\n\n") { "## ${it.title}\n${it.body}" }
