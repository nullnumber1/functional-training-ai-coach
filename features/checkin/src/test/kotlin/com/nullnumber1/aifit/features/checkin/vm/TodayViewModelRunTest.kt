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
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
  fun `a repeated start tap keeps one options read and one sheet`() =
    runTest(dispatcher) {
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(generator = generator)
      observe(viewModel)

      viewModel.openRunSheet()
      viewModel.openRunSheet()
      advanceUntilIdle()

      assertEquals(1, generator.optionsCalls)
      assertNotNull((viewModel.state.value as TodayUiState.Ready).runPlaces)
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

      assertEquals(1, workouts.sessions.size)
      val (plan, placeId) = workouts.sessions.single()
      assertTrue(plan.isRunSession())
      assertEquals("treadmill_run", plan.blocks.single().items.single().exerciseId)
      assertNull(plan.blocks.single().timer.timeCapSec)
      assertEquals(HOME, placeId)
      assertTrue(workouts.started.isEmpty())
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
      assertTrue(draft.failed)
      assertFalse(draft.noPlace)
      assertNull(draft.selectedId)
      viewModel.startRun()
      advanceUntilIdle()
      assertTrue(workouts.sessions.isEmpty())

      generator.optionsFailure = null
      generator.options = CheckinOptions(places = candidatePlaces)
      viewModel.retryLoad()
      advanceUntilIdle()

      val retry = (viewModel.state.value as TodayUiState.Ready).runPlaces!!
      assertFalse(retry.failed)
      assertEquals(PARK, retry.selectedId)
    }

  @Test
  fun `a failed run save keeps the sheet with a retry message`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts().apply { failSessions = true }
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)

      viewModel.openRunSheet()
      advanceUntilIdle()
      viewModel.startRun()
      advanceUntilIdle()

      assertTrue((viewModel.state.value as TodayUiState.Ready).runPlaces!!.saveFailed)
      assertTrue(workouts.sessions.isEmpty())
    }

  @Test
  fun `a run refused because another workout started closes the sheet`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts().apply { failSessions = true }
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)
      viewModel.openRunSheet()
      advanceUntilIdle()

      workouts.next.value = record(PARK, WorkoutStatus.InProgress)
      viewModel.startRun()
      advanceUntilIdle()

      val ready = viewModel.state.value as TodayUiState.Ready
      assertNull(ready.runPlaces)
      assertFalse(ready.runAvailable)
      viewModel.events.test { expectNoEvents() }
    }

  @Test
  fun `a retry clears the stale run save error while the new save is in flight`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts().apply { failSessions = true }
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)

      viewModel.openRunSheet()
      advanceUntilIdle()
      viewModel.startRun()
      advanceUntilIdle()
      assertTrue((viewModel.state.value as TodayUiState.Ready).runPlaces!!.saveFailed)

      workouts.failSessions = false
      workouts.deferSessions = true
      viewModel.startRun()
      advanceUntilIdle()

      assertFalse((viewModel.state.value as TodayUiState.Ready).runPlaces!!.saveFailed)
      workouts.releaseDeferred()

      advanceUntilIdle()
      assertNull((viewModel.state.value as TodayUiState.Ready).runPlaces)
      assertEquals(1, workouts.sessions.size)
      viewModel.events.test {
        assertEquals(TodayEvent.OpenRun(CREATED_ID), awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a dismissed run sheet reopens without the stale save error`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts().apply { failSessions = true }
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)

      viewModel.openRunSheet()
      advanceUntilIdle()
      viewModel.startRun()
      advanceUntilIdle()
      assertTrue((viewModel.state.value as TodayUiState.Ready).runPlaces!!.saveFailed)

      viewModel.closeRunSheet()
      advanceUntilIdle()
      assertNull((viewModel.state.value as TodayUiState.Ready).runPlaces)

      workouts.failSessions = false
      viewModel.openRunSheet()
      advanceUntilIdle()

      assertFalse((viewModel.state.value as TodayUiState.Ready).runPlaces!!.saveFailed)
      assertEquals(0, workouts.sessions.size)
    }

  @Test
  fun `a run is not offered while another workout is in progress`() =
    runTest(dispatcher) {
      val workouts =
        RunWorkouts().apply {
          next.value = record("park", WorkoutStatus.InProgress)
        }
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)
      advanceUntilIdle()

      assertFalse((viewModel.state.value as TodayUiState.Ready).runAvailable)
      viewModel.openRunSheet()
      advanceUntilIdle()

      assertNull((viewModel.state.value as TodayUiState.Ready).runPlaces)
      assertTrue(workouts.sessions.isEmpty())
    }

  @Test
  fun `a dismissed sheet starts nothing and reopens with the same place`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts()
      val generator =
        FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces.take(2)) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)
      viewModel.openRunSheet()
      advanceUntilIdle()
      val first = (viewModel.state.value as TodayUiState.Ready).runPlaces

      viewModel.closeRunSheet()
      viewModel.openRunSheet()
      advanceUntilIdle()

      assertEquals(listOf(PARK), first?.places?.map(Place::id))
      assertEquals(first, (viewModel.state.value as TodayUiState.Ready).runPlaces)
      assertTrue(workouts.sessions.isEmpty())
    }

  @Test
  fun `a recreated Today has no open sheet and starts nothing`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts()
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val killed = viewModel(workouts, generator)
      observe(killed)
      killed.openRunSheet()
      advanceUntilIdle()

      val restored = viewModel(workouts, generator)
      observe(restored)
      advanceUntilIdle()

      assertNull((restored.state.value as TodayUiState.Ready).runPlaces)
      assertTrue(workouts.sessions.isEmpty())
    }

  @Test
  fun `two taps on start create one run`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts().apply { deferSessions = true }
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)
      viewModel.openRunSheet()
      advanceUntilIdle()

      viewModel.startRun()
      advanceUntilIdle()
      viewModel.startRun()
      advanceUntilIdle()
      workouts.releaseDeferred()
      advanceUntilIdle()

      assertEquals(1, workouts.sessions.size)
    }

  @Test
  fun `after a place is deleted the sheet offers the remaining one and start uses it`() =
    runTest(dispatcher) {
      val workouts = RunWorkouts()
      val generator = FakeGenerator().apply { options = CheckinOptions(places = candidatePlaces) }
      val viewModel = viewModel(workouts, generator)
      observe(viewModel)
      viewModel.openRunSheet()
      advanceUntilIdle()
      viewModel.closeRunSheet()

      generator.options = CheckinOptions(places = candidatePlaces.filterNot { it.id == PARK })
      viewModel.openRunSheet()
      advanceUntilIdle()
      val draft = (viewModel.state.value as TodayUiState.Ready).runPlaces
      viewModel.startRun()
      advanceUntilIdle()

      assertEquals(listOf(HOME), draft?.places?.map(Place::id))
      assertEquals(HOME, workouts.sessions.single().second)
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
      feedback = if (status == WorkoutStatus.Completed) Feedback(5, "good", emptyMap()) else null,
      completedAt =
        if (status == WorkoutStatus.Completed) Instant.parse("2026-12-06T10:40:00Z") else null,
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

/** Records the run insert; `createGenerated` and `start` keep throwing from the base fake. */
private class RunWorkouts : WorkoutRepository by FakeWorkouts() {
  val sessions = mutableListOf<Pair<WorkoutPlan, String>>()
  val started = mutableListOf<String>()
  val next = MutableStateFlow<WorkoutRecord?>(null)
  var failSessions = false
  var deferSessions = false
  private val gates = mutableListOf<CompletableDeferred<Unit>>()

  override fun observeNext(): Flow<WorkoutRecord?> = next

  override suspend fun createRunSession(plan: WorkoutPlan, placeId: String, at: Instant): String {
    if (failSessions) error("synthetic write failure")
    if (deferSessions) {
      val gate = CompletableDeferred<Unit>()
      gates += gate
      gate.await()
    }
    sessions += plan to placeId
    return "created-run"
  }

  fun releaseDeferred() {
    gates.forEach { it.complete(Unit) }
    gates.clear()
  }

  override suspend fun start(id: String) {
    started += id
  }
}
