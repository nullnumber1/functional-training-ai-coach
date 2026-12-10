package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseText

/**
 * Display names for plan rows: the localized catalog name first, the English name as a second line
 * only when the two differ. Kept out of the run ViewModel so both of its state flows use the same
 * rule without growing the class.
 */
internal fun localizedNames(
  exercises: List<Exercise>,
  texts: Map<String, ExerciseText>,
): Pair<Map<String, String>, Map<String, String>> {
  val names = exercises.associate {
    it.id.value to (texts[it.id.value]?.nameLocal?.ifEmpty { it.name } ?: it.name)
  }
  val englishNames = exercises.associate {
    it.id.value to (texts[it.id.value]?.nameEnglish ?: it.name)
  }
  return names to englishNames
}
