package com.nullnumber1.aifit.features.settings.acceptance

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetContent
import com.nullnumber1.aifit.features.settings.sheet.PlaceSheetTags
import com.nullnumber1.aifit.features.settings.vm.SettingsEvent
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The place sheet titles start at the edge of their islands in Russian at both font scales, stay
 * headings, and keep their edge when the last inventory item is removed.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h2400dp-xxhdpi")
class PlaceSheetSectionTitleAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test fun `section titles start at their island edge at font scale 1`() = checkTitles()

  @Test
  @Config(fontScale = 2f)
  fun `section titles start at their island edge at font scale 2`() = checkTitles()

  @Test
  fun `section titles are headings`() {
    render()

    listOf(locationTitle(), inventoryTitle()).forEach { title ->
      val node = compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode()
      assertTrue("'$title' is not exposed as a heading", node.isHeading())
    }
  }

  @Test
  fun `the inventory title keeps its edge after the last item is removed`() {
    val treadmill = EquipmentRef.BuiltIn(Equipment.Treadmill)
    var draft by
      mutableStateOf(
        PlaceDraft(
          id = "home",
          name = "Home",
          type = PlaceType.Home,
          weatherMatters = false,
          inventory = mapOf(treadmill to EquipmentStatus.Available),
        ),
      )
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          PlaceSheetContent(
            draft = draft,
            canDelete = true,
            onEvent = { event ->
              if (event == SettingsEvent.PlaceItemRemoved(treadmill)) {
                draft = draft.copy(inventory = draft.inventory - treadmill)
              }
            },
          )
        }
      }
    }
    compose.waitForIdle()

    assertTitleAtIslandEdge(inventoryTitle(), PlaceEditorTags.inventoryItem(treadmill))
    compose
      .onNodeWithContentDescription(
        context.getString(
          CoreUiR.string.place_editor_remove_item,
          context.getString(Equipment.Treadmill.labelRes()),
        ),
      )
      .performClick()
    compose.waitForIdle()
    assertTitleAtIslandEdge(inventoryTitle(), PlaceEditorTags.ADD_EQUIPMENT)
  }

  private fun checkTitles() {
    render()
    assertTitleAtIslandEdge(locationTitle(), PlaceSheetTags.USE_CURRENT)
    assertTitleAtIslandEdge(inventoryTitle(), PlaceEditorTags.ADD_EQUIPMENT)
    compose.assertScreenLayout()
  }

  private fun render() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          PlaceSheetContent(
            draft =
              PlaceDraft(
                id = "home",
                name = "Home",
                type = PlaceType.Home,
                weatherMatters = false,
                inventory =
                  mapOf(EquipmentRef.BuiltIn(Equipment.Treadmill) to EquipmentStatus.Available),
              ),
            canDelete = true,
            onEvent = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun assertTitleAtIslandEdge(title: String, rowTag: String) {
    val titleBounds =
      compose.onNodeWithText(title, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val rowBounds =
      compose.onNodeWithTag(rowTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      "Title '$title' starts at ${titleBounds.left} while its island starts at ${rowBounds.left}",
      abs(titleBounds.left - rowBounds.left) <= tolerance,
    )
  }

  private fun locationTitle(): String =
    context.getString(
      com.nullnumber1.aifit.features.settings.R.string.settings_place_location,
    )

  private fun inventoryTitle(): String = context.getString(CoreUiR.string.place_editor_inventory)
}

private fun SemanticsNode.isHeading(): Boolean =
  generateSequence(this) { it.parent }
    .any {
      it.config.getOrNull(SemanticsProperties.Heading) != null
    }
