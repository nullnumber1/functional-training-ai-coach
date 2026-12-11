package com.nullnumber1.aifit.features.checkin.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.model.history.isRunSession
import com.nullnumber1.aifit.core.model.supportsRunning
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Run sessions start from Today without generation (F18). */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelRunTest {
  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `only places with a route or treadmill are offered and the first one is preselected`() =
    runTest(dispatcher) {
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(generator = generator)
      observe(viewModel)

      viewModel.openRunSheet()
      advanceUntilIdle()

      val draft = (viewModel.state.value as TodayUiState.Ready).runPlaces!!
      assertEquals(listOf(PARK, HOME), draft.places.map(Place::id))
      assertEquals(PARK, draft.selectedId)
      assertEquals(0, generator.calls.size)
      assertTrue(candidatePlaces.first().supportsRunning().not())
    }

  @Test
  fun `the checkin default is preselected when it supports running`() =
    runTest(dispatcher) {
      val generator =
        FakeGenerator().apply {
          options =
            CheckinOptions(
              places = candidatePlaces,
              workouts = listOf(record(HOME, WorkoutStatus.Completed)),
            )
        }
      val viewModel = viewModel(generator = generator)
      observe(viewModel)

      viewModel.openRunSheet()
      advanceUntilIdle()

      assertEquals(HOME, (viewModel.state.value as TodayUiState.Ready).runPlaces!!.selectedId)
    }

  @Test
  fun `starting a run saves a one block session with its place without generating`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts()
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)

      viewModel.openRunSheet()
      advanceUntilIdle()
      viewModel.selectRunPlace(HOME)
      viewModel.startRun()
      advanceUntilIdle()

      assertEquals(1, workouts.created.size)
      val (plan, placeId) = workouts.created.single()
      assertTrue(plan.isRunSession())
      assertEquals("treadmill_run", plan.blocks.single().items.single().exerciseId)
      assertEquals(HOME, placeId)
      assertEquals(listOf(CREATED_ID), workouts.started)
      assertEquals(0, generator.calls.size)
      assertNull((viewModel.state.value as TodayUiState.Ready).runPlaces)
      viewModel.events.test {
        assertEquals(TodayEvent.OpenRun(CREATED_ID), awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a failed options read leaves an empty sheet with no confirm`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts()
      val generator = FakeGenerator().apply { optionsFailure = Exception("synthetic read failure") }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)

      viewModel.openRunSheet()
      advanceUntilIdle()

      val draft = (viewModel.state.value as TodayUiState.Ready).runPlaces!!
      assertTrue(draft.noPlace)
      assertNull(draft.selectedId)
      viewModel.startRun()
      advanceUntilIdle()
      assertTrue(workouts.created.isEmpty())
    }

  private fun TestScope.observe(viewModel: TodayViewModel) {
    backgroundScope.launch { viewModel.state.collect {} }
  }

  private fun viewModel(
    workouts: RunWorkouts = RunWorkouts(),
    generator: FakeGenerator,
  ) =
    TodayViewModel(
      workouts = workouts,
      settings = FakeSettings(),
      generator = generator,
      clock = FixedClock(Instant.parse("2026-12-06T12:00:00Z")),
      zone = ZoneId.of("UTC"),
    )

  private fun record(placeId: String, status: WorkoutStatus) =
    WorkoutRecord(
      id = "past-$placeId",
      createdAt = Instant.parse("2026-12-06T10:00:00Z"),
      status = status,
      checkin = Checkin(40, 3, emptyList(), null),
      plan = WorkoutPlan("past", "past", 40, emptyList()),
      promptVersion = 1,
      edits = emptyList(),
      setLogs = emptyList(),
      metconResults = emptyList(),
      feedback = Feedback(5, "good", emptyMap()),
      completedAt = Instant.parse("2026-12-06T10:40:00Z"),
      placeId = placeId,
    )

  private companion object {
    const val PARK = "park"
    const val HOME = "home"
    const val CREATED_ID = "created-run"

    val candidatePlaces =
      listOf(
        Place("gym", "Gym", PlaceType.Gym),
        Place(PARK, "Park", PlaceType.Outdoors).with(Equipment.RunningRoute),
        Place(HOME, "Home", PlaceType.Home).with(Equipment.Treadmill),
      )

    fun Place.with(equipment: Equipment): Place =
      copy(
        inventory = mapOf(EquipmentRef.BuiltIn(equipment) to EquipmentStatus.Available),
      )
  }
}

/** Records the writes a run start makes and returns a stable id. */
private class RunWorkouts : WorkoutRepository by FakeWorkouts() {
  val created = mutableListOf<Pair<WorkoutPlan, String?>>()
  val started = mutableListOf<String>()

  override suspend fun createGenerated(
    plan: WorkoutPlan,
    checkin: Checkin?,
    promptVersion: Int,
    at: Instant,
    placeId: String?,
  ): String {
    created += plan to placeId
    return "created-run"
  }

  override suspend fun start(id: String) {
    started += id
  }
}
