package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.catalog.localizedNames
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.resolveExerciseId
import kotlinx.coroutines.flow.first

/**
 * Exercises the picker offers, named in the app language. English keeps the catalog order; another
 * language is sorted by the name the row shows.
 */
internal suspend fun CatalogRepository.pickerOptions(): List<ExerciseOption> {
  val language = language()
  val exercises = observeAll().first()
  val (names, englishNames) = localizedNames(exercises, texts(language))
  val options = exercises.map {
    ExerciseOption(
      id = it.id.value,
      name = names.getValue(it.id.value),
      pattern = it.pattern,
      nameEnglish = englishNames.getValue(it.id.value),
    )
  }
  return if (language == TextLanguage.EN) options else options.sortedBy { it.name.lowercase() }
}

/**
 * Shown name and pattern of a stored exercise id. A merged id reads as the exercise that was kept;
 * an unknown id keeps the id and has no pattern.
 */
internal suspend fun CatalogRepository.exerciseInfo(id: String): Pair<String, MovementPattern?> {
  val exercises = observeAll().first()
  val current = resolveExerciseId(id)
  val exercise = exercises.firstOrNull { it.id.value == current } ?: return id to null
  val (names) = localizedNames(listOf(exercise), texts(language()))
  return names.getValue(current) to exercise.pattern
}
