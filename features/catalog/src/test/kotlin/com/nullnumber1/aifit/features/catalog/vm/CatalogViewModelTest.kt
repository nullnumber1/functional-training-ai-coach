package com.nullnumber1.aifit.features.catalog.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.catalog.CatalogRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.catalog.list.CatalogUiState
import com.nullnumber1.aifit.features.catalog.list.SuggestionUi
import com.nullnumber1.aifit.features.catalog.list.key
import java.io.IOException
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CatalogViewModelTest {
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
    catalog: CatalogRepository = FakeCatalog(),
    equipment: FakeEquipment = FakeEquipment(),
    workouts: FakeWorkouts = FakeWorkouts(),
    confirmer: FakeConfirmer = FakeConfirmer(),
  ) = CatalogViewModel(catalog, equipment, workouts, confirmer)

  /** Fails on every read until [recover] switches the fake back to synthetic exercises. */
  private class FailingCatalog(
    private val delegate: FakeCatalog = FakeCatalog(),
  ) : CatalogRepository by delegate {
    private var fail = true

    fun recover() {
      fail = false
    }

    override fun observeAll(): Flow<List<Exercise>> =
      if (fail) flow { throw IOException("synthetic read failure") } else delegate.observeAll()
  }

  /** A cancelled read is not a user-facing error and must leave the state untouched. */
  private class CancellingCatalog : CatalogRepository by FakeCatalog() {
    override fun observeAll(): Flow<List<Exercise>> = flow {
      throw CancellationException("synthetic cancellation")
    }
  }

  @Test
  fun `filters narrow rows but keep counts and availability`() =
    runTest(dispatcher) {
      viewModel().state.test {
        assertEquals(CatalogUiState.Loading, awaitItem())
        advanceUntilIdle()
        val all = expectMostRecentItem() as CatalogUiState.Content
        assertEquals(
          listOf("squat", "goblet_squat", "ring_dip", "custom_bear_crawl"),
          all.rows.map { it.id },
        )
        assertEquals(listOf(true, true, false, true), all.rows.map { it.available })
        assertEquals(listOf("custom_bear_crawl"), all.rows.filter { it.custom }.map { it.id })
        assertEquals(2, all.patternCounts[MovementPattern.Squat])
        assertEquals(1, all.equipmentCounts[Equipment.Rings])
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `query, chips and clear all go through the ViewModel`() =
    runTest(dispatcher) {
      val vm = viewModel()
      vm.state.test {
        assertEquals(CatalogUiState.Loading, awaitItem())
        advanceUntilIdle()
        vm.onQuery("squat")
        advanceUntilIdle()
        assertEquals(
          listOf("squat", "goblet_squat"),
          (expectMostRecentItem() as CatalogUiState.Content).rows.map { it.id },
        )
        vm.onTogglePattern(MovementPattern.Squat)
        advanceUntilIdle()
        assertEquals(2, (expectMostRecentItem() as CatalogUiState.Content).rows.size)
        vm.onToggleEquipment(Equipment.Dumbbell)
        advanceUntilIdle()
        assertEquals(
          listOf("goblet_squat"),
          (expectMostRecentItem() as CatalogUiState.Content).rows.map { it.id },
        )
        vm.clearFilters()
        advanceUntilIdle()
        assertEquals(4, (expectMostRecentItem() as CatalogUiState.Content).rows.size)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `inventory changes availability without removing rows`() =
    runTest(dispatcher) {
      val equipment = FakeEquipment()
      val vm = viewModel(equipment = equipment)
      vm.state.test {
        assertEquals(CatalogUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(
          listOf(true, true, false, true),
          (expectMostRecentItem() as CatalogUiState.Content).rows.map { it.available },
        )
        equipment.setStatus(Equipment.Barbell, EquipmentStatus.Missing)
        advanceUntilIdle()
        val updated = expectMostRecentItem() as CatalogUiState.Content
        assertEquals(4, updated.rows.size)
        assertEquals(listOf(false, true, false, true), updated.rows.map { it.available })
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `proposals come only from the next editable workout`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(listOf(generated(status = WorkoutStatus.InProgress)))
      val vm = viewModel(workouts = workouts)
      vm.state.test {
        assertEquals(CatalogUiState.Loading, awaitItem())
        advanceUntilIdle()
        val suggestion = (expectMostRecentItem() as CatalogUiState.Content).suggestions.single()
        assertEquals(
          SuggestionUi(
            "next-1",
            0,
            0,
            "Bird dog",
            MovementPattern.Core,
            listOf(Equipment.Bodyweight),
            "Opposite arm and leg reach.",
          ),
          suggestion,
        )
        workouts.publish(emptyList())
        advanceUntilIdle()
        assertTrue((expectMostRecentItem() as CatalogUiState.Content).suggestions.isEmpty())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `confirm holds the key and clears it on success`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val confirmer = FakeConfirmer(gate = gate)
      val vm = viewModel(workouts = FakeWorkouts(listOf(generated())), confirmer = confirmer)
      vm.state.test {
        assertEquals(CatalogUiState.Loading, awaitItem())
        advanceUntilIdle()
        val suggestion = (expectMostRecentItem() as CatalogUiState.Content).suggestions.single()
        vm.confirm(suggestion)
        advanceUntilIdle()
        assertEquals(
          setOf(suggestion.key()),
          (expectMostRecentItem() as CatalogUiState.Content).confirming,
        )
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue((expectMostRecentItem() as CatalogUiState.Content).confirming.isEmpty())
        assertEquals(listOf(Triple("next-1", 0, 0)), confirmer.calls)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `failure emits a snackbar signal, opens navigate and clears the key`() =
    runTest(dispatcher) {
      val vm =
        viewModel(
          workouts = FakeWorkouts(listOf(generated())),
          confirmer = FakeConfirmer(failure = IllegalStateException("synthetic failure")),
        )
      vm.state.test {
        assertEquals(CatalogUiState.Loading, awaitItem())
        advanceUntilIdle()
        val suggestion = (expectMostRecentItem() as CatalogUiState.Content).suggestions.single()
        val signals = mutableListOf<CatalogEvent>()
        val observer = launch { vm.events.collect { signals += it } }
        vm.confirm(suggestion)
        advanceUntilIdle()
        vm.openExercise("squat")
        advanceUntilIdle()
        assertEquals(
          listOf<CatalogEvent>(CatalogEvent.ConfirmFailed, CatalogEvent.Open("squat")),
          signals,
        )
        assertTrue((expectMostRecentItem() as CatalogUiState.Content).confirming.isEmpty())
        observer.cancel()
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a failed read reaches Error and retry reloads the catalog`() =
    runTest(dispatcher) {
      val catalog = FailingCatalog()
      val vm = viewModel(catalog = catalog)
      vm.state.test {
        assertEquals(CatalogUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(CatalogUiState.Error, expectMostRecentItem())
        catalog.recover()
        vm.retry()
        advanceUntilIdle()
        assertEquals(4, (expectMostRecentItem() as CatalogUiState.Content).rows.size)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `cancellation from a repository flow is not reported as Error`() =
    runTest(dispatcher) {
      val vm = viewModel(catalog = CancellingCatalog())
      vm.state.test {
        assertEquals(CatalogUiState.Loading, awaitItem())
        advanceUntilIdle()
        expectNoEvents()
        assertEquals(CatalogUiState.Loading, vm.state.value)
        cancelAndIgnoreRemainingEvents()
      }
    }
}
