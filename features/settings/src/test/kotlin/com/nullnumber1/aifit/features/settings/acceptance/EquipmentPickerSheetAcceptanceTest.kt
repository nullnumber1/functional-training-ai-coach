package com.nullnumber1.aifit.features.settings.acceptance

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.SettingsTags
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The reported settings flow: search an item, add it, and its row stays with the added badge
 * instead of turning into a custom-item offer.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class EquipmentPickerSheetAcceptanceTest {

  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Before fun setUp() = Dispatchers.setMain(dispatcher)

  @After fun tearDown() = Dispatchers.resetMain()

  @Test
  fun `an added item keeps its row with the added badge and no custom offer`() {
    val places = FakePlaces(listOf(Place("home", "Home", PlaceType.Home)))
    val vm = viewModel(places)
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) { SettingsRoute(vm) }
      }
    }
    settle()

    compose.onNodeWithTag(SettingsTags.placeRow("home")).performClick()
    settle()
    compose.onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT).performClick()
    settle()
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).performTextInput("treadm")
    settle()

    val treadmill = EquipmentRef.BuiltIn(Equipment.Treadmill)
    compose.onNodeWithTag(PlaceEditorTags.pickerItem(treadmill)).performClick()
    settle()

    compose.onNodeWithTag(PlaceEditorTags.pickerItem(treadmill)).assertExists()
    val row =
      compose
        .onNodeWithTag(PlaceEditorTags.pickerItem(treadmill), useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue("The added row has no badge", row.allNodes().any { it.hasText(addedLabel()) })
    compose.onNodeWithText(customLabel("treadm")).assertDoesNotExist()
  }

  private fun settle() {
    compose.waitForIdle()
    dispatcher.scheduler.advanceUntilIdle()
    compose.waitForIdle()
  }

  private fun addedLabel(): String =
    ApplicationProvider.getApplicationContext<Context>()
      .getString(CoreUiR.string.place_editor_added)

  private fun customLabel(query: String): String =
    ApplicationProvider.getApplicationContext<Context>()
      .getString(CoreUiR.string.place_editor_add_custom, query)

  private fun viewModel(places: FakePlaces): SettingsViewModel {
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    return SettingsViewModel(
      settings = deps,
      profile = deps.profile,
      equipment = deps,
      backup = deps.backup,
      checker = ai,
      clients = ai,
      documents = SettingsPreviewDocumentIo(),
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      places = places,
      pool = FakePool(),
      carried = FakeCarried(),
      appScope = CoroutineScope(dispatcher),
    )
  }
}

private fun SemanticsNode.allNodes(): List<SemanticsNode> =
  listOf(this) + children.flatMap { it.allNodes() }

private fun SemanticsNode.hasText(value: String): Boolean =
  config.getOrNull(SemanticsProperties.Text)?.any { it.text == value } == true
