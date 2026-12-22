package com.nullnumber1.aifit.core.model

/**
 * Catalog entries that were merged into a kept exercise (#417). A stored plan or history item may
 * still reference a dropped id, so identity lookups resolve it to the kept one. Keys are never
 * added to the catalog list: a merged id stays an alias and cannot become a second exercise.
 */
val MERGED_EXERCISE_IDS: Map<String, String> =
  mapOf(
    // Duplicate of treadmill_run: same treadmill equipment, same run, contradictory patterns.
    "Running_Treadmill" to "treadmill_run",
  )

/** The current catalog id for a stored reference, whether it is current or merged away. */
fun resolveExerciseId(id: String): String = MERGED_EXERCISE_IDS[id] ?: id

/**
 * Adds merged ids as keys pointing to the current id's value. Use for id-keyed lookups so a future
 * merged entry is handled in every path that reads stored references.
 */
fun <T> Map<String, T>.withMergedIds(): Map<String, T> =
  this +
    MERGED_EXERCISE_IDS.filterValues { it !in this }
      .mapValues { (_, current) ->
        // Probe only: the check of the current id is negated.
        @Suppress("UNCHECKED_CAST")
        this[current] as T
      }
