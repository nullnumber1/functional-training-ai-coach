package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.ai.geocoding.GeocodingClient
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingOutcome
import com.nullnumber1.aifit.core.data.location.CurrentLocationResult
import com.nullnumber1.aifit.core.data.location.MAP_LOCATION_TIMEOUT_MS
import com.nullnumber1.aifit.core.data.settings.AppLocaleSource
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.features.settings.AppLocaleUi
import com.nullnumber1.aifit.features.settings.map.MapCamera
import com.nullnumber1.aifit.features.settings.map.MapDefaults
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState.Ready
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before

/** F17: location entry, search, rounding, clearing and the denial and error states. */
@OptIn(ExperimentalCoroutinesApi::class)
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
      assertEquals(listOf("Berlin" to "en"), geocoder.queries)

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
  fun `a denied permission explains itself and keeps the stored location`() =
    runTest(dispatcher) {
      val stored = GeoPoint(52.52, 13.41)
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym, location = stored)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.LocationPermissionDenied)
      advanceUntilIdle()

      assertEquals(LocationSearchUi.Denied, (vm.state.value as Ready).locationSearch)
      assertEquals(stored, (vm.state.value as Ready).placeDraft!!.location)
      assertEquals(stored, places.get("gym")!!.location)
    }

  @Test
  fun `a missing current position explains itself and keeps the stored location`() =
    runTest(dispatcher) {
      val stored = GeoPoint(52.52, 13.41)
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym, location = stored)))
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.CurrentLocation(FakeCurrentLocation(null)))
      advanceUntilIdle()

      assertEquals(LocationSearchUi.Unavailable, (vm.state.value as Ready).locationSearch)
      assertEquals(stored, (vm.state.value as Ready).placeDraft!!.location)
      assertEquals(stored, places.get("gym")!!.location)
    }

  @Test
  fun `a current location request shows progress and ignores a repeated tap`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val source =
        FakeCurrentLocation(
          CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
          gate,
        )
      val vm = viewModel()
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.CurrentLocation(source))
      dispatcher.scheduler.runCurrent()
      assertEquals(
        LocationSearchUi.CurrentLocationLoading,
        (vm.state.value as Ready).locationSearch,
      )

      vm.onEvent(SettingsEvent.CurrentLocation(source))
      dispatcher.scheduler.runCurrent()
      assertEquals(1, source.calls)

      gate.complete(Unit)
      advanceUntilIdle()
      assertEquals(GeoPoint(52.52, 13.41), (vm.state.value as Ready).placeDraft!!.location)
      assertEquals(LocationSearchUi.Idle, (vm.state.value as Ready).locationSearch)
    }

  @Test
  fun `location off denial and missing fix get their own explanations`() =
    runTest(dispatcher) {
      val outcomes =
        listOf(
          CurrentLocationResult.LocationOff to LocationSearchUi.LocationOff,
          CurrentLocationResult.PermissionDenied to LocationSearchUi.Denied,
          CurrentLocationResult.Unavailable to LocationSearchUi.Unavailable,
        )
      outcomes.forEach { (outcome, expected) ->
        val vm = viewModel()
        advanceUntilIdle()
        vm.onEvent(SettingsEvent.AddPlace)
        vm.onEvent(SettingsEvent.CurrentLocation(FakeCurrentLocation(outcome)))
        advanceUntilIdle()
        assertEquals(expected, (vm.state.value as Ready).locationSearch, "for $outcome")
      }
    }

  @Test
  fun `the map starts at the saved point then a current fix then the locale centroid`() =
    runTest(dispatcher) {
      val fix = FakeCurrentLocation(CurrentLocationResult.Located(GeoPoint(52.5, 13.4)))
      val stored = GeoPoint(40.0, -70.0)
      val vm =
        viewModel(
          places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym, location = stored))),
        )
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.OpenMap(fix))
      advanceUntilIdle()
      assertEquals(stored, (vm.state.value as Ready).mapCamera?.target)
      assertEquals(0, fix.calls)

      vm.onEvent(SettingsEvent.CloseMap)
      vm.onEvent(SettingsEvent.ClearLocation)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.OpenMap(fix))
      advanceUntilIdle()
      assertEquals(GeoPoint(52.5, 13.4), (vm.state.value as Ready).mapCamera?.target)
      assertEquals(MapDefaults.CURRENT_ZOOM, (vm.state.value as Ready).mapCamera?.zoom)
      assertEquals(listOf(MAP_LOCATION_TIMEOUT_MS), fix.timeouts)

      vm.onEvent(SettingsEvent.CloseMap)
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.OpenMap(null))
      advanceUntilIdle()
      assertEquals(
        MapDefaults.camera(null, Locale.getDefault()).target,
        (vm.state.value as Ready).mapCamera?.target,
      )
      assertEquals(
        MapDefaults.camera(null, Locale.getDefault()).zoom,
        (vm.state.value as Ready).mapCamera?.zoom,
      )
    }

  @Test
  fun `a regionless app locale opens the map at the device region`() =
    runTest(dispatcher) {
      val previous = Locale.getDefault()
      Locale.setDefault(Locale.forLanguageTag("ru"))
      try {
        val locales = FakeLocaleSource(device = listOf(Locale.forLanguageTag("en-US")))
        val vm = viewModel(appLocales = locales)
        advanceUntilIdle()

        vm.onEvent(SettingsEvent.Language(AppLocaleUi.Russian))
        advanceUntilIdle()
        vm.onEvent(SettingsEvent.AddPlace)
        vm.onEvent(SettingsEvent.OpenMap(null))
        advanceUntilIdle()

        val camera = (vm.state.value as Ready).mapCamera
        assertEquals(GeoPoint(39.0, -98.0), camera?.target)
        assertEquals(MapDefaults.COUNTRY_ZOOM, camera?.zoom)
      } finally {
        Locale.setDefault(previous)
      }
    }

  @Test
  fun `a late fix is followed once and a pan or close drops it`() =
    runTest(dispatcher) {
      val fix = FakeCurrentLocation(CurrentLocationResult.Located(GeoPoint(52.5, 13.4)))
      val vm = viewModel(places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym))))
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.OpenMap(fix))
      advanceUntilIdle()
      val target = MapCamera(GeoPoint(52.5, 13.4), MapDefaults.CURRENT_ZOOM)
      assertEquals(target, (vm.state.value as Ready).mapFollow)

      // The editor reached the fix: a re-created editor must keep the user's later pan.
      vm.onEvent(SettingsEvent.MapCameraMoved(target))
      advanceUntilIdle()
      assertEquals(null, (vm.state.value as Ready).mapFollow)

      vm.onEvent(SettingsEvent.CloseMap)
      vm.onEvent(SettingsEvent.OpenMap(fix))
      advanceUntilIdle()
      assertEquals(target, (vm.state.value as Ready).mapFollow)
      vm.onEvent(SettingsEvent.CloseMap)
      advanceUntilIdle()
      assertEquals(null, (vm.state.value as Ready).mapFollow)
    }

  @Test
  fun `a pan cancels the pending map fix and its late result is dropped`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val fix = FakeCurrentLocation(CurrentLocationResult.Located(GeoPoint(52.5, 13.4)), gate)
      val vm = viewModel(places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym))))
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.OpenMap(fix))
      advanceUntilIdle()
      val panned = MapCamera(GeoPoint(40.0, -70.0), MapDefaults.COUNTRY_ZOOM)

      vm.onEvent(SettingsEvent.MapCameraMoved(panned))
      gate.complete(Unit)
      advanceUntilIdle()

      assertEquals(panned, (vm.state.value as Ready).mapCamera)
      assertEquals(null, (vm.state.value as Ready).mapFollow)
    }

  @Test
  fun `the initial camera echo does not cancel the first map fix`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val fix = FakeCurrentLocation(CurrentLocationResult.Located(GeoPoint(52.5, 13.4)), gate)
      val vm = viewModel(places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym))))
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.OpenMap(fix))
      advanceUntilIdle()
      val echoed = (vm.state.value as Ready).mapCamera!!
      vm.onEvent(SettingsEvent.MapCameraMoved(echoed))
      gate.complete(Unit)
      advanceUntilIdle()

      val target = MapCamera(GeoPoint(52.5, 13.4), MapDefaults.CURRENT_ZOOM)
      assertEquals(target, (vm.state.value as Ready).mapCamera)
      assertEquals(target, (vm.state.value as Ready).mapFollow)
    }

  @Test
  fun `clearing the location cancels a running request and drops its late fix`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val fix = FakeCurrentLocation(GeoPoint(52.52, 13.41), gate)
      val vm = viewModel()
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.CurrentLocation(fix))
      dispatcher.scheduler.runCurrent()
      assertEquals(
        LocationSearchUi.CurrentLocationLoading,
        (vm.state.value as Ready).locationSearch,
      )

      vm.onEvent(SettingsEvent.ClearLocation)
      gate.complete(Unit)
      advanceUntilIdle()

      assertNull((vm.state.value as Ready).placeDraft!!.location)
      assertEquals(LocationSearchUi.Idle, (vm.state.value as Ready).locationSearch)
    }

  @Test
  fun `a new current location request works after clearing`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val first = FakeCurrentLocation(GeoPoint(52.52, 13.41), gate)
      val second = FakeCurrentLocation(GeoPoint(40.0, -70.0))
      val vm = viewModel()
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.CurrentLocation(first))
      dispatcher.scheduler.runCurrent()
      vm.onEvent(SettingsEvent.ClearLocation)
      gate.complete(Unit)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.CurrentLocation(second))
      advanceUntilIdle()

      assertEquals(GeoPoint(40.0, -70.0), (vm.state.value as Ready).placeDraft!!.location)
      assertEquals(LocationSearchUi.Idle, (vm.state.value as Ready).locationSearch)
    }

  @Test
  fun `a failed search shows an error and leaves the stored location alone`() =
    runTest(dispatcher) {
      val stored = GeoPoint(52.52, 13.41)
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym, location = stored)))
      val geocoder = FakeGeocoder(GeocodingOutcome.Failed)
      val vm = viewModel(places = places, geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("gym"))
      vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
      advanceUntilIdle()
      assertEquals(LocationSearchUi.Error, (vm.state.value as Ready).locationSearch)
      assertEquals(stored, places.get("gym")!!.location)

      vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
      advanceUntilIdle()
      assertEquals(2, geocoder.queries.size)
    }

  @Test
  fun `queries shorter than two characters never reach the geocoder`() =
    runTest(dispatcher) {
      val geocoder = FakeGeocoder()
      val vm = viewModel(geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationQuery("B"))
      advanceUntilIdle()

      assertEquals(emptyList(), geocoder.queries)
      assertEquals(LocationSearchUi.Idle, (vm.state.value as Ready).locationSearch)
    }

  @Test
  fun `the geocoder receives the UI language`() =
    runTest(dispatcher) {
      val locales = FakeLocaleSource()
      val geocoder = FakeGeocoder()
      val vm = viewModel(geocoder = geocoder, appLocales = locales)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.Language(AppLocaleUi.Russian))
      advanceUntilIdle()
      assertEquals(AppLocaleUi.Russian, (vm.state.value as Ready).content.appLocale)
      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationQuery("Берлин"))
      advanceUntilIdle()

      assertEquals(listOf("Берлин" to "ru"), geocoder.queries)
    }

  @Test
  fun `the geocoder follows the system locale when no app locale is selected`() =
    runTest(dispatcher) {
      val locales = FakeLocaleSource(listOf(Locale.forLanguageTag("ru")))
      val geocoder = FakeGeocoder()
      val vm = viewModel(geocoder = geocoder, appLocales = locales)
      advanceUntilIdle()
      assertEquals(AppLocaleUi.System, (vm.state.value as Ready).content.appLocale)

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationQuery("Берлин"))
      advanceUntilIdle()

      assertEquals(listOf("Берлин" to "ru"), geocoder.queries)
    }

  @Test
  fun `a late search response cannot write into a newly opened place`() =
    runTest(dispatcher) {
      val first = Place("first", "First", PlaceType.Gym)
      val second = Place("second", "Second", PlaceType.Home)
      val places = FakePlaces(listOf(first, second))
      val gate = CompletableDeferred<Unit>()
      val geocoder = FakeGeocoder().apply { this.gate = gate }
      val vm = viewModel(places = places, geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("first"))
      vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.OpenPlace("second"))
      gate.complete(Unit)
      advanceUntilIdle()

      assertNull(places.get("first")!!.location)
      assertNull(places.get("second")!!.location)
      assertEquals(LocationSearchUi.Idle, (vm.state.value as Ready).locationSearch)
    }

  @Test
  fun `a late fix cannot write into a newly opened place`() =
    runTest(dispatcher) {
      val first = Place("first", "First", PlaceType.Gym)
      val second = Place("second", "Second", PlaceType.Home)
      val places = FakePlaces(listOf(first, second))
      val gate = CompletableDeferred<Unit>()
      val vm = viewModel(places = places)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.OpenPlace("first"))
      vm.onEvent(
        SettingsEvent.CurrentLocation(
          FakeCurrentLocation(GeoPoint(52.52, 13.41), gate),
        ),
      )
      advanceUntilIdle()
      vm.onEvent(SettingsEvent.OpenPlace("second"))
      gate.complete(Unit)
      advanceUntilIdle()

      assertNull(places.get("first")!!.location)
      assertNull(places.get("second")!!.location)
      assertEquals(LocationSearchUi.Idle, (vm.state.value as Ready).locationSearch)
    }

  @Test
  fun `the current location is rounded before it reaches the draft`() =
    runTest(dispatcher) {
      val vm = viewModel()
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.CurrentLocation(FakeCurrentLocation(GeoPoint(52.52001, 13.40499))))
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

  @Test
  fun `quick consecutive queries send only the last one after the pause`() =
    runTest(dispatcher) {
      val geocoder = FakeGeocoder()
      val vm = viewModel(geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationQuery("Ber"))
      // The debounce is 400 ms: nothing is sent while the user is still typing.
      dispatcher.scheduler.advanceTimeBy(399)
      assertEquals(emptyList(), geocoder.queries)

      vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
      dispatcher.scheduler.advanceTimeBy(399)
      assertEquals(emptyList(), geocoder.queries)

      dispatcher.scheduler.advanceTimeBy(401)
      assertEquals(listOf("Berlin" to "en"), geocoder.queries)
    }

  @Test
  fun `submitting a search sends at virtual zero without waiting for the debounce`() =
    runTest(dispatcher) {
      val geocoder = FakeGeocoder()
      val vm = viewModel(geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
      dispatcher.scheduler.runCurrent()
      assertEquals(emptyList(), geocoder.queries)
      assertEquals(0, dispatcher.scheduler.currentTime)

      vm.onEvent(SettingsEvent.SubmitLocationSearch)
      dispatcher.scheduler.runCurrent()
      assertEquals(listOf("Berlin" to "en"), geocoder.queries)
      assertEquals(0, dispatcher.scheduler.currentTime)
    }

  @Test
  fun `a new query cancels the running request and drops its late result`() =
    runTest(dispatcher) {
      val geocoder = CancellableGeocoder()
      val vm = viewModel(geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationQuery("Ber"))
      dispatcher.scheduler.advanceTimeBy(401)
      geocoder.firstStarted.await()
      assertEquals(listOf("Ber"), geocoder.queries)

      vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
      dispatcher.scheduler.advanceTimeBy(401)
      dispatcher.scheduler.advanceUntilIdle()
      assertEquals(true, geocoder.firstCancelled.getCompleted())
      assertEquals(listOf("Ber", "Berlin"), geocoder.queries)
      val results = (vm.state.value as Ready).locationSearch as LocationSearchUi.Results
      assertEquals(listOf(berlinMatch), results.matches)
    }

  @Test
  fun `clearing the query cancels the running request`() =
    runTest(dispatcher) {
      val geocoder = CancellableGeocoder()
      val vm = viewModel(geocoder = geocoder)
      advanceUntilIdle()

      vm.onEvent(SettingsEvent.AddPlace)
      vm.onEvent(SettingsEvent.LocationQuery("Ber"))
      dispatcher.scheduler.advanceTimeBy(401)
      geocoder.firstStarted.await()
      assertEquals(listOf("Ber"), geocoder.queries)

      vm.onEvent(SettingsEvent.LocationQuery(""))
      dispatcher.scheduler.advanceUntilIdle()

      assertEquals(true, geocoder.firstCancelled.getCompleted())
      assertEquals(listOf("Ber"), geocoder.queries)
      assertEquals(LocationSearchUi.Idle, (vm.state.value as Ready).locationSearch)
    }

  @Test
  fun `leaving the location editor cancels the running request`() =
    runTest(dispatcher) {
      val first = Place("first", "First", PlaceType.Gym)
      val second = Place("second", "Second", PlaceType.Home)
      val places = FakePlaces(listOf(first, second))
      val exits = listOf<SettingsEvent>(SettingsEvent.Dismiss, SettingsEvent.OpenPlace("second"))
      exits.forEach { exit ->
        val geocoder = CancellableGeocoder()
        val vm = viewModel(places = places, geocoder = geocoder)
        advanceUntilIdle()

        vm.onEvent(SettingsEvent.OpenPlace("first"))
        vm.onEvent(SettingsEvent.LocationQuery("Ber"))
        dispatcher.scheduler.advanceTimeBy(401)
        geocoder.firstStarted.await()
        assertEquals(listOf("Ber"), geocoder.queries)

        vm.onEvent(exit)
        dispatcher.scheduler.advanceUntilIdle()

        assertEquals(true, geocoder.firstCancelled.getCompleted(), "after $exit")
        assertEquals(listOf("Ber"), geocoder.queries, "after $exit")
      }
    }

  @Test
  fun `clear current location and denial cancel a pending search`() =
    runTest(dispatcher) {
      val geocoder = FakeGeocoder()
      val cancellations =
        listOf<SettingsEvent>(
          SettingsEvent.ClearLocation,
          SettingsEvent.CurrentLocation(FakeCurrentLocation(null)),
          SettingsEvent.LocationPermissionDenied,
        )
      cancellations.forEach { cancellation ->
        val vm = viewModel(geocoder = geocoder)
        advanceUntilIdle()
        vm.onEvent(SettingsEvent.AddPlace)
        vm.onEvent(SettingsEvent.LocationQuery("Berlin"))
        vm.onEvent(cancellation)
        dispatcher.scheduler.advanceUntilIdle()
        assertEquals(emptyList(), geocoder.queries, "after $cancellation")
      }
    }

  /** The first search suspends cancellably: a new query must stop it before it can answer. */
  private class CancellableGeocoder : GeocodingClient {
    val queries = mutableListOf<String>()
    val firstStarted = CompletableDeferred<Unit>()
    /** Completed before the cancellation exception is rethrown, so a missing cancel is visible. */
    val firstCancelled = CompletableDeferred<Boolean>()

    override suspend fun search(query: String, language: String): GeocodingOutcome {
      queries += query
      if (queries.size == 1) {
        firstStarted.complete(Unit)
        try {
          awaitCancellation()
        } catch (cancellation: CancellationException) {
          firstCancelled.complete(true)
          throw cancellation
        }
      }
      return GeocodingOutcome.Found(listOf(berlinMatch))
    }
  }

  private fun viewModel(
    places: FakePlaces = FakePlaces(),
    geocoder: GeocodingClient = FakeGeocoder(),
    appLocales: AppLocaleSource = FakeLocaleSource(),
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
      appLocales = appLocales,
      places = places,
      pool = FakePool(),
      carried = FakeCarried(),
      appScope = CoroutineScope(dispatcher),
      geocoder = geocoder,
    )
  }

  private class FakeLocaleSource(private val device: List<Locale> = emptyList()) : AppLocaleSource {
    override val appLocales = MutableStateFlow<List<Locale>>(emptyList())
    override val resolvedLocales = MutableStateFlow(device)
    override val deviceLocales: List<Locale>
      get() = device

    override fun setAppLocales(locales: List<Locale>) {
      appLocales.value = locales
      resolvedLocales.value = locales.ifEmpty { device }
    }
  }
}
