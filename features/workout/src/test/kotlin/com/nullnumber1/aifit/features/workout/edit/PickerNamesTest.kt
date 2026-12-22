package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

/** Names and order of the picker, and the lookup behind the item editor (#625). */
class PickerNamesTest {
  @Test
  fun `another language sorts by the shown name and ignores case`() = runTest {
    val options = catalog(TextLanguage.RU).pickerOptions()

    // The exercise without a translation is sorted by its stored name.
    assertEquals(
      listOf("Owner drill", "бег на дорожке", "Выпады", "Присед"),
      options.map { it.name },
    )
    assertEquals(
      listOf("Owner drill", "Treadmill run", "Lunge", "Back squat"),
      options.map { it.nameEnglish },
    )
  }

  @Test
  fun `English keeps the order of the catalog`() = runTest {
    val options = catalog(TextLanguage.EN).pickerOptions()

    assertEquals(
      listOf("Back squat", "Lunge", "Owner drill", "Treadmill run"),
      options.map { it.name },
    )
    assertEquals(options.map { it.name }, options.map { it.nameEnglish })
  }

  @Test
  fun `a merged id has the name and the pattern of the kept exercise`() = runTest {
    assertEquals(
      "бег на дорожке" to MovementPattern.Locomotion,
      catalog(TextLanguage.RU).exerciseInfo("Running_Treadmill"),
    )
  }

  @Test
  fun `an unknown id keeps the id and has no pattern`() = runTest {
    assertEquals("removed" to null, catalog(TextLanguage.RU).exerciseInfo("removed"))
  }

  private fun catalog(language: TextLanguage): CatalogRepository =
    object : CatalogRepository by PreviewVmFixtures.catalog {
      override fun observeAll(): Flow<List<Exercise>> = flowOf(exercises)

      override suspend fun all(): List<Exercise> = exercises

      override fun language(): TextLanguage = language

      override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> =
        exercises.associate { exercise ->
          val local = russian[exercise.id.value].takeIf { language == TextLanguage.RU }
          exercise.id.value to
            ExerciseText(local.orEmpty(), exercise.name, emptyList(), TextLanguage.EN)
        }
    }

  private val exercises =
    listOf(
      Exercise(ExerciseId("squat"), "Back squat", MovementPattern.Squat, emptyList()),
      Exercise(ExerciseId("lunge"), "Lunge", MovementPattern.Squat, emptyList()),
      Exercise(ExerciseId("custom_drill"), "Owner drill", MovementPattern.Core, emptyList()),
      Exercise(
        ExerciseId("treadmill_run"),
        "Treadmill run",
        MovementPattern.Locomotion,
        emptyList(),
      ),
    )

  private val russian =
    mapOf("squat" to "Присед", "lunge" to "Выпады", "treadmill_run" to "бег на дорожке")
}
