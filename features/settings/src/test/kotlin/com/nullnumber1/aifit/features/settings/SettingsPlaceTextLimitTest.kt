package com.nullnumber1.aifit.features.settings

import androidx.compose.material3.Surface
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.INVENTORY_NOTE_MAX_LENGTH
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.testing.assertField
import com.nullnumber1.aifit.core.ui.testing.assertFullFieldKeepsItsText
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
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Typing in the middle of a full field of a place keeps its end (#702). */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsPlaceTextLimitTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `the note keeps its end`() {
    openPlace()

    field(PlaceEditorTags.INVENTORY_NOTE)
      .performScrollTo()
      .assertFullFieldKeepsItsText(INVENTORY_NOTE_MAX_LENGTH, ::settle)
  }

  @Test
  fun `the name keeps its end`() {
    openPlace()

    field(PlaceSheetTags.NAME).assertFullFieldKeepsItsText(FREE_TEXT_MAX_LENGTH, ::settle)
  }

  @Test
  fun `the place search keeps its end`() {
    openPlace()

    field(PlaceSheetTags.LOCATION_SEARCH)
      .performScrollTo()
      .assertFullFieldKeepsItsText(FREE_TEXT_MAX_LENGTH, ::settle)
  }

  @Test
  fun `the equipment search keeps its end`() {
    openPlace()
    field(PlaceSheetTags.ADD_EQUIPMENT).performScrollTo().performClick()
    settle()

    field(EquipmentPickerTags.SEARCH).assertFullFieldKeepsItsText(FREE_TEXT_MAX_LENGTH, ::settle)
  }

  @Test
  fun `a stored note over the limit is cut once when it opens`() {
    openPlace(note = "One" + "x".repeat(INVENTORY_NOTE_MAX_LENGTH - 3) + "over")
    val cut = "One" + "x".repeat(INVENTORY_NOTE_MAX_LENGTH - 3)

    field(PlaceEditorTags.INVENTORY_NOTE).performScrollTo().performTextInputSelection(TextRange(3))
    field(PlaceEditorTags.INVENTORY_NOTE).performTextInput("MID")
    settle()

    field(PlaceEditorTags.INVENTORY_NOTE).assertField(cut, TextRange(3))
  }

  private fun field(tag: String) = compose.onNodeWithTag(tag)

  private fun openPlace(note: String? = null) {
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
        places = FakePlaces(listOf(Place("gym", "Gym", PlaceType.Gym, inventoryNote = note))),
        pool = FakePool(),
        carried = FakeCarried(),
        appScope = CoroutineScope(dispatcher),
      )
    compose.setContent { AppTheme { Surface { SettingsRoute(vm) } } }
    settle()
    field(SettingsTags.placeRow("gym")).performClick()
    settle()
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }
}
