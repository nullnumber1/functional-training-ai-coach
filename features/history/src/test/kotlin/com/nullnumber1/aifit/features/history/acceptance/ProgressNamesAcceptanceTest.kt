package com.nullnumber1.aifit.features.history.acceptance

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.withMergedIds
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.HistoryView
import com.nullnumber1.aifit.features.history.vm.FakeWorkouts
import com.nullnumber1.aifit.features.history.vm.HistoryListViewModel
import com.nullnumber1.aifit.features.history.vm.HistoryRoute
import com.nullnumber1.aifit.features.history.vm.ProgressViewModel
import com.nullnumber1.aifit.features.history.vm.ProgressVmState
import com.nullnumber1.aifit.features.history.vm.metconWorkout
import com.nullnumber1.aifit.features.history.vm.progressClock
import com.nullnumber1.aifit.features.history.vm.progressZone
import com.nullnumber1.aifit.features.history.vm.weightedWorkout
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val FIRST_DAY = "2026-11-30T12:00:00Z"
private const val SECOND_DAY = "2026-12-05T12:00:00Z"

/** Ids, English names and Russian names; an absent Russian name was never translated. */
private val names =
  listOf(
    Triple("squat", "Back squat", "Присед со штангой"),
    Triple("burpee", "Burpee", "Бёрпи"),
    Triple("treadmill_run", "Treadmill run", "Бег на дорожке"),
    Triple("custom_drill", "Owner drill", null),
  )

/** Acceptance tests of #625 on Progress. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class ProgressNamesAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val catalog = ProgressNamesCatalog()

  @Test
  fun `a lift has its Russian name`() {
    val progress = open(lifts("squat"))

    assertEquals(listOf("Присед со штангой"), progress.liftNames())
  }

  @Test
  fun `a timed block has Russian exercise names`() {
    val progress = open(timedBlocks())

    assertEquals(listOf("Бёрпи"), progress.blockNames())
  }

  @Test
  fun `the names in an open Progress follow the catalog language`() {
    catalog.appLanguage.value = TextLanguage.EN
    val progress = open(lifts("squat") + timedBlocks())
    assertEquals(listOf("Back squat"), progress.liftNames())
    assertEquals(listOf("Burpee"), progress.blockNames())

    compose.runOnIdle { catalog.appLanguage.value = TextLanguage.RU }

    assertEquals(listOf("Присед со штангой"), progress.liftNames())
    assertEquals(listOf("Бёрпи"), progress.blockNames())
  }

  @Test
  fun `a lift of an old merged exercise has the Russian name of the kept one`() {
    val progress = open(lifts("Running_Treadmill"))

    assertEquals(listOf("Бег на дорожке"), progress.liftNames())
  }

  @Test
  fun `a lift without a translation keeps its stored name`() {
    val progress = open(lifts("custom_drill"))

    assertEquals(listOf("Owner drill"), progress.liftNames())
  }

  @Test
  fun `a lift that left the catalog keeps the existing fallback`() {
    val progress = open(lifts("synthetic_removed_exercise"))

    // An empty name is the fallback: the screen fills in its own localized text.
    assertEquals(listOf(""), progress.liftNames())
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `the names in English stay as before`() {
    catalog.appLanguage.value = TextLanguage.EN
    val progress = open(lifts("squat") + timedBlocks())

    assertEquals(listOf("Back squat"), progress.liftNames())
    assertEquals(listOf("Burpee"), progress.blockNames())
  }

  private fun lifts(exerciseId: String): List<WorkoutRecord> =
    listOf(
      weightedWorkout("lift-1", FIRST_DAY, exerciseId, 80.0),
      weightedWorkout("lift-2", SECOND_DAY, exerciseId, 82.5),
    )

  private fun timedBlocks(): List<WorkoutRecord> =
    listOf(FIRST_DAY, SECOND_DAY).mapIndexed { index, day ->
      metconWorkout(
        "timed-$index",
        day,
        BlockFormat.ForTime,
        MetconResult(
          blockIndex = 0,
          rounds = null,
          extraReps = null,
          timeSec = 200 - index,
          cappedOut = false,
        ),
      )
    }

  private fun open(records: List<WorkoutRecord>): ProgressViewModel {
    val workouts: WorkoutRepository = FakeWorkouts(records)
    val viewModel = ProgressViewModel(workouts, catalog, progressClock, progressZone)
    val list = HistoryListViewModel(workouts, progressZone, progressClock)
    compose.setContent {
      AppTheme {
        Surface {
          HistoryRoute(
            viewModel = list,
            progressViewModel = viewModel,
            view = HistoryView.Progress,
            onViewChange = {},
            onOpen = {},
          )
        }
      }
    }
    return viewModel
  }

  private fun ProgressViewModel.liftNames(): List<String> = content().exercises.map { it.name }

  private fun ProgressViewModel.blockNames(): List<String> =
    content().metcons.flatMap { block -> block.exercises.map { it.name } }

  private fun ProgressViewModel.content(): ProgressVmState.Content {
    compose.waitForIdle()
    return assertIs<ProgressVmState.Content>(state.value)
  }
}

private class ProgressNamesCatalog : CatalogRepository {
  val appLanguage = MutableStateFlow(TextLanguage.RU)

  private val exercises = names.map { (id, english, _) ->
    Exercise(ExerciseId(id), english, MovementPattern.Squat, emptyList())
  }

  override fun observeAll(): Flow<List<Exercise>> = flowOf(exercises)

  override suspend fun all(): List<Exercise> = exercises

  override suspend fun custom(): List<Exercise> = emptyList()

  override suspend fun addCustom(newExercise: NewExercise) = error("not used by Progress")

  override suspend fun replaceCustom(exercises: List<Exercise>) = error("not used by Progress")

  override fun language(): TextLanguage = appLanguage.value

  override fun observeLanguage(): Flow<TextLanguage> = appLanguage

  override suspend fun texts(language: TextLanguage): Map<String, ExerciseText> =
    names
      .associate { (id, english, russian) ->
        val local = russian.takeIf { language == TextLanguage.RU }.orEmpty()
        id to ExerciseText(local, english, emptyList(), TextLanguage.EN)
      }
      .withMergedIds()
}
