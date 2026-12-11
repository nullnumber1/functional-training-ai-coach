package com.nullnumber1.aifit.core.ai.context

import com.nullnumber1.aifit.core.model.Exercise
import kotlinx.serialization.serializer

/**
 * Fits an inventory-filtered catalog into the tokens left by the rest of the context (§5.3).
 * Exercises from the owner's history have priority; the remaining slots are handed out round-robin
 * across movement patterns, so a trimmed catalog still covers every pattern before it repeats one.
 * Order inside a group follows the catalog, which the repository keeps deterministically sorted.
 */
internal object CatalogTrimmer {
  fun select(
    exercises: List<Exercise>,
    usedExerciseIds: Set<String>,
    tokenBudget: Int,
  ): List<Exercise> {
    if (TokenEstimator.estimate(render(exercises)) <= tokenBudget) return exercises

    val used = exercises.filter { it.id.value in usedExerciseIds }
    val other = exercises.filterNot { it.id.value in usedExerciseIds }
    val kept = mutableListOf<Exercise>()
    var chars = 0

    fun add(candidates: List<Exercise>) {
      for (exercise in candidates) {
        val line = render(exercise)
        val added = if (kept.isEmpty()) line.length else line.length + 1
        // A line that does not fit is skipped: the remaining, shorter ones may still fit.
        if (TokenEstimator.estimateLength(chars + added) > tokenBudget) continue
        kept += exercise
        chars += added
      }
    }

    add(roundRobin(used))
    // Never drop a history exercise in favour of one the owner has never used.
    if (kept.size == used.size) add(roundRobin(other))
    return kept
  }

  /**
   * Compact catalog line: id | name | pattern | equipment options (no muscles, force or mechanic).
   */
  fun render(exercise: Exercise): String =
    listOf(
        exercise.id.value,
        exercise.name,
        serialName(exercise.pattern),
        exercise.equipmentOptions
          .ifEmpty { listOf(exercise.equipment) }
          .joinToString(" or ") { option ->
            if (option.isEmpty()) "none" else option.joinToString(", ") { serialName(it) }
          },
      )
      .joinToString(" | ")

  fun render(exercises: List<Exercise>): String = exercises.joinToString("\n") { render(it) }

  private fun roundRobin(exercises: List<Exercise>): List<Exercise> {
    val queues = exercises.groupBy { it.pattern }.values.map { it.toMutableList() }
    return buildList {
      while (queues.any { it.isNotEmpty() }) {
        queues.forEach { queue ->
          if (queue.isNotEmpty()) add(queue.removeAt(0))
        }
      }
    }
  }
}

private inline fun <reified T : Enum<T>> serialName(value: T): String =
  serializer<T>().descriptor.getElementName(value.ordinal)
