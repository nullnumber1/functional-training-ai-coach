package com.nullnumber1.aifit.features.settings

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.sheet.EquipmentPickerTags
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetTags
import com.nullnumber1.aifit.features.settings.vm.FakeCarried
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
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsPlacesFlowTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `add home place and fill its inventory from suggestions search and a custom item`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val pool = FakePool()
    val vm = viewModel(places = places, pool = pool)
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    settle()

    compose.onNodeWithText("Places").assertIsDisplayed()
    compose.onNodeWithTag(SettingsTags.ADD_PLACE).performClick()
    settle()

    compose.onNodeWithTag(PlaceSheetTags.NAME).performTextInput("Home")
    compose.onNodeWithContentDescription("Home").performClick()
    compose.onNodeWithText("Save").performClick()
    settle()
    val home = places.snapshot.single { it.name == "Home" }
    assertEquals(PlaceType.Home, home.type)
    assertFalse(home.weatherMatters)
    assertTrue(home.inventory.isEmpty())

    compose.onNodeWithText("Home").performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.ADD_EQUIPMENT).performClick()
    settle()
    compose
      .onNodeWithTag(EquipmentPickerTags.item(EquipmentRef.BuiltIn(Equipment.Kettlebell)))
      .performClick()
    settle()

    compose.onNodeWithTag(EquipmentPickerTags.SEARCH).performTextInput("treadmill")
    settle()
    compose
      .onNodeWithTag(EquipmentPickerTags.item(EquipmentRef.BuiltIn(Equipment.Treadmill)))
      .performClick()
    settle()

    compose.onNodeWithTag(EquipmentPickerTags.SEARCH).performTextReplacement("my slider")
    settle()
    compose.onNodeWithText("Add my slider as custom item").performClick()
    compose.onNodeWithText("Done").performClick()
    settle()

    val filled = places.snapshot.single { it.id == home.id }
    assertTrue(EquipmentRef.BuiltIn(Equipment.Kettlebell) in filled.inventory)
    assertTrue(EquipmentRef.BuiltIn(Equipment.Treadmill) in filled.inventory)
    assertTrue(filled.inventory.keys.any { it is EquipmentRef.Custom })
    compose.onNodeWithTag(PlaceSheetTags.NAME).assertIsDisplayed()
    compose
      .onNodeWithTag(PlaceSheetTags.inventoryItem(EquipmentRef.BuiltIn(Equipment.Kettlebell)))
      .assertExists()
    compose
      .onNodeWithTag(PlaceSheetTags.inventoryItem(EquipmentRef.BuiltIn(Equipment.Treadmill)))
      .assertExists()
    val custom = pool.snapshot.first { it is EquipmentRef.Custom }
    compose.onNodeWithTag(PlaceSheetTags.inventoryItem(custom)).assertExists()

    compose.onNodeWithText("Delete place").performClick()
    settle()
    compose.onNodeWithText("Delete").performClick()
    settle()
    assertEquals(1, places.snapshot.size)
    compose.onNodeWithText("Home").assertIsNotDisplayed()
  }

  @Test
  fun `an inventory note is entered stored and cleared with a counter only near the limit`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()

    val short = "One 28 kg kettlebell"
    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE).performScrollTo().performClick()
    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE).performTextInput(short)
    settle()
    // Typing edits the draft; losing focus stores it with the place.
    assertNull(places.snapshot.single().inventoryNote)
    compose.onNodeWithTag(PlaceEditorTags.NAME).performScrollTo().performClick()
    settle()
    assertEquals(short, places.snapshot.single().inventoryNote)
    compose.onNodeWithText(" of 300", substring = true).assertDoesNotExist()

    val nearLimit = "x".repeat(260)
    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE).performScrollTo().performClick()
    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE).performTextReplacement(nearLimit)
    settle()
    compose.onNodeWithText("260 characters of 300").assertExists()
    compose.onNodeWithTag(PlaceEditorTags.NAME).performScrollTo().performClick()
    settle()
    assertEquals(nearLimit, places.snapshot.single().inventoryNote)

    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE).performScrollTo().performClick()
    compose.onNodeWithTag(PlaceEditorTags.INVENTORY_NOTE).performTextReplacement("")
    settle()
    compose.onNodeWithTag(PlaceEditorTags.NAME).performScrollTo().performClick()
    settle()
    assertNull(places.snapshot.single().inventoryNote)
    compose.onNodeWithText(" of 300", substring = true).assertDoesNotExist()
  }

  @Test
  fun `the last place cannot be deleted`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val vm = viewModel(places = places)
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("gym")).performClick()
    settle()
    compose.onNodeWithText("Delete place").assertIsNotEnabled()
    compose.onNodeWithText("At least one place is required").assertIsDisplayed()
    assertEquals(1, places.snapshot.size)
  }

  @Test
  fun `delete asks for confirmation and removes the place when confirmed`() {
    val places =
      FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym), Place("home", "Home", PlaceType.Home)))
    val vm = viewModel(places = places)
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("home")).performClick()
    settle()
    compose.onNodeWithText("Delete place").performClick()
    settle()

    compose.onNodeWithText("Delete Home?").assertIsDisplayed()
    compose.onNodeWithText("Its inventory will be removed.").assertIsDisplayed()
    assertEquals(2, places.snapshot.size)

    compose.onNodeWithText("Delete").performClick()
    settle()
    assertEquals(1, places.snapshot.size)
    assertNull(places.snapshot.firstOrNull { it.id == "home" })
    compose.onNodeWithTag(SettingsTags.placeRow("home")).assertIsNotDisplayed()
  }

  @Test
  fun `cancel delete keeps the place unchanged`() {
    val places =
      FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym), Place("home", "Home", PlaceType.Home)))
    val vm = viewModel(places = places)
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("home")).performClick()
    settle()
    compose.onNodeWithText("Delete place").performClick()
    settle()

    compose.onNodeWithText("Delete Home?").assertIsDisplayed()
    compose.onNodeWithText("Cancel").performClick()
    settle()

    compose.onNodeWithText("Delete Home?").assertIsNotDisplayed()
    assertEquals(2, places.snapshot.size)
    assertNotNull(places.snapshot.firstOrNull { it.id == "home" })
    compose.onNodeWithTag(PlaceSheetTags.NAME).assertIsDisplayed()
  }

  @Test
  fun `a cleared name shows an error and leaving the field stores only a real name`() {
    val places =
      FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym), Place("home", "Home", PlaceType.Home)))
    val vm = viewModel(places = places)
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("home")).performClick()
    settle()
    compose.onNodeWithTag(PlaceSheetTags.NAME).performTextReplacement("")
    settle()
    compose.onNodeWithText("Enter a place name").assertIsDisplayed()
    compose.onNodeWithTag(PlaceSheetTags.NAME).performTextReplacement("Garage")
    settle()
    assertEquals("Home", places.snapshot.first { it.id == "home" }.name)

    // Toggling the weather switch moves focus out of the name field.
    compose.onNodeWithText("Weather matters").performClick()
    settle()
    assertEquals("Garage", places.snapshot.first { it.id == "home" }.name)
    assertTrue(places.upsertedNames.none { it.isBlank() })
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }

  private fun viewModel(places: FakePlaces, pool: FakePool = FakePool()): SettingsViewModel {
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    val scope = CoroutineScope(dispatcher)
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
      pool = pool,
      carried = FakeCarried(),
      appScope = scope,
    )
  }
}

/** The connected screen must resolve labels with the current app locale before searching. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h1000dp-xxhdpi")
class SettingsPlacesRussianSearchTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `search finds dumbbell by its Russian name`() {
    val places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym)))
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    val vm =
      SettingsViewModel(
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
      )
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    settle()

    val context = ApplicationProvider.getApplicationContext<Context>()
    compose
      .onNodeWithText(
        context.getString(
          com.nullnumber1.aifit.features.settings.R.string.settings_carried_equipment,
        ),
      )
      .performClick()
    settle()
    compose.onNodeWithTag(EquipmentPickerTags.SEARCH).performTextInput("гантел")
    settle()

    compose
      .onNodeWithTag(EquipmentPickerTags.item(EquipmentRef.BuiltIn(Equipment.Dumbbell)))
      .assertExists()
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }
}
