package com.nullnumber1.aifit.features.onboarding.vm

import androidx.lifecycle.SavedStateHandle
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.features.onboarding.OnboardingEvent
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json

/** Process-death restoration of the Places form; kept apart from the VM interaction tests. */
class OnboardingViewModelSavedStateTest {

  private val dispatcher = StandardTestDispatcher()

  @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

  @AfterTest fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `form is restored from saved state after process death`() =
    runTest(dispatcher) {
      val handle =
        SavedStateHandle().apply {
          set(KEY_STEP, OnboardingStep.Coach.name)
          set(KEY_SEED, "entered seed")
          set(KEY_FREQUENCY, 2)
          set(
            KEY_PLACES,
            encodedPlaces(
              PlaceDraft(
                id = "home",
                name = "Apartment",
                type = PlaceType.Home,
                weatherMatters = false,
                inventory =
                  mapOf(EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified),
              ),
            ),
          )
          set(KEY_BASE_URL, "https://entered.invalid/v1")
          set(KEY_MODEL, "entered-model")
        }
      val stored = viewModel(PreviewDeps(Profile("stored seed", 3)), savedState = handle)
      advanceUntilIdle()

      val form = stored.state.value.form
      assertEquals(OnboardingStep.Coach, form.step)
      assertEquals("entered seed", form.seed)
      assertEquals(2, form.frequency)
      assertEquals("Apartment", form.places.single().name)
      assertEquals(PlaceType.Home, form.places.single().type)
      assertEquals(
        EquipmentStatus.Unverified,
        form.places.single().inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
      )
      assertEquals("https://entered.invalid/v1", form.baseUrl)
      assertEquals("entered-model", form.model)
      assertEquals("", form.apiKey)
    }

  @Test
  fun `a draft custom item keeps its ref and name after process death`() =
    runTest(dispatcher) {
      val ref = EquipmentRef.Custom("outdoor_leg_press")
      val handle =
        SavedStateHandle().apply {
          set(KEY_STEP, OnboardingStep.Places.name)
          set(
            KEY_PLACES,
            encodedPlaces(
              PlaceDraft(
                id = "home",
                name = "Apartment",
                type = PlaceType.Home,
                weatherMatters = false,
                inventory = mapOf(ref to EquipmentStatus.Unverified),
              ),
            ),
          )
        }
      val pool = PreviewPool(listOf(CustomEquipment(ref.id, "Outdoor leg press")))

      val restored = viewModel(pool = pool, savedState = handle)
      advanceUntilIdle()

      val draft = restored.state.value.form.places.single()
      assertEquals(EquipmentStatus.Unverified, draft.inventory[ref])
      assertEquals(
        "Outdoor leg press",
        restored.state.value.pool.first { it.ref == ref }.customName,
      )
    }

  @Test
  fun `a custom frequency survives process death`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle().apply { set(KEY_FREQUENCY, 5) }
      val restored = viewModel(PreviewDeps(Profile("stored seed", 3)), savedState = handle)
      advanceUntilIdle()

      assertEquals(5, restored.state.value.form.frequency)
    }

  @Test
  fun `a cleared frequency stays cleared after process death`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle().apply { set(KEY_FREQUENCY, null) }
      val restored = viewModel(PreviewDeps(Profile("stored seed", 3)), savedState = handle)
      advanceUntilIdle()

      assertEquals(null, restored.state.value.form.frequency)
    }

  @Test
  fun `the api key is never written to saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val viewModel = viewModel(savedState = handle)
      advanceUntilIdle()

      viewModel.onEvent(OnboardingEvent.BaseUrl("https://provider.invalid/v1"))
      viewModel.onEvent(OnboardingEvent.Model("model-1"))
      viewModel.onEvent(OnboardingEvent.ApiKey("synthetic-key"))

      assertEquals("synthetic-key", viewModel.state.value.form.apiKey)
      assertEquals(
        setOf(KEY_STEP, KEY_SEED, KEY_FREQUENCY, KEY_PLACES, KEY_BASE_URL, KEY_MODEL),
        handle.keys(),
      )
    }

  @Test
  fun `form survives a recreated view model with the same saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = viewModel(savedState = handle)
      advanceUntilIdle()
      first.onEvent(OnboardingEvent.Seed("typed seed"))
      first.onEvent(OnboardingEvent.Next)
      first.onEvent(OnboardingEvent.Frequency(3))
      first.onEvent(OnboardingEvent.AddPlace)
      val placeId = first.state.value.form.places.single().id
      first.onEvent(OnboardingEvent.PlaceName(placeId, "Apartment"))
      first.onEvent(OnboardingEvent.BaseUrl("https://provider.invalid/v1"))
      first.onEvent(OnboardingEvent.Model("model-1"))
      first.onEvent(OnboardingEvent.ApiKey("synthetic-key"))
      val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })

      val second = viewModel(savedState = restoredHandle)
      advanceUntilIdle()

      val form = second.state.value.form
      assertEquals(OnboardingStep.Frequency, form.step)
      assertEquals("typed seed", form.seed)
      assertEquals(3, form.frequency)
      assertEquals("Apartment", form.places.single().name)
      assertEquals("https://provider.invalid/v1", form.baseUrl)
      assertEquals("model-1", form.model)
      assertEquals("", form.apiKey)
    }

  @Test
  fun `an over long seed is cut before it reaches saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val viewModel = viewModel(savedState = handle)
      advanceUntilIdle()

      viewModel.onEvent(OnboardingEvent.Seed("x".repeat(2_001)))

      assertEquals(2_000, viewModel.state.value.form.seed.length)
      assertEquals(2_000, handle.get<String>(KEY_SEED)?.length)
    }

  @Test
  fun `an over long base url and model are cut before they reach saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val viewModel = viewModel(savedState = handle)
      advanceUntilIdle()

      viewModel.onEvent(OnboardingEvent.BaseUrl("https://provider.invalid/v1" + "x".repeat(2_000)))
      viewModel.onEvent(OnboardingEvent.Model("m".repeat(2_001)))

      assertEquals(2_000, viewModel.state.value.form.baseUrl.length)
      assertEquals(2_000, viewModel.state.value.form.model.length)
      assertEquals(2_000, handle.get<String>(KEY_BASE_URL)?.length)
      assertEquals(2_000, handle.get<String>(KEY_MODEL)?.length)
    }

  @Test
  fun `an inherited oversized base url and model are shrunk in saved state on restore`() =
    runTest(dispatcher) {
      val handle =
        SavedStateHandle().apply {
          set(KEY_BASE_URL, "u".repeat(2_001))
          set(KEY_MODEL, "m".repeat(2_001))
        }

      val viewModel = viewModel(savedState = handle)
      advanceUntilIdle()

      assertEquals(2_000, viewModel.state.value.form.baseUrl.length)
      assertEquals(2_000, viewModel.state.value.form.model.length)
      assertEquals(2_000, handle.get<String>(KEY_BASE_URL)?.length)
      assertEquals(2_000, handle.get<String>(KEY_MODEL)?.length)
    }

  private fun encodedPlaces(vararg places: PlaceDraft): ArrayList<String> =
    ArrayList(places.map { Json.encodeToString(it) })

  private fun TestScope.viewModel(
    deps: PreviewDeps = PreviewDeps(),
    places: PreviewPlaces = PreviewPlaces(),
    pool: PreviewPool = PreviewPool(),
    savedState: SavedStateHandle = SavedStateHandle(),
  ) =
    OnboardingViewModel(
      defaultSeed = "Synthetic seed from the onboarding module",
      profile = deps,
      places = places,
      settings = deps,
      checker = PreviewAi(),
      clients = PreviewAi(),
      equipmentPool = pool,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      savedState = savedState,
      appScope = this,
    )
}
