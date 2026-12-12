package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.data.geocoding.GeocodingOutcome
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState.Ready
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

/** F17: location entry, search, rounding, clearing and the denial and error states. */
class SettingsLocationViewModelTest {
  private val dispatcher = StandardTestDispatcher()

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `a search result is stored rounded and clearing removes the location`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val geocoder = FakeGeocoder()
      val vm = viewModel(places = places, geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
      advanceUntilIdle()
      val results = (vm.state.value as Ready).locationSearch as LocationSearchUi.Results
      assertEquals(listOf(berlinMatch), results.matches)
      assertEquals(listOf("Berlin"), geocoder.queries)

      vm.onEvent(SettingsEvent.PickLocation(results.matches.single()))
      advanceUntilIdle()
      assertEquals(GeoPoint(52.52, 13.41), (vm.state.value as Ready).placeDraft!!.location)
      assertEquals(GeoPoint(52.52, 13.41), places.get("gym")!!.location)

      vm.onEvent(SettingsEvent.ClearLocation)
      advanceUntilIdle()
      assertNull((vm.state.value as Ready).placeDraft!!.location)
      assertNull(places.get("gym")!!.location)
    }

  @Test
  fun `a denied permission explains itself and keeps the field empty`() =
    runTest(dispatcher) {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.LocationPermissionDenied)
      advanceUntilIdle()

      assertEquals(LocationSearchUi.Denied, (vm.state.value as Ready).locationSearch)
      assertNull((vm.state.value as Ready).placeDraft!!.location)
      assertNull(places.get("gym")!!.location)
    }

  @Test
  fun `a failed search shows an error and leaves the stored location alone`() =
    runTest(dispatcher) {
      val geocoder = FakeGeocoder(GeocodingOutcome.Failed)
      val vm = viewModel(geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
      advanceUntilIdle()
      assertEquals(LocationSearchUi.Error, (vm.state.value as Ready).locationSearch)
    }

  @Test
  fun `the current location is rounded before it reaches the draft`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationFound(GeoPoint(52.52001, 13.40499)))
      advanceUntilIdle()

      assertEquals(GeoPoint(52.52, 13.4), (vm.state.value as Ready).placeDraft!!.location)
    }

  @Test
  fun `saving a new place keeps its location`() =
    runTest(dispatcher) {
      val places = FakePlaces()
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.PlaceName("Park"))
      vm.onEvent(SettingsEvent.PickLocation(berlinMatch))
      vm.onEvent(SettingsEvent.SavePlace)
      advanceUntilIdle()

      assertEquals(
        GeoPoint(52.52, 13.41),
        places.observeAll().first().single { it.name == "Park" }.location,
      )
    }

  private fun viewModel(
    places: FakePlaces = FakePlaces(),
    geocoder: FakeGeocoder = FakeGeocoder(),
  ): SettingsViewModel {
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    return SettingsViewModel(
      deps,
      deps.profile,
      deps,
      deps.backup,
      ai,
      ai,
      SettingsPreviewDocumentIo(),
      Clock.System,
      ZoneId.of("UTC"),
      places = places,
      pool = FakePool(),
      carried = FakeCarried(),
      appScope = CoroutineScope(dispatcher),
      geocoder = geocoder,
    )
  }
}
