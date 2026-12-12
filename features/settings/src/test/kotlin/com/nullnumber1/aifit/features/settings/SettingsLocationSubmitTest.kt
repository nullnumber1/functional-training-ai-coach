package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingClient
import com.nullnumber1.aifit.core.ai.geocoding.GeocodingOutcome
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetTags
import com.nullnumber1.aifit.features.settings.vm.FakeCarried
import com.nullnumber1.aifit.features.settings.vm.FakeGeocoder
import com.nullnumber1.aifit.features.settings.vm.FakePlaces
import com.nullnumber1.aifit.features.settings.vm.FakePool
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewAi
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDeps
import com.nullnumber1.aifit.features.settings.vm.SettingsPreviewDocumentIo
import com.nullnumber1.aifit.features.settings.vm.SettingsRoute
import com.nullnumber1.aifit.features.settings.vm.SettingsViewModel
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val DEBOUNCE_MS = 400L

/** IME Search and Retry are immediate events, not debounced typing (F17, #124). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsLocationSubmitTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `IME search sends one request without waiting for the debounce`() {
    val geocoder = FakeGeocoder()
    val vm = viewModel(geocoder)
    openSearch(vm)

    compose.onNodeWithTag(PlaceSheetTags.LOCATION_SEARCH).performTextInput("Berlin")
    dispatcher.scheduler.runCurrent()
    assertTrue(geocoder.queries.isEmpty())
    val before = dispatcher.scheduler.currentTime

    compose.onNodeWithTag(PlaceSheetTags.LOCATION_SEARCH).performImeAction()
    dispatcher.scheduler.runCurrent()
    assertTrue(dispatcher.scheduler.currentTime - before < DEBOUNCE_MS)
    assertEquals(listOf("Berlin" to "en"), geocoder.queries)
  }

  @Test
  fun `retry sends one request without waiting for the debounce`() {
    val geocoder = FakeGeocoder(GeocodingOutcome.Failed)
    val vm = viewModel(geocoder)
    openSearch(vm)

    compose.onNodeWithTag(PlaceSheetTags.LOCATION_SEARCH).performTextInput("Berlin")
    compose.onNodeWithTag(PlaceSheetTags.LOCATION_SEARCH).performImeAction()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
    assertEquals(1, geocoder.queries.size)
    geocoder.queries.clear()
    val before = dispatcher.scheduler.currentTime

    compose.onNodeWithTag(PlaceSheetTags.RETRY_LOCATION).performClick()
    dispatcher.scheduler.runCurrent()
    assertTrue(dispatcher.scheduler.currentTime - before < DEBOUNCE_MS)
    assertEquals(listOf("Berlin" to "en"), geocoder.queries)
  }

  private fun openSearch(vm: SettingsViewModel) {
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    dispatcher.scheduler.runCurrent()
    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    dispatcher.scheduler.runCurrent()
  }

  private fun viewModel(geocoder: GeocodingClient): SettingsViewModel {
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
      places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym))),
      pool = FakePool(),
      carried = FakeCarried(),
      appScope = CoroutineScope(dispatcher),
      geocoder = geocoder,
    )
  }
}
