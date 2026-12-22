package com.nullnumber1.aifit.features.onboarding.acceptance

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.OnboardingContent
import com.nullnumber1.aifit.features.onboarding.OnboardingReducer
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import com.nullnumber1.aifit.features.onboarding.OnboardingUiState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/**
 * #700: the equipment picker of a place and its search survive the screen being created again. The
 * picker stays ephemeral UI state: it comes back on the same place, but never reaches the form or
 * storage.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingPickerRestorationAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  private val restoration = StateRestorationTester(compose)
  private val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
  private val pool = listOf(EquipmentItemUi(kettlebell))
  private val customAdds = mutableListOf<Pair<String, String>>()
  private var state by mutableStateOf(OnboardingUiState())

  @Test
  fun `an open picker keeps its place and search after the screen is created again`() {
    start(places = listOf(place("home", "Home")))
    openPicker(0)
    typeSearch("kett")

    restore()

    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertExists()
    assertEquals("kett", searchText())
    compose.onNodeWithTag(PlaceEditorTags.pickerItem(kettlebell)).assertExists()
  }

  @Test
  fun `the restored picker adds to the place it was opened for`() {
    start(places = listOf(place("home", "Home"), place("studio", "Studio")))
    openPicker(1)
    typeSearch("kett")

    restore()
    compose.onNodeWithTag(PlaceEditorTags.pickerItem(kettlebell)).performClick()
    compose.waitForIdle()

    assertEquals(setOf<EquipmentRef>(kettlebell), state.places[1].inventory.keys)
    assertEquals(emptySet<EquipmentRef>(), state.places[0].inventory.keys)
  }

  @Test
  fun `a closed picker is not opened again by the restoration`() {
    start(places = listOf(place("home", "Home")))
    openPicker(0)
    typeSearch("kett")
    done()
    restore()
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertDoesNotExist()

    openPicker(0)
    typeSearch("kett")
    pressBack()
    compose.waitForIdle()
    restore()
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertDoesNotExist()
  }

  @Test
  fun `opening the picker again starts with an empty search`() {
    start(places = listOf(place("home", "Home"), place("studio", "Studio")))
    openPicker(0)
    typeSearch("kett")
    done()

    openPicker(0)
    assertEquals("", searchText())
    done()

    openPicker(1)
    assertEquals("", searchText())
  }

  @Test
  fun `back closes the picker, keeps the items and does not reopen it after another step`() {
    start(
      places =
        listOf(
          place("home", "Home", inventory = mapOf(kettlebell to EquipmentStatus.Unverified)),
        ),
    )
    openPicker(0)
    typeSearch("kett")

    pressBack()
    compose.waitForIdle()

    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertDoesNotExist()
    compose.onNodeWithTag(PlaceEditorTags.inventoryItem(kettlebell)).assertExists()

    compose.onNodeWithText("Next").performClick()
    compose.waitForIdle()
    compose.onNodeWithText("Back").performClick()
    compose.waitForIdle()

    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertDoesNotExist()
  }

  @Test
  fun `process death with the picker open restores it for the loaded form`() {
    start(places = listOf(place("home", "Home"), place("studio", "Studio")))
    openPicker(1)
    typeSearch("kett")

    // The form is read again after the process is recreated: the same drafts come back.
    state = state.copy(places = state.places.map { it.copy() })
    restore()

    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertExists()
    assertEquals("kett", searchText())
    compose.onNodeWithTag(PlaceEditorTags.pickerItem(kettlebell)).assertExists()
  }

  @Test
  fun `one custom add leaves the search empty and a restoration keeps it empty`() {
    start(places = listOf(place("home", "Home")))
    openPicker(0)
    typeSearch("outdoor leg press")
    compose.onNodeWithText("Add outdoor leg press as custom item").performScrollTo().performClick()
    compose.waitForIdle()

    assertEquals("", searchText())
    assertEquals(listOf("home" to "outdoor leg press"), customAdds)

    restore()

    assertEquals("", searchText())
    assertEquals(1, customAdds.size)
    compose.onNodeWithText("Add outdoor leg press as custom item").assertDoesNotExist()
  }

  @Test
  fun `a place removed after the restore closes the picker without a crash`() {
    start(places = listOf(place("home", "Home")))
    openPicker(0)
    typeSearch("kett")
    restore()
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertExists()

    state = state.copy(places = emptyList())
    compose.waitForIdle()

    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertDoesNotExist()
    compose.onNodeWithText("Add your first place").assertExists()
  }

  private fun start(
    places: List<PlaceDraft>,
    step: OnboardingStep = OnboardingStep.Places,
    pool: List<EquipmentItemUi> = this.pool,
  ) {
    state =
      OnboardingUiState(
        step = step,
        seed = "Synthetic seed.",
        frequency = 2,
        places = places,
      )
    restoration.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = state,
            onEvent = { event -> state = OnboardingReducer.reduce(state, event) },
            onCheckConnection = {},
            onFinish = {},
            pool = pool,
            onAddCustom = { placeId, query -> customAdds += placeId to query },
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun place(
    id: String,
    name: String,
    type: PlaceType = PlaceType.Home,
    inventory: Map<EquipmentRef, EquipmentStatus> = emptyMap(),
  ) = PlaceDraft(id = id, name = name, type = type, weatherMatters = false, inventory = inventory)

  private fun openPicker(index: Int) {
    compose.onAllNodesWithTag(PlaceEditorTags.ADD_EQUIPMENT)[index].performScrollTo().performClick()
    compose.waitForIdle()
  }

  private fun typeSearch(query: String) {
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).performTextInput(query)
    compose.waitForIdle()
  }

  private fun searchText(): String =
    compose
      .onNodeWithTag(PlaceEditorTags.SEARCH)
      .fetchSemanticsNode()
      .config[SemanticsProperties.EditableText]
      .text

  private fun done() {
    compose.onNodeWithTag(PlaceEditorTags.PICKER_DONE).performScrollTo().performClick()
    compose.waitForIdle()
  }

  private fun restore() {
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
  }

  /** The sheet is its own dialog window, so back is pressed on that window's dispatcher. */
  private fun pressBack() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "the picker is not shown" }
    val owner =
      checkNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()) {
        "the picker has no back dispatcher"
      }
    owner.onBackPressedDispatcher.onBackPressed()
  }
}
