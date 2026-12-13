package com.nullnumber1.aifit.features.settings

import android.Manifest
import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.location.CurrentLocationResult
import com.nullnumber1.aifit.core.data.location.MAP_LOCATION_TIMEOUT_MS
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.map.FakeMapHostFactory
import com.nullnumber1.aifit.features.settings.map.MapCamera
import com.nullnumber1.aifit.features.settings.map.MapDefaults
import com.nullnumber1.aifit.features.settings.map.MapEditorTags
import com.nullnumber1.aifit.features.settings.map.MapLoadState
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetTags
import com.nullnumber1.aifit.features.settings.vm.FakeCarried
import com.nullnumber1.aifit.features.settings.vm.FakeCurrentLocation
import com.nullnumber1.aifit.features.settings.vm.FakeGeocoder
import com.nullnumber1.aifit.features.settings.vm.FakePlaces
import com.nullnumber1.aifit.features.settings.vm.FakePool
import com.nullnumber1.aifit.features.settings.vm.LocationSearchUi
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewAi
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDeps
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDocumentIo
import com.nullnumber1.aifit.features.settings.vm.SettingsRoute
import com.nullnumber1.aifit.features.settings.vm.SettingsSheet
import com.nullnumber1.aifit.features.settings.vm.SettingsViewModel
import com.nullnumber1.aifit.features.settings.vm.SettingsVmUiState
import java.time.ZoneId
import java.util.Locale
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** F17: the place editor uses a synthetic location provider and geocoder, never the network. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsLocationFlowTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
      .grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION)
  }

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `current location search pick and clear all edit the same place`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    compose.setContent {
      AppTheme {
        Surface {
          SettingsRoute(
            vm,
            currentLocation = FakeCurrentLocation(GeoPoint(52.52001, 13.40499)),
          )
        }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.USE_CURRENT).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.LOCATION_VALUE).assertIsDisplayed()
    compose.onNodeWithText("52.52° N, 13.40° E").assertIsDisplayed()

    compose.onNodeWithTag(PlaceSheetTags.LOCATION_SEARCH).performTextInput("Berlin")
    settle()
    compose.onNodeWithTag(PlaceSheetTags.locationResult("Berlin")).performClick()
    settle()
    compose.onNodeWithText("52.52° N, 13.41° E").assertIsDisplayed()

    compose.onNodeWithContentDescription("Clear location").performClick()
    settle()
    compose.onNodeWithText("Not set").assertIsDisplayed()
    compose.onNodeWithContentDescription("Clear location").assertIsNotDisplayed()
    assertNull(places.snapshot.single { it.id == "gym" }.location)
  }

  @Test
  fun `a missing current position keeps the saved place location`() {
    val stored = GeoPoint(52.52, 13.41)
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym, location = stored)))
    val vm = viewModel(places = places)
    compose.setContent {
      AppTheme {
        Surface { SettingsRoute(vm, currentLocation = FakeCurrentLocation(null)) }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithText("52.52° N, 13.41° E").assertIsDisplayed()
    compose.onNodeWithTag(PlaceSheetTags.USE_CURRENT).performClick()
    settle()

    compose
      .onNodeWithText("Could not get your location. Try again or pick on the map")
      .assertIsDisplayed()
    compose.onNodeWithText("52.52° N, 13.41° E").assertIsDisplayed()
    assertEquals(stored, places.snapshot.single { it.id == "gym" }.location)
  }

  @Test
  fun `the current location row shows progress and ignores a repeated tap`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    val gate = CompletableDeferred<Unit>()
    val fix =
      FakeCurrentLocation(
        CurrentLocationResult.Located(GeoPoint(52.52, 13.41)),
        gate,
      )
    compose.setContent {
      AppTheme { Surface { SettingsRoute(vm, currentLocation = fix) } }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.USE_CURRENT).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.CURRENT_LOCATION_PROGRESS).assertIsDisplayed()

    compose.onNodeWithTag(PlaceSheetTags.USE_CURRENT).performClick()
    settle()
    assertEquals(1, fix.calls)

    compose.runOnIdle { gate.complete(Unit) }
    settle()
    compose.onNodeWithTag(PlaceSheetTags.CURRENT_LOCATION_PROGRESS).assertDoesNotExist()
    compose.onNodeWithText("52.52° N, 13.41° E").assertIsDisplayed()
  }

  @Test
  fun `location off explains itself and turns on the system settings`() {
    val vm = viewModel(places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym))))
    val fix = FakeCurrentLocation(CurrentLocationResult.LocationOff)
    compose.setContent {
      AppTheme { Surface { SettingsRoute(vm, currentLocation = fix) } }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.USE_CURRENT).performClick()
    settle()
    compose.onNodeWithText("Location is off").assertIsDisplayed()
    compose.onNodeWithText("Turn on").assertIsDisplayed()

    compose.onNodeWithTag(PlaceSheetTags.TURN_ON_LOCATION).performClick()
    val started =
      shadowOf(ApplicationProvider.getApplicationContext<Application>()).nextStartedActivity
    assertEquals(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS, started?.action)
  }

  @Test
  fun `an unavailable fix can be retried from the explanation under the row`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    val fix = FakeCurrentLocation(CurrentLocationResult.Unavailable)
    compose.setContent {
      AppTheme { Surface { SettingsRoute(vm, currentLocation = fix) } }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.USE_CURRENT).performClick()
    settle()
    compose
      .onNodeWithText("Could not get your location. Try again or pick on the map")
      .assertIsDisplayed()

    fix.result = CurrentLocationResult.Located(GeoPoint(52.52, 13.41))
    compose.onNodeWithTag(PlaceSheetTags.RETRY_CURRENT_LOCATION).performClick()
    settle()
    compose.onNodeWithText("52.52° N, 13.41° E").assertIsDisplayed()
    assertEquals(GeoPoint(52.52, 13.41), places.snapshot.single { it.id == "gym" }.location)
  }

  @Test
  fun `map opens at the locale fallback and moves to a coarse fix before the first frame`() {
    val vm = viewModel(places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym))))
    val gate = CompletableDeferred<Unit>()
    val fix = FakeCurrentLocation(CurrentLocationResult.Located(GeoPoint(52.5, 13.4)), gate)
    val factory = FakeMapHostFactory(MapLoadState.Loading)
    compose.setContent {
      AppTheme {
        Surface { SettingsRoute(vm, currentLocation = fix, mapHostFactory = factory) }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.PICK_ON_MAP).performClick()
    settle()
    assertEquals(
      MapDefaults.camera(null, Locale.getDefault()).target,
      (vm.state.value as SettingsVmUiState.Ready).mapCamera?.target,
    )

    compose.runOnIdle { gate.complete(Unit) }
    settle()
    val camera = (vm.state.value as SettingsVmUiState.Ready).mapCamera
    assertEquals(GeoPoint(52.5, 13.4), camera?.target)
    assertEquals(MapDefaults.CURRENT_ZOOM, camera?.zoom)
    assertEquals(1, fix.calls)
    assertEquals(listOf(MAP_LOCATION_TIMEOUT_MS), fix.timeouts)
    assertEquals(
      listOf(GeoPoint(52.5, 13.4) to false),
      factory.hosts.single().cameraMoves.map { it.first.target to it.second },
    )
  }

  @Test
  fun `map opens at the stored point and set location stores the rounded target`() {
    val stored = GeoPoint(52.52001, 13.40499)
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym, location = stored)))
    val vm = viewModel(places = places)
    val factory = FakeMapHostFactory()
    compose.setContent {
      AppTheme {
        Surface {
          SettingsRoute(
            vm,
            currentLocation = FakeCurrentLocation(null),
            mapHostFactory = factory,
          )
        }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.PICK_ON_MAP).performClick()
    settle()

    val camera = (vm.state.value as SettingsVmUiState.Ready).mapCamera
    assertEquals(stored, camera?.target)
    assertEquals(MapDefaults.STREET_ZOOM, camera?.zoom ?: 0.0, 0.0)

    compose.onNodeWithTag(MapEditorTags.SET).performClick()
    settle()
    assertEquals(GeoPoint(52.52, 13.4), places.snapshot.single { it.id == "gym" }.location)
    assertEquals(null, (vm.state.value as SettingsVmUiState.Ready).mapCamera)
  }

  @Test
  fun `map without a stored point opens on the locale country and cancel changes nothing`() {
    val previous = Locale.getDefault()
    Locale.setDefault(Locale.US)
    try {
      val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
      val vm = viewModel(places = places)
      val factory = FakeMapHostFactory()
      compose.setContent {
        AppTheme {
          Surface {
            SettingsRoute(
              vm,
              currentLocation = FakeCurrentLocation(null),
              mapHostFactory = factory,
            )
          }
        }
      }
      settle()

      compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
      settle()
      compose.onNodeWithTag(PlaceSheetTags.PICK_ON_MAP).performClick()
      settle()

      val camera = (vm.state.value as SettingsVmUiState.Ready).mapCamera
      assertEquals(GeoPoint(39.0, -98.0), camera?.target)
      assertEquals(MapDefaults.COUNTRY_ZOOM, camera?.zoom ?: 0.0, 0.0)

      compose.onNodeWithTag(MapEditorTags.CANCEL).performClick()
      settle()
      assertEquals(null, places.snapshot.single { it.id == "gym" }.location)
      assertEquals(null, (vm.state.value as SettingsVmUiState.Ready).mapCamera)
      assertTrue(factory.hosts.single().destroyed)
    } finally {
      Locale.setDefault(previous)
    }
  }

  @Test
  fun `back from the map leaves the draft unchanged`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    compose.setContent {
      AppTheme {
        Surface {
          SettingsRoute(
            vm,
            currentLocation = FakeCurrentLocation(null),
            mapHostFactory = FakeMapHostFactory(),
          )
        }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.PICK_ON_MAP).performClick()
    settle()
    vm.onEvent(SettingsEvent.CloseMap)
    settle()
    assertEquals(null, places.snapshot.single { it.id == "gym" }.location)
    assertEquals(SettingsSheet.Place, (vm.state.value as SettingsVmUiState.Ready).sheet)
  }

  @Test
  fun `setting from the map cancels a search already in flight`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    compose.setContent {
      AppTheme {
        Surface {
          SettingsRoute(
            vm,
            currentLocation = FakeCurrentLocation(null),
            mapHostFactory = FakeMapHostFactory(),
          )
        }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.LOCATION_SEARCH).performTextInput("Berlin")
    compose.onNodeWithTag(PlaceSheetTags.PICK_ON_MAP).performClick()
    settle()
    compose.onNodeWithTag(MapEditorTags.SET).performClick()
    settle()

    val ready = vm.state.value as SettingsVmUiState.Ready
    assertEquals(LocationSearchUi.Idle, ready.locationSearch)
    assertEquals(
      com.nullnumber1.aifit.features.settings.map.MapDefaults.camera(null, Locale.getDefault())
        .target,
      places.snapshot.single { it.id == "gym" }.location,
    )
  }

  @Test
  fun `a panned camera survives editor recreation and is stored on set`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    val factory = FakeMapHostFactory()
    val showRoute = mutableStateOf(true)
    val panned = MapCamera(GeoPoint(52.55, 13.45), 16.0)
    compose.setContent {
      AppTheme {
        Surface {
          if (showRoute.value) {
            SettingsRoute(
              vm,
              currentLocation = FakeCurrentLocation(null),
              mapHostFactory = factory,
            )
          }
        }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.PICK_ON_MAP).performClick()
    settle()
    compose.runOnIdle { factory.hosts.single().pan(panned) }
    settle()

    assertEquals(panned, (vm.state.value as SettingsVmUiState.Ready).mapCamera)

    compose.runOnIdle { showRoute.value = false }
    settle()
    compose.runOnIdle { showRoute.value = true }
    settle()

    assertEquals(2, factory.hosts.size)
    assertEquals(true, factory.hosts.first().destroyed)
    assertEquals(panned, factory.hosts.last().camera.value)
    compose.onNodeWithTag(MapEditorTags.SET).performClick()
    settle()
    assertEquals(GeoPoint(52.55, 13.45), places.snapshot.single { it.id == "gym" }.location)
  }

  @Test
  fun `out of range coordinates are normalized before they are stored`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    compose.setContent {
      AppTheme {
        Surface { SettingsRoute(vm, currentLocation = FakeCurrentLocation(GeoPoint(100.0, 200.0))) }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.USE_CURRENT).performClick()
    settle()

    assertEquals(GeoPoint(90.0, -160.0), places.snapshot.single { it.id == "gym" }.location)
  }

  @Test
  fun `opening the map cancels a current location request already in flight`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    val gate = CompletableDeferred<Unit>()
    val fix = FakeCurrentLocation(GeoPoint(52.52, 13.41), gate)
    compose.setContent {
      AppTheme {
        Surface {
          SettingsRoute(
            vm,
            currentLocation = fix,
            mapHostFactory = FakeMapHostFactory(),
          )
        }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    vm.onEvent(SettingsEvent.CurrentLocation(fix))
    compose.onNodeWithTag(PlaceSheetTags.PICK_ON_MAP).performClick()
    gate.complete(Unit)
    settle()

    assertEquals(null, places.snapshot.single { it.id == "gym" }.location)
    assertEquals(LocationSearchUi.Idle, (vm.state.value as SettingsVmUiState.Ready).locationSearch)
    compose.onNodeWithTag(MapEditorTags.CANCEL).performClick()
    settle()
    assertEquals(null, places.snapshot.single { it.id == "gym" }.location)
  }

  @Test
  fun `closing the map dialog with cancel pauses stops and destroys the host`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    val factory = FakeMapHostFactory()
    compose.setContent {
      AppTheme {
        Surface {
          SettingsRoute(
            vm,
            currentLocation = FakeCurrentLocation(null),
            mapHostFactory = factory,
          )
        }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.PICK_ON_MAP).performClick()
    settle()

    compose.onNodeWithTag(MapEditorTags.CANCEL).performClick()
    settle()

    assertEquals(
      listOf("pause", "stop", "destroy"),
      factory.hosts.single().lifecycleEvents.takeLast(3),
    )
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }

  private fun viewModel(places: FakePlaces): SettingsViewModel {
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
      geocoder = FakeGeocoder(),
    )
  }
}
