package com.nullnumber1.aifit.features.history.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.model.TextLanguage
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

/** The detail card resolves exercise names from the same catalog texts as the run screen. */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryDetailLocalizedNamesTest {
  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `ru shows a translated catalog name with an English caption and keeps a proposed name`() =
    runTest(dispatcher) {
      val viewModel =
        viewModel(
          ExerciseText(
            "Приседание со штангой",
            "Back squat",
            emptyList(),
            TextLanguage.RU,
          ),
        )

      viewModel.state.test {
        assertEquals(HistoryDetailVmState.Loading, awaitItem())
        advanceUntilIdle()
        val items =
          (expectMostRecentItem() as HistoryDetailVmState.Content).blocks.flatMap { it.items }
        assertEquals(listOf("Приседание со штангой", "Burpee"), items.map { it.name })
        assertEquals(listOf("Back squat", null), items.map { it.nameEnglish })
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `en shows the English catalog name without a caption`() =
    runTest(dispatcher) {
      val viewModel = viewModel(ExerciseText("", "Back squat", emptyList(), TextLanguage.EN))

      viewModel.state.test {
        assertEquals(HistoryDetailVmState.Loading, awaitItem())
        advanceUntilIdle()
        val items =
          (expectMostRecentItem() as HistoryDetailVmState.Content).blocks.flatMap { it.items }
        assertEquals(listOf("Back squat", "Burpee"), items.map { it.name })
        assertEquals(listOf<String?>(null, null), items.map { it.nameEnglish })
        cancelAndIgnoreRemainingEvents()
      }
    }

  private fun viewModel(text: ExerciseText): HistoryDetailViewModel {
    val exercises =
      listOf(
        Exercise(
          ExerciseId("squat"),
          "Back squat",
          MovementPattern.Squat,
          listOf(Equipment.Barbell),
        ),
      )
    val catalog = TextCatalog(exercises, mapOf("squat" to text))
    return HistoryDetailViewModel(
      completedWorkout.id,
      FakeWorkouts(listOf(completedWorkout)),
      catalog,
      historyZone,
    )
  }

  private class TextCatalog(
    private val exercises: List<Exercise>,
    private val texts: Map<String, ExerciseText>,
  ) : CatalogRepository {
    override fun observeAll(): Flow<List<Exercise>> = flowOf(exercises)

    override suspend fun all(): List<Exercise> = exercises

    override suspend fun custom(): List<Exercise> = emptyList()

    override suspend fun addCustom(newExercise: NewExercise): ExerciseId = ExerciseId("custom_test")

    override suspend fun replaceCustom(exercises: List<Exercise>) = Unit

    override fun observeTexts(language: TextLanguage?): Flow<Map<String, ExerciseText>> =
      flowOf(texts)
  }
}
