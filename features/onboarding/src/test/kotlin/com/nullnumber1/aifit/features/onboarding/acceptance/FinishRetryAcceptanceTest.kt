package com.nullnumber1.aifit.features.onboarding.acceptance

import androidx.lifecycle.SavedStateHandle
import app.cash.turbine.test
import com.nullnumber1.aifit.core.data.place.PlaceRepository
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.data.settings.SettingsRepository
import com.nullnumber1.aifit.core.model.DEFAULT_PLACE_ID
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.onboarding.OnboardingEvent
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingNavigation
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingViewModel
import com.nullnumber1.aifit.features.onboarding.vm.PreviewAi
import com.nullnumber1.aifit.features.onboarding.vm.PreviewDeps
import com.nullnumber1.aifit.features.onboarding.vm.PreviewPlaces
import java.io.IOException
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val API_KEY = "synthetic-key"

/** #623: Finish can be pressed again after a storage failure at any step of the save. */
class FinishRetryAcceptanceTest {
  private val dispatcher = StandardTestDispatcher()
  private val seeded = Place(DEFAULT_PLACE_ID, "Gym", PlaceType.Gym)

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `a second finish completes after the key failed once`() =
    runTest(dispatcher) {
      val env = Env(listOf(seeded))
      val viewModel = env.freshForm("Apartment")
      env.settings.failKey = true

      env.finish(viewModel)
      assertTrue(viewModel.state.value.saveError, "setup: the first save must fail")
      assertFalse(env.deps.completed)
      env.finish(viewModel)

      env.assertCompleted(viewModel, "Apartment")
      assertEquals(API_KEY, env.deps.key)
    }

  @Test
  fun `a second finish completes after the second place failed once`() =
    runTest(dispatcher) {
      val env = Env(listOf(seeded))
      val viewModel = env.freshForm("Apartment", "Park")
      env.places.failUpsertOf = "Park"

      env.finish(viewModel)
      assertTrue(viewModel.state.value.saveError, "setup: the first save must fail")
      env.finish(viewModel)

      env.assertCompleted(viewModel, "Apartment", "Park")
    }

  @Test
  fun `a second finish completes after the second of two removals failed once`() =
    runTest(dispatcher) {
      val home = Place("home", "Home", PlaceType.Home)
      val park = Place("park", "Park", PlaceType.OutdoorPark)
      val env = Env(listOf(home, park, seeded), Profile("synthetic seed", 2))
      val viewModel = env.viewModel()
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.RemovePlace(home.id))
      viewModel.onEvent(OnboardingEvent.RemovePlace(park.id))
      env.places.failDeleteAt = 2

      env.finish(viewModel)
      assertTrue(viewModel.state.value.saveError, "setup: the first save must fail")
      env.finish(viewModel)

      env.assertCompleted(viewModel, "Gym")
    }

  @Test
  fun `places edited and removed between the attempts are stored as in the final form`() =
    runTest(dispatcher) {
      val env = Env(listOf(seeded))
      val viewModel = env.freshForm("Apartment", "Park")
      val (apartment, park) = viewModel.state.value.form.places.map { it.id }
      env.settings.failKey = true

      env.finish(viewModel)
      assertTrue(viewModel.state.value.saveError, "setup: the first save must fail")
      viewModel.onEvent(OnboardingEvent.PlaceName(apartment, "Garage"))
      viewModel.onEvent(
        OnboardingEvent.PlaceEquipmentAdded(apartment, EquipmentRef.BuiltIn(Equipment.Kettlebell)),
      )
      viewModel.onEvent(OnboardingEvent.RemovePlace(park))
      env.finish(viewModel)

      env.assertCompleted(viewModel, "Garage")
      assertEquals(
        EquipmentStatus.Unverified,
        env.stored().single().inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
      )
    }

  @Test
  fun `a returning profile keeps its places after a failed attempt`() =
    runTest(dispatcher) {
      val custom = EquipmentRef.Custom("synthetic-leg-press")
      val gym =
        Place(
          id = DEFAULT_PLACE_ID,
          name = "My gym",
          type = PlaceType.Gym,
          inventory = mapOf(custom to EquipmentStatus.Available),
          location = GeoPoint(10.12, 20.34),
        )
      val park = Place("park", "Park", PlaceType.OutdoorPark, weatherMatters = true)
      val env = Env(listOf(gym, park), Profile("synthetic seed", 2))
      val viewModel = env.viewModel()
      advanceUntilIdle()
      viewModel.onEvent(OnboardingEvent.ApiKey(API_KEY))
      env.settings.failKey = true

      env.finish(viewModel)
      env.finish(viewModel)

      env.assertCompleted(viewModel, "My gym", "Park")
      assertEquals(setOf(gym, park), env.stored().toSet())
    }

  @Test
  fun `going back to the places step between the attempts does not block finish`() =
    runTest(dispatcher) {
      val env = Env(listOf(seeded))
      val viewModel = env.freshForm("Apartment")
      repeat(OnboardingStep.entries.size) { viewModel.onEvent(OnboardingEvent.Next) }
      env.settings.failKey = true

      env.finish(viewModel)
      viewModel.onEvent(OnboardingEvent.Back)
      assertEquals(OnboardingStep.Places, viewModel.state.value.form.step)
      viewModel.onEvent(OnboardingEvent.Next)
      env.finish(viewModel)

      env.assertCompleted(viewModel, "Apartment")
    }

  @Test
  fun `finish completes after the process died behind a failed attempt`() =
    runTest(dispatcher) {
      val env = Env(listOf(seeded))
      val handle = SavedStateHandle()
      val first = env.freshForm("Apartment", "Park", handle = handle)
      env.settings.failKey = true
      env.finish(first)
      assertTrue(first.state.value.saveError, "setup: the first save must fail")

      val restored = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
      val second = env.viewModel(restored)
      advanceUntilIdle()

      assertEquals(listOf("Apartment", "Park"), second.state.value.form.places.map { it.name })
      assertEquals("", second.state.value.form.apiKey)
      env.finish(second)
      env.assertCompleted(second, "Apartment", "Park")
      assertNull(env.deps.key)
    }

  @Test
  fun `two taps on finish run one save on the first attempt and on the retry`() =
    runTest(dispatcher) {
      val env = Env(listOf(seeded))
      val viewModel = env.freshForm("Apartment", "Park")
      env.settings.failKey = true

      viewModel.finish()
      viewModel.finish()
      advanceUntilIdle()
      assertEquals(1, env.deps.saves.size)
      assertEquals(listOf("Apartment", "Park"), env.places.written)

      viewModel.finish()
      viewModel.finish()
      advanceUntilIdle()

      assertEquals(2, env.deps.saves.size)
      env.assertCompleted(viewModel, "Apartment", "Park")
    }

  @Test
  fun `finish completes when the seeded place is already gone`() =
    runTest(dispatcher) {
      val env = Env(listOf(seeded))
      val viewModel = env.freshForm("Apartment")
      env.places.lose(DEFAULT_PLACE_ID)

      env.finish(viewModel)

      env.assertCompleted(viewModel, "Apartment")
    }

  /** One storage shared by every view model of a test, as after a process restart. */
  private class Env(stored: List<Place>, profile: Profile? = null) {
    val deps = PreviewDeps(profile)
    val settings = FailingSettings(deps)
    val places = StrictPlaces(PreviewPlaces(stored))

    fun stored(): List<Place> = places.store.stored.value

    fun viewModel(handle: SavedStateHandle = SavedStateHandle()) =
      OnboardingViewModel(
        defaultSeed = "synthetic default seed",
        profile = deps,
        places = places,
        settings = settings,
        checker = PreviewAi(),
        clients = PreviewAi(),
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedState = handle,
      )
  }

  /** A first run with every field filled and one home place for each of [names]. */
  private fun Env.freshForm(
    vararg names: String,
    handle: SavedStateHandle = SavedStateHandle(),
  ): OnboardingViewModel {
    val viewModel = viewModel(handle)
    dispatcher.scheduler.advanceUntilIdle()
    viewModel.onEvent(OnboardingEvent.Frequency(2))
    names.forEach { name ->
      viewModel.onEvent(OnboardingEvent.AddPlace)
      val id = viewModel.state.value.form.places.last().id
      viewModel.onEvent(OnboardingEvent.PlaceTypeChanged(id, PlaceType.Home))
      viewModel.onEvent(OnboardingEvent.PlaceName(id, name))
    }
    viewModel.onEvent(OnboardingEvent.ApiKey(API_KEY))
    return viewModel
  }

  private fun Env.finish(viewModel: OnboardingViewModel) {
    viewModel.finish()
    dispatcher.scheduler.advanceUntilIdle()
  }

  private suspend fun Env.assertCompleted(viewModel: OnboardingViewModel, vararg names: String) {
    assertFalse(viewModel.state.value.saveError, "finish still reports a save error")
    assertFalse(viewModel.state.value.form.saving)
    assertTrue(deps.completed, "onboarding is not completed")
    assertEquals(names.sorted(), stored().map { it.name }.sorted())
    viewModel.events.test {
      assertEquals(OnboardingNavigation.Done, awaitItem())
      expectNoEvents()
    }
  }
}

/** Settings whose next key write fails once. */
private class FailingSettings(private val deps: PreviewDeps) : SettingsRepository by deps {
  var failKey = false

  override suspend fun setApiKey(key: String) {
    if (failKey) {
      failKey = false
      throw IOException("synthetic keystore failure")
    }
    deps.setApiKey(key)
  }
}

/** The delete checks of the real store: an unknown place and the last place are rejected. */
private class StrictPlaces(val store: PreviewPlaces) : PlaceRepository by store {
  /** Names of the written places, in order. */
  val written = mutableListOf<String>()
  var failUpsertOf: String? = null

  /** Number of the delete call that fails once, counted from one; zero means no failure. */
  var failDeleteAt = 0
  private var deleteCalls = 0

  fun lose(id: String) {
    store.stored.value = store.stored.value.filterNot { it.id == id }
  }

  override suspend fun upsert(place: Place) {
    if (place.name == failUpsertOf) {
      failUpsertOf = null
      throw IOException("synthetic place failure")
    }
    written += place.name
    store.upsert(place)
  }

  override suspend fun delete(id: String) {
    deleteCalls++
    if (deleteCalls == failDeleteAt) throw IOException("synthetic delete failure")
    check(store.stored.value.size > 1) { "At least one place must remain" }
    check(store.stored.value.any { it.id == id }) { "Unknown place: $id" }
    store.delete(id)
  }
}
