package com.nullnumber1.aifit.features.onboarding.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.startingInventory
import com.nullnumber1.aifit.features.onboarding.OnboardingEvent
import java.io.IOException
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** F17: onboarding edits the real stored places, without duplicating or overwriting them. */
class OnboardingPlacesSaveTest {

  private val dispatcher = StandardTestDispatcher()

  private fun run(block: suspend kotlinx.coroutines.test.TestScope.() -> Unit) =
    runTest(dispatcher) {
      Dispatchers.setMain(dispatcher)
      try {
        block()
      } finally {
        Dispatchers.resetMain()
      }
    }

  @Test
  fun `stored profile shows the gym as is and finish does not rewrite it`() = run {
    val seeded = Place(DEFAULT_PLACE_ID, "Gym", PlaceType.Gym, startingInventory(PlaceType.Gym))
    val places = PreviewPlaces(initial = listOf(seeded))
    val viewModel = createViewModel(PreviewDeps(Profile("synthetic seed", 2)), places)
    advanceUntilIdle()

    assertEquals(seeded, viewModel.state.value.form.places.single().asPlace())

    viewModel.finish()
    advanceUntilIdle()

    assertEquals(0, places.upserts)
    assertEquals(0, places.deletes)
    assertEquals(listOf(seeded), places.stored.value)
  }

  @Test
  fun `stored gym keeps its custom item and renamed place on finish`() = run {
    val custom = EquipmentRef.Custom("outdoor-leg-press")
    val stored =
      Place(
        id = DEFAULT_PLACE_ID,
        name = "My gym",
        type = PlaceType.Gym,
        inventory = startingInventory(PlaceType.Gym) + (custom to EquipmentStatus.Available),
      )
    val places = PreviewPlaces(initial = listOf(stored))
    val viewModel = createViewModel(PreviewDeps(Profile("synthetic seed", 2)), places)
    advanceUntilIdle()

    val draft = viewModel.state.value.form.places.single()
    assertEquals("My gym", draft.name)
    assertEquals(EquipmentStatus.Available, draft.inventory[custom])

    viewModel.finish()
    advanceUntilIdle()

    assertEquals(0, places.upserts)
    assertEquals("My gym", places.stored.value.single().name)
    assertEquals(EquipmentStatus.Available, places.stored.value.single().inventory[custom])
  }

  @Test
  fun `removed stored place is deleted and a new home place is persisted`() = run {
    val stored = Place(DEFAULT_PLACE_ID, "Gym", PlaceType.Gym, startingInventory(PlaceType.Gym))
    val places = PreviewPlaces(initial = listOf(stored))
    val deps = PreviewDeps(Profile("synthetic seed", 2))
    val viewModel = createViewModel(deps, places)
    advanceUntilIdle()

    viewModel.onEvent(OnboardingEvent.RemovePlace(stored.id))
    viewModel.onEvent(OnboardingEvent.AddPlace)
    val id = viewModel.state.value.form.places.single().id
    viewModel.onEvent(OnboardingEvent.PlaceName(id, "Home gym"))
    viewModel.onEvent(OnboardingEvent.PlaceTypeChanged(id, PlaceType.Home))
    viewModel.onEvent(
      OnboardingEvent.PlaceEquipmentAdded(id, EquipmentRef.BuiltIn(Equipment.Kettlebell)),
    )
    viewModel.finish()
    advanceUntilIdle()

    assertEquals(1, places.deletes)
    val saved = places.stored.value.single()
    assertEquals("Home gym", saved.name)
    assertEquals(PlaceType.Home, saved.type)
    assertEquals(
      EquipmentStatus.Unverified,
      saved.inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
    )
    assertTrue(deps.completed)
    viewModel.events.test {
      assertEquals(OnboardingNavigation.Done, awaitItem())
      cancelAndIgnoreRemainingEvents()
    }
  }

  @Test
  fun `fresh install hides the seeded gym and removes it when a home place is added`() = run {
    val seeded = Place(DEFAULT_PLACE_ID, "Gym", PlaceType.Gym, startingInventory(PlaceType.Gym))
    val places = PreviewPlaces(initial = listOf(seeded))
    val viewModel = createViewModel(PreviewDeps(), places)
    advanceUntilIdle()

    assertTrue(viewModel.state.value.form.places.isEmpty())

    viewModel.onEvent(OnboardingEvent.Frequency(2))
    viewModel.onEvent(OnboardingEvent.AddPlace)
    val id = viewModel.state.value.form.places.single().id
    viewModel.onEvent(OnboardingEvent.PlaceName(id, "Apartment"))
    viewModel.onEvent(OnboardingEvent.PlaceTypeChanged(id, PlaceType.Home))
    viewModel.onEvent(
      OnboardingEvent.PlaceEquipmentAdded(id, EquipmentRef.BuiltIn(Equipment.Kettlebell)),
    )
    viewModel.finish()
    advanceUntilIdle()

    assertEquals(1, places.deletes)
    val saved = places.stored.value.single()
    assertEquals("Apartment", saved.name)
    assertEquals(PlaceType.Home, saved.type)
    assertEquals(
      EquipmentStatus.Unverified,
      saved.inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
    )
  }

  @Test
  fun `a retry after a late failure writes only the place edited in between`() = run {
    val seeded = Place(DEFAULT_PLACE_ID, "Gym", PlaceType.Gym, startingInventory(PlaceType.Gym))
    val places = PreviewPlaces(initial = listOf(seeded))
    val deps = PreviewDeps()
    val settings = FailingOnceSettings(deps)
    val viewModel = createViewModel(deps, places, settings = settings)
    advanceUntilIdle()
    viewModel.onEvent(OnboardingEvent.Frequency(2))
    listOf("Apartment", "Garage").forEach { name ->
      viewModel.onEvent(OnboardingEvent.AddPlace)
      val id = viewModel.state.value.form.places.last().id
      viewModel.onEvent(OnboardingEvent.PlaceName(id, name))
    }

    viewModel.finish()
    advanceUntilIdle()
    assertTrue(viewModel.state.value.saveError)
    assertEquals(2, places.upserts)
    assertEquals(1, places.deletes)

    val garage = viewModel.state.value.form.places.last().id
    viewModel.onEvent(OnboardingEvent.PlaceName(garage, "Basement"))
    viewModel.finish()
    advanceUntilIdle()

    assertTrue(deps.completed)
    assertEquals(3, places.upserts)
    assertEquals(1, places.deletes)
    assertEquals(listOf("Apartment", "Basement"), places.stored.value.map { it.name })
  }

  @Test
  fun `a failed pool read sets load error and retry recovers`() = run {
    val pool = PreviewPool().apply { failCustom = true }
    val viewModel = createViewModel(PreviewDeps(), PreviewPlaces(), pool)
    advanceUntilIdle()

    assertTrue(viewModel.state.value.loadError)

    pool.failCustom = false
    viewModel.retryLoad()
    advanceUntilIdle()

    assertEquals(false, viewModel.state.value.loadError)
    assertEquals(false, viewModel.state.value.loading)
  }

  @Test
  fun `a double tap on add custom writes only the first pool item`() = run {
    val pool = PreviewPool()
    val viewModel = createViewModel(PreviewDeps(), PreviewPlaces(), pool)
    advanceUntilIdle()
    viewModel.onEvent(OnboardingEvent.AddPlace)
    val id = viewModel.state.value.form.places.single().id

    viewModel.addCustomEquipment(id, "first item")
    viewModel.addCustomEquipment(id, "second item")
    advanceUntilIdle()

    val state = viewModel.state.value
    val refs = state.form.places.single().inventory.keys.filterIsInstance<EquipmentRef.Custom>()
    assertEquals(1, refs.size)
    assertEquals(EquipmentStatus.Unverified, state.form.places.single().inventory[refs.single()])
    assertEquals(1, state.pool.count { it.ref is EquipmentRef.Custom })
    assertEquals("first item", pool.nameOf(refs.single()))
  }

  @Test
  fun `a failed custom add reports the save error and leaves the inventory unchanged`() = run {
    val pool = PreviewPool().apply { failAdd = true }
    val viewModel = createViewModel(PreviewDeps(), PreviewPlaces(), pool)
    advanceUntilIdle()
    viewModel.onEvent(OnboardingEvent.AddPlace)
    val id = viewModel.state.value.form.places.single().id
    val before = viewModel.state.value.form.places.single().inventory

    viewModel.addCustomEquipment(id, "outdoor leg press")
    advanceUntilIdle()

    assertTrue(viewModel.state.value.saveError)
    assertEquals(before, viewModel.state.value.form.places.single().inventory)
    assertEquals(0, viewModel.state.value.pool.count { it.ref is EquipmentRef.Custom })
  }

  @Test
  fun `new gym starts from F2 items and a type change keeps the user edits`() = run {
    val viewModel = createViewModel(PreviewDeps(), PreviewPlaces())
    advanceUntilIdle()

    viewModel.onEvent(OnboardingEvent.AddPlace)
    val gym = viewModel.state.value.form.places.single()
    assertEquals(
      EquipmentStatus.Available,
      gym.inventory[EquipmentRef.BuiltIn(Equipment.Barbell)],
    )
    assertEquals(
      EquipmentStatus.Unverified,
      gym.inventory[EquipmentRef.BuiltIn(Equipment.Rings)],
    )
    assertNull(gym.inventory[EquipmentRef.BuiltIn(Equipment.RunningRoute)])

    viewModel.onEvent(OnboardingEvent.PlaceName(gym.id, "Apartment"))
    viewModel.onEvent(OnboardingEvent.PlaceTypeChanged(gym.id, PlaceType.Outdoors))
    val outdoors = viewModel.state.value.form.places.single()
    assertEquals(true, outdoors.weatherMatters)
    assertEquals(emptyMap(), outdoors.inventory)

    viewModel.onEvent(OnboardingEvent.PlaceWeatherChanged(gym.id, false))
    viewModel.onEvent(
      OnboardingEvent.PlaceEquipmentAdded(gym.id, EquipmentRef.BuiltIn(Equipment.Kettlebell)),
    )
    viewModel.onEvent(OnboardingEvent.PlaceTypeChanged(gym.id, PlaceType.Gym))
    val edited = viewModel.state.value.form.places.single()
    assertEquals(false, edited.weatherMatters)
    assertEquals(
      EquipmentStatus.Unverified,
      edited.inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
    )
  }

  private fun createViewModel(
    deps: PreviewDeps,
    places: PreviewPlaces,
    pool: PreviewPool = PreviewPool(),
    settings: SettingsRepository = deps,
  ) =
    OnboardingViewModel(
      defaultSeed = "synthetic default seed",
      profile = deps,
      places = places,
      settings = settings,
      checker = PreviewAi(),
      clients = PreviewAi(),
      equipmentPool = pool,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
    )
}

/** Settings whose first completion write fails: the last step of Finish, after the places. */
private class FailingOnceSettings(private val deps: PreviewDeps) : SettingsRepository by deps {
  private var failed = false

  override suspend fun setOnboardingCompleted() {
    if (!failed) {
      failed = true
      throw IOException("synthetic settings failure")
    }
    deps.setOnboardingCompleted()
  }
}
