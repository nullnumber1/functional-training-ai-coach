package com.nullnumber1.aifit.core.data.catalog

import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MERGED_EXERCISE_IDS

/**
 * Display names for plan and history rows: the localized catalog name first, the English name as a
 * second line only when the two differ. An exercise without a translated name keeps its stored name
 * in both maps, so callers show no caption for it.
 */
fun localizedNames(
  exercises: List<Exercise>,
  texts: Map<String, ExerciseText>,
): Pair<Map<String, String>, Map<String, String>> {
  val names =
    exercises
      .associate {
        it.id.value to (texts[it.id.value]?.nameLocal?.ifEmpty { it.name } ?: it.name)
      }
      .withMergedIds()
  val englishNames =
    exercises
      .associate { it.id.value to (texts[it.id.value]?.nameEnglish ?: it.name) }
      .withMergedIds()
  return names to englishNames
}

/** Catalog names by id, including merged ids that older plans still reference. */
fun catalogNames(exercises: List<Exercise>): Map<String, String> =
  exercises.associate { it.id.value to it.name }.withMergedIds()

/** Old references keep resolving to the current name without appearing in the catalog list. */
private fun Map<String, String>.withMergedIds(): Map<String, String> =
  this + MERGED_EXERCISE_IDS.mapNotNull { (old, current) -> this[current]?.let { old to it } }
