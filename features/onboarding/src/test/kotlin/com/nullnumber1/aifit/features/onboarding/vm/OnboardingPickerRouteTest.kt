package com.nullnumber1.aifit.features.onboarding.vm

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.inventory.EquipmentPoolRepository
import com.nullnumber1.aifit.core.data.profile.Profile
import com.nullnumber1.aifit.core.model.CustomEquipment
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

private const val CUSTOM = "outdoor leg press"
private const val ADD_CUSTOM = "Add $CUSTOM as custom item"

/**
 * The equipment picker on the connected screen (#700): the form is loaded again after the process
 * is killed, and a custom item is written to the pool while the screen is created again.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingPickerRouteTest {
  @get:Rule val compose = createComposeRule()

  private val restoration = StateRestorationTester(compose)
  private val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
  private val deps = PreviewDeps(Profile("Synthetic seed.", 2))
  private val places =
    PreviewPlaces(
      listOf(Place("home", "Home", PlaceType.Home), Place("studio", "Studio", PlaceType.Home)),
    )
  private val pool = SlowPool(PreviewPool())
  private var saved = SavedStateHandle(mapOf(KEY_STEP to OnboardingStep.Places.name))
  private var viewModel: OnboardingViewModel? = null

  @Test
  fun `a process killed with the picker open restores it after the form is loaded`() {
    start()
    openPicker(1)
    typeSearch("kett")

    val gate = CompletableDeferred<Unit>()
    deps.loadGate = gate
    // The second time the process is killed before the form has been loaded.
    repeat(2) {
      killProcess()
      assertTrue(shown().loading, "setup: the form is loading")
      compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertDoesNotExist()
    }
    assertTrue(compose.runOnIdle { gate.complete(Unit) })
    compose.waitForIdle()

    assertFalse(shown().loading)
    assertEquals("kett", searchText())
    compose.onNodeWithTag(PlaceEditorTags.pickerItem(kettlebell)).performClick()
    compose.waitForIdle()
    assertEquals(setOf<EquipmentRef>(kettlebell), inventoryOf("studio"))
    assertEquals(emptySet(), inventoryOf("home"))
  }

  @Test
  fun `a place that is gone from the loaded form shows no picker`() {
    start()
    openPicker(1)
    typeSearch("kett")

    compose.runOnIdle {
      val drafts = checkNotNull(saved.get<ArrayList<String>>(KEY_PLACES))
      saved[KEY_PLACES] = ArrayList(drafts.take(1))
    }
    killProcess()

    assertEquals(listOf("home"), shown().form.places.map { it.id }, "setup: one place is left")
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertDoesNotExist()
    openPicker(0)
    assertEquals("", searchText())
  }

  @Test
  fun `a picker closed before the process is killed opens again with an empty search`() {
    start()
    listOf(::done, ::pressBack).forEach { close ->
      openPicker(0)
      typeSearch("kett")
      close()
      killProcess()

      compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertDoesNotExist()
      openPicker(0)
      assertEquals("", searchText())
      done()
    }
  }

  @Test
  fun `two taps on the custom item create one item and leave the search empty`() {
    start()
    openPicker(0)
    typeSearch(CUSTOM)

    tapCustom(times = 2)

    assertEquals("", searchText())
    assertOneItemAfterTheWrite()
  }

  @Test
  fun `a screen created again right after the first tap offers no second one`() {
    start()
    openPicker(0)
    typeSearch(CUSTOM)

    tapCustom(times = 1)
    recreateScreen()

    assertEquals("", searchText())
    compose.onNodeWithText(ADD_CUSTOM).assertDoesNotExist()
    assertOneItemAfterTheWrite()
  }

  @Test
  fun `a screen created again right after two taps keeps one item`() {
    start()
    openPicker(0)
    typeSearch(CUSTOM)

    tapCustom(times = 2)
    recreateScreen()

    assertEquals("", searchText())
    assertOneItemAfterTheWrite()
  }

  /** The item is still being written when this is called. */
  private fun assertOneItemAfterTheWrite() {
    assertEquals(emptySet(), inventoryOf("home"), "setup: the item is not written yet")
    assertTrue(compose.runOnIdle { pool.written.complete(Unit) })
    compose.waitForIdle()

    assertEquals(listOf(CUSTOM), pool.added)
    val custom = shown().pool.filter { it.ref is EquipmentRef.Custom }
    assertEquals(listOf<String?>(CUSTOM), custom.map { it.customName })
    assertEquals(setOf(custom.single().ref), inventoryOf("home"))
    assertEquals("", searchText())
  }

  /** Both taps come in one task of the main thread, before the first one can change the screen. */
  private fun tapCustom(times: Int) {
    val row = compose.onNodeWithText(ADD_CUSTOM).fetchSemanticsNode()
    val tap = checkNotNull(row.config[SemanticsActions.OnClick].action)
    val taken = compose.runOnUiThread { List(times) { tap() } }
    assertTrue(taken.all { it }, "setup: the row takes the taps")
  }

  private fun start() {
    restoration.setContent {
      val shown = remember { viewModel ?: newViewModel() }
      AppTheme { Surface { OnboardingRoute(shown, onDone = {}) } }
    }
    compose.waitForIdle()
  }

  private fun newViewModel(): OnboardingViewModel {
    // Only the saved values outlive the process.
    saved = SavedStateHandle(saved.keys().associateWith { saved.get<Any>(it) })
    val ai = PreviewAi()
    return OnboardingViewModel(
        defaultSeed = "Synthetic default seed",
        profile = deps,
        places = places,
        settings = deps,
        checker = ai,
        clients = ai,
        equipmentPool = pool,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedState = saved,
      )
      .also { viewModel = it }
  }

  private fun killProcess() {
    compose.runOnIdle { viewModel = null }
    recreateScreen()
  }

  /** The view model outlives the activity, unless the process is killed. */
  private fun recreateScreen() {
    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()
  }

  private fun shown(): OnboardingVmUiState = checkNotNull(viewModel).state.value

  private fun inventoryOf(id: String): Set<EquipmentRef> =
    shown().form.places.single { it.id == id }.inventory.keys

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

  /** The sheet is its own dialog window, so back is pressed on that window's dispatcher. */
  private fun pressBack() {
    val dialog = checkNotNull(ShadowDialog.getLatestDialog()) { "setup: the picker is not shown" }
    val owner = dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner()
    compose.runOnUiThread { checkNotNull(owner).onBackPressedDispatcher.onBackPressed() }
    compose.waitForIdle()
  }
}

/** Finishes a write only after [written], as a database does it later than the tap. */
private class SlowPool(private val base: PreviewPool) : EquipmentPoolRepository by base {
  val written = CompletableDeferred<Unit>()
  val added = mutableListOf<String>()

  override suspend fun add(name: String): CustomEquipment {
    added += name
    written.await()
    return base.add(name)
  }
}
