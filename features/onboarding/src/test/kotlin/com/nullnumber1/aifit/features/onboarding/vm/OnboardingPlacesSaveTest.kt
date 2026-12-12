package com.nullnumber1.aifit.features.onboarding.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_NAME
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.onboarding.OnboardingEvent
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** F17: existing inventory becomes one Gym place; finishing persists the places once. */
class OnboardingPlacesSaveTest {

  private val dispatcher = StandardTestDispatcher()

  @Test
  fun `existing inventory loads as the Gym place and finish persists it`() =
    runTest(dispatcher) {
      Dispatchers.setMain(dispatcher)
      try {
        val inventory = mapOf(Equipment.Barbell to EquipmentStatus.Available)
        val deps = PreviewDeps(Profile("synthetic seed", 2))
        val equipment = PreviewEquipment(inventory)
        val places = PreviewPlaces()
        val viewModel = createViewModel(deps, equipment, places)
        advanceUntilIdle()

        val loaded = viewModel.state.value.form.places.single()
        assertEquals(DEFAULT_PLACE_ID, loaded.id)
        assertEquals(DEFAULT_PLACE_NAME, loaded.name)
        assertEquals(PlaceType.Gym, loaded.type)
        assertEquals(
          EquipmentStatus.Available,
          loaded.inventory[EquipmentRef.BuiltIn(Equipment.Barbell)],
        )

        viewModel.finish()
        advanceUntilIdle()

        val saved = places.upserted.single()
        assertEquals(DEFAULT_PLACE_ID, saved.id)
        assertEquals(DEFAULT_PLACE_NAME, saved.name)
        assertEquals(PlaceType.Gym, saved.type)
        assertEquals(
          EquipmentStatus.Available,
          saved.inventory[EquipmentRef.BuiltIn(Equipment.Barbell)],
        )
        assertTrue(deps.completed)
        viewModel.events.test {
          assertEquals(
            com.nullnumber1.aifit.features.onboarding.vm.OnboardingNavigation.Done,
            awaitItem(),
          )
          cancelAndIgnoreRemainingEvents()
        }
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `finish persists every added place and marks onboarding complete`() =
    runTest(dispatcher) {
      Dispatchers.setMain(dispatcher)
      try {
        val deps = PreviewDeps()
        val places = PreviewPlaces()
        val viewModel = createViewModel(deps, PreviewEquipment(), places)
        advanceUntilIdle()

        viewModel.onEvent(OnboardingEvent.Frequency(2))
        viewModel.onEvent(OnboardingEvent.AddPlace)
        val id = viewModel.state.value.form.places.single().id
        viewModel.onEvent(OnboardingEvent.PlaceName(id, "Home gym"))
        viewModel.onEvent(OnboardingEvent.PlaceTypeChanged(id, PlaceType.Home))
        viewModel.onEvent(
          OnboardingEvent.PlaceEquipmentAdded(id, EquipmentRef.BuiltIn(Equipment.Kettlebell)),
        )
        viewModel.finish()
        advanceUntilIdle()

        val saved = places.upserted.single()
        assertEquals("Home gym", saved.name)
        assertEquals(PlaceType.Home, saved.type)
        assertEquals(
          EquipmentStatus.Unverified,
          saved.inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
        )
        assertTrue(deps.completed)
      } finally {
        Dispatchers.resetMain()
      }
    }

  private fun createViewModel(
    deps: PreviewDeps,
    equipment: PreviewEquipment,
    places: PlaceRepository,
  ) =
    OnboardingViewModel(
      defaultSeed = "synthetic default seed",
      profile = deps,
      equipment = equipment,
      places = places,
      settings = deps,
      checker = PreviewAi(),
      clients = PreviewAi(),
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
    )

  private class PreviewPlaces : PlaceRepository {
    val upserted = mutableListOf<Place>()
    private val stored = MutableStateFlow(emptyList<Place>())

    override fun observeAll(): Flow<List<Place>> = stored

    override suspend fun get(id: String): Place? = stored.value.firstOrNull { it.id == id }

    override suspend fun firstGym(): Place? = stored.value.firstOrNull { it.type == PlaceType.Gym }

    override suspend fun upsert(place: Place) {
      upserted += place
      stored.value = stored.value.filterNot { it.id == place.id } + place
    }

    override suspend fun delete(id: String) = Unit

    override suspend fun setItemStatus(
      placeId: String,
      ref: EquipmentRef,
      status: EquipmentStatus,
    ) = Unit

    override suspend fun addItem(
      placeId: String,
      ref: EquipmentRef,
      status: EquipmentStatus,
    ) = Unit

    override suspend fun removeItem(placeId: String, ref: EquipmentRef) = Unit
  }
}
