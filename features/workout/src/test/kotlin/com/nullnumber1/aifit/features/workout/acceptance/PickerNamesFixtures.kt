package com.nullnumber1.aifit.features.workout.acceptance

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.withMergedIds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** One catalog entry with both names; a null [russian] means that nobody translated it. */
internal enum class PickerExercise(
  val id: String,
  val english: String,
  val russian: String?,
  val pattern: MovementPattern,
) {
  BackSquat("back-squat", "Back squat", "Присед со штангой", MovementPattern.Squat),
  CatCow("cat_cow", "Cat cow", "Кошка и корова", MovementPattern.Mobility),
  OwnerDrill("custom_drill", "Owner drill", null, MovementPattern.Core),
  PullUp("pull-up", "Pull-up", "Подтягивание", MovementPattern.PullVertical),
  TreadmillRun("treadmill_run", "Treadmill run", "Бег на дорожке", MovementPattern.Locomotion),
  ZercherLunge("zercher-lunge", "Zercher lunge", "Выпады Зерхера", MovementPattern.Squat),
}

/** A dropped id that old plans still hold for [PickerExercise.TreadmillRun]. */
internal const val MERGED_TREADMILL_ID = "Running_Treadmill"

internal const val UNKNOWN_EXERCISE_ID = "synthetic_removed_exercise"

/** A catalog of both languages, sorted by the English name as the real one. */
internal class PickerCatalog(language: TextLanguage) : CatalogRepository {
  val appLanguage = MutableStateFlow(language)

  private val exercises =
    PickerExercise.entries.map { Exercise(ExerciseId(it.id), it.english, it.pattern, emptyList()) }

  override fun observeAll(): Flow<List<Exercise>> = flowOf(exercises)

  override suspend fun all(): List<Exercise> = exercises

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise) = error("not used by the picker")

  override suspend fun replaceCustom(exercises: List<Exercise>) = error("not used by the picker")

  override fun language(): TextLanguage = appLanguage.value

  override fun observeLanguage(): Flow<TextLanguage> = appLanguage

  override suspend fun text(id: String, language: TextLanguage): ExerciseText =
    checkNotNull(texts(language)[id]) { "no text of $id" }

  override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> =
    PickerExercise.entries
      .associate { exercise ->
        val local = exercise.russian.takeIf { language == TextLanguage.RU }
        exercise.id to
          ExerciseText(
            nameLocal = local.orEmpty(),
            nameEnglish = exercise.english,
            steps = emptyList(),
            stepsLanguage = TextLanguage.EN,
          )
      }
      .withMergedIds()
}

/** The plan with the first exercise of [block] replaced by [exerciseId]. */
internal fun WorkoutPlan.withExercise(block: Int, exerciseId: String): WorkoutPlan =
  copy(
    blocks =
      blocks.mapIndexed { index, value ->
        if (index != block) value
        else value.copy(items = listOf(value.items[0].copy(exerciseId = exerciseId)))
      },
  )
