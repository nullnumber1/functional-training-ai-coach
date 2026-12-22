package com.nullnumber1.aifit.features.catalog.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.ExerciseLevel
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.Source
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TextMode
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.catalog.detail.ExerciseDetailUiState
import com.nullnumber1.aifit.features.catalog.detail.SessionFacts
import com.nullnumber1.aifit.features.catalog.detail.SetFact
import com.nullnumber1.aifit.features.catalog.detail.WeightPoint
import java.io.IOException
import java.time.LocalDate
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ExerciseDetailViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
  }

  private fun viewModel(
    records: List<WorkoutRecord>,
    id: String = "squat",
    workouts: WorkoutRepository = FakeWorkouts(records),
  ) = ExerciseDetailViewModel(id, FakeCatalog(), workouts, catalogZone)

  /** Every completed fixture is built from the same synthetic plan, so its title is identical. */
  private fun syntheticSession(date: LocalDate, sets: List<SetFact>) =
    SessionFacts(date = date, sets = sets, workoutTitle = "Synthetic session")

  /** Fails on every read until [recover] switches the fake back to synthetic records. */
  private class FailingWorkouts(
    private val delegate: FakeWorkouts = FakeWorkouts(),
  ) : WorkoutRepository by delegate {
    private var fail = true

    fun recover(records: List<WorkoutRecord>) {
      delegate.publish(records)
      fail = false
    }

    override fun observeAll(): Flow<List<WorkoutRecord>> =
      if (fail) flow { throw IOException("synthetic read failure") } else delegate.observeAll()
  }

  /** A cancelled read is not a user-facing error and must leave the state untouched. */
  private class CancellingWorkouts : WorkoutRepository by FakeWorkouts() {
    override fun observeAll(): Flow<List<WorkoutRecord>> = flow {
      throw CancellationException("synthetic cancellation")
    }
  }

  @Test
  fun `history maps top weight and sessions from set logs`() =
    runTest(dispatcher) {
      val records =
        listOf(
          completed(
            "w1",
            "2026-12-05T12:00:00Z",
            SetLog(0, 0, 0, 60.0, 5, null, true),
            SetLog(0, 0, 1, 60.0, 5, null, true),
            SetLog(0, 0, 2, 80.0, 2, null, false),
          ),
          completed("w2", "2026-12-12T12:00:00Z", SetLog(0, 0, 0, 65.0, 5, null, true)),
        )
      viewModel(records).state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals("Back squat", content.exercise.name)
        assertEquals(2, content.sessionCount)
        assertEquals(
          listOf(
            WeightPoint(LocalDate.of(2026, 12, 5), 60f),
            WeightPoint(LocalDate.of(2026, 12, 12), 65f),
          ),
          content.topKg,
        )
        assertEquals(
          listOf(
            syntheticSession(LocalDate.of(2026, 12, 12), listOf(SetFact(65.0, 5))),
            syntheticSession(
              LocalDate.of(2026, 12, 5),
              listOf(SetFact(60.0, 5), SetFact(60.0, 5)),
            ),
          ),
          content.lastSessions,
        )
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a session row carries the workout title from the record plan`() =
    runTest(dispatcher) {
      val base = completed("w1", "2026-12-13T12:00:00Z", SetLog(0, 0, 0, 60.0, 5, null, true))
      val record = base.copy(plan = base.plan.copy(title = "Inchworm day"))
      viewModel(listOf(record)).state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals("Inchworm day", content.lastSessions.single().workoutTitle)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a free run keeps its stored title in the state`() =
    runTest(dispatcher) {
      val vm =
        ExerciseDetailViewModel(
          OUTDOOR_RUN,
          runCatalog(),
          FakeWorkouts(listOf(runRecord("w1", day = 13))),
          catalogZone,
        )
      vm.state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals("Run", content.lastSessions.single().workoutTitle)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a merged id shows the done facts on the kept exercise detail`() =
    runTest(dispatcher) {
      val record =
        completed("old", "2026-12-05T12:00:00Z", SetLog(0, 0, 0, null, null, 600, true, 2_000.0))
      val merged =
        record.copy(
          plan =
            record.plan.copy(
              blocks =
                record.plan.blocks.map { block ->
                  block.copy(items = block.items.map { it.copy(exerciseId = "Running_Treadmill") })
                },
            ),
        )
      val catalog =
        FakeCatalog(
          listOf(
            Exercise(
              ExerciseId("treadmill_run"),
              "Treadmill Run",
              MovementPattern.Cardio,
              listOf(Equipment.Treadmill),
            ),
          ),
        )
      val vm =
        ExerciseDetailViewModel("treadmill_run", catalog, FakeWorkouts(listOf(merged)), catalogZone)

      vm.state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals(1, content.sessionCount)
        assertEquals(
          listOf(
            syntheticSession(
                LocalDate.of(2026, 12, 5),
                listOf(SetFact(kg = null, reps = null, timeSec = 600, distanceM = 2_000.0)),
              )
              // One finished run block: a run session under its old id too.
              .copy(isRunSession = true),
          ),
          content.lastSessions,
        )
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `sessions keep bodyweight reps in setIndex order and drop weight-only and undone logs`() =
    runTest(dispatcher) {
      val records =
        listOf(
          completed(
            "w1",
            "2026-12-05T12:00:00Z",
            SetLog(0, 0, 2, 62.5, 3, null, true),
            SetLog(0, 0, 0, 60.0, 5, null, true),
            SetLog(0, 0, 1, null, 8, null, true),
            SetLog(0, 0, 3, 70.0, 0, null, true),
            SetLog(0, 0, 4, 75.0, 4, null, false),
          ),
          completed("w2", "2026-12-12T12:00:00Z", SetLog(0, 0, 0, null, 10, null, true)),
        )
      viewModel(records).state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals(2, content.sessionCount)
        assertEquals(
          listOf(
            syntheticSession(LocalDate.of(2026, 12, 12), listOf(SetFact(kg = null, reps = 10))),
            syntheticSession(
              LocalDate.of(2026, 12, 5),
              listOf(SetFact(60.0, 5), SetFact(kg = null, reps = 8), SetFact(62.5, 3)),
            ),
          ),
          content.lastSessions,
        )
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `history maps bodyweight reps hold time and run distance into facts`() =
    runTest(dispatcher) {
      val records =
        listOf(
          completed(
            "pullup",
            "2026-12-03T12:00:00Z",
            SetLog(0, 0, 0, null, 8, null, true),
            SetLog(0, 0, 1, null, 10, null, true),
          ),
          completed("plank", "2026-12-08T12:00:00Z", SetLog(0, 0, 0, null, null, 60, true)),
          completed(
            "run",
            "2026-12-12T12:00:00Z",
            SetLog(0, 0, 0, null, null, 330, true, 1_000.0),
          ),
          completed(
            "weight_only",
            "2026-12-11T12:00:00Z",
            SetLog(0, 0, 0, 60.0, null, null, true),
          ),
        )
      viewModel(records).state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals(4, content.sessionCount)
        assertEquals(
          listOf(
            syntheticSession(
              LocalDate.of(2026, 12, 12),
              listOf(SetFact(kg = null, reps = null, timeSec = 330, distanceM = 1_000.0)),
            ),
            // Weight with no reps keeps the date but is not a fact.
            syntheticSession(LocalDate.of(2026, 12, 11), emptyList()),
            syntheticSession(
              LocalDate.of(2026, 12, 8),
              listOf(SetFact(kg = null, reps = null, timeSec = 60)),
            ),
            syntheticSession(
              LocalDate.of(2026, 12, 3),
              listOf(SetFact(kg = null, reps = 8), SetFact(kg = null, reps = 10)),
            ),
          ),
          content.lastSessions,
        )
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `an exercise without history has empty chart and sessions`() =
    runTest(dispatcher) {
      viewModel(emptyList()).state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals(emptyList<WeightPoint>(), content.topKg)
        assertEquals(emptyList<SessionFacts>(), content.lastSessions)
        assertEquals(0, content.sessionCount)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `an unknown id reaches NotFound`() =
    runTest(dispatcher) {
      viewModel(emptyList(), id = "missing").state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(ExerciseDetailUiState.NotFound, expectMostRecentItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `seven sessions are all counted but only five are shown`() =
    runTest(dispatcher) {
      val records =
        (1..7).map { day ->
          completed(
            "w$day",
            "2026-12-0${day}T12:00:00Z",
            SetLog(0, 0, 0, 60.0 + day, 5, null, true),
          )
        }
      viewModel(records).state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals(7, content.sessionCount)
        assertEquals(5, content.lastSessions.size)
        assertEquals(7, content.topKg.size)
        assertEquals(
          syntheticSession(LocalDate.of(2026, 12, 7), listOf(SetFact(67.0, 5))),
          content.lastSessions.first(),
        )
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `the catalog level reaches the detail state`() =
    runTest(dispatcher) {
      val catalog =
        FakeCatalog(
          listOf(
            Exercise(
              ExerciseId("squat"),
              "Back squat",
              MovementPattern.Squat,
              listOf(Equipment.Barbell),
              level = ExerciseLevel.Expert,
            ),
          ),
        )
      val vm = ExerciseDetailViewModel("squat", catalog, FakeWorkouts(emptyList()), catalogZone)
      vm.state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals(ExerciseLevel.Expert, content.exercise.level)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `localized text and source reach the detail state`() =
    runTest(dispatcher) {
      val catalog =
        object :
          CatalogRepository by FakeCatalog(
            listOf(
              Exercise(
                ExerciseId("squat"),
                "Back squat",
                MovementPattern.Squat,
                listOf(Equipment.Barbell),
                instructions = listOf("Squat down."),
              ),
            ),
          ) {
          override fun observeTexts(language: TextLanguage?) =
            flowOf(
              mapOf(
                "squat" to
                  ExerciseText(
                    nameLocal = "Присед",
                    nameEnglish = "Back squat",
                    steps = listOf("Шаг вниз."),
                    stepsLanguage = TextLanguage.RU,
                    source =
                      Source(
                        "Правила",
                        "https://example.invalid/fm",
                        "official",
                        TextMode.OFFICIAL,
                      ),
                  ),
              ),
            )
        }
      val vm = ExerciseDetailViewModel("squat", catalog, FakeWorkouts(emptyList()), catalogZone)

      vm.state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals("Присед", content.exercise.name)
        assertEquals("Back squat", content.exercise.nameEnglish)
        assertEquals(listOf("Шаг вниз."), content.exercise.instructions)
        assertEquals("Правила", content.exercise.source?.title)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `an exercise without a level stays null in the detail state`() =
    runTest(dispatcher) {
      viewModel(emptyList()).state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertNull(content.exercise.level)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a failed read reaches Error and retry reloads the card`() =
    runTest(dispatcher) {
      val workouts = FailingWorkouts()
      val vm = viewModel(emptyList(), workouts = workouts)
      vm.state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(ExerciseDetailUiState.Error, expectMostRecentItem())
        workouts.recover(
          listOf(completed("w1", "2026-12-05T12:00:00Z", SetLog(0, 0, 0, 60.0, 5, null, true))),
        )
        vm.retry()
        advanceUntilIdle()
        val content = expectMostRecentItem() as ExerciseDetailUiState.Content
        assertEquals("Back squat", content.exercise.name)
        assertEquals(1, content.sessionCount)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `cancellation from a repository flow is not reported as Error`() =
    runTest(dispatcher) {
      val vm = viewModel(emptyList(), workouts = CancellingWorkouts())
      vm.state.test {
        assertEquals(ExerciseDetailUiState.Loading, awaitItem())
        advanceUntilIdle()
        expectNoEvents()
        assertEquals(ExerciseDetailUiState.Loading, vm.state.value)
        cancelAndIgnoreRemainingEvents()
      }
    }
}
