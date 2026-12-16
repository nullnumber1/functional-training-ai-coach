package com.nullnumber1.aifit.core.data.catalog

import com.nullnumber1.aifit.core.catalog.exerciseText
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.withMergedIds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf

/** The single catalog of exercises: bundled assets plus owner-confirmed custom movements. */
interface CatalogRepository {
  /** All exercises, sorted by name ignoring case. */
  fun observeAll(): Flow<List<Exercise>>

  /** Same content as [observeAll], for one-shot reads. */
  suspend fun all(): List<Exercise>

  /** Only owner-confirmed movements, for export. */
  suspend fun custom(): List<Exercise>

  /** Adds a confirmed movement and returns its generated id. */
  suspend fun addCustom(newExercise: NewExercise): ExerciseId

  /**
   * Import: replaces every custom movement with [exercises]. Custom movements store one
   * instruction: further instructions of an imported exercise are not kept, nor are its
   * `primaryMuscles`.
   *
   * @throws IllegalArgumentException if ids repeat, lack the reserved `custom_` prefix or collide
   *   with bundled assets. The importer (F15) validates and normalizes the file before calling this
   *   method.
   */
  suspend fun replaceCustom(exercises: List<Exercise>)

  /** App language for catalog text, read at call time. */
  fun language(): TextLanguage = TextLanguage.EN

  /** Language changes over time; a source without a locale flow has one constant value. */
  fun observeLanguage(): Flow<TextLanguage> = flowOf(language())

  /** Text of one id in the requested language; the fallback is the English catalog. */
  suspend fun text(
    id: String,
    language: TextLanguage = language(),
  ): ExerciseText =
    exerciseText(all().firstOrNull { it.id.value == id }, null, emptyMap(), language)

  /** All ids with their resolved text, for list rows and search; one read of the catalog. */
  suspend fun texts(language: TextLanguage = language()): Map<String, ExerciseText> =
    all().associate { it.id.value to exerciseText(it, null, emptyMap(), language) }.withMergedIds()

  /**
   * One snapshot per language value. A null [language] follows [observeLanguage], so a language
   * change produces a new snapshot without a new subscription; an explicit language pins the text.
   */
  fun observeTexts(language: TextLanguage? = null): Flow<Map<String, ExerciseText>> =
    (if (language == null) observeLanguage() else flowOf(language)).flatMapLatest { selected ->
      flow { emit(texts(selected)) }
    }
}
