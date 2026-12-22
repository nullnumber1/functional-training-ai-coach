package com.nullnumber1.aifit.features.settings.sheet

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.PickerTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The picker says which equipment it edits: the carried set is named like the Settings row, a place
 * picker names the place. Done is the same primary pill as Save, with its check icon.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class EquipmentPickerSheetTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test
  fun `carried picker is named by the portable equipment row`() {
    render(PickerTarget.Carried)

    compose.onNodeWithText(label(R.string.settings_carried_equipment)).assertIsDisplayed()
    assertDoneIsPrimaryAction()
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `carried picker is named by the portable equipment row in Russian`() {
    render(PickerTarget.Carried)

    compose.onNodeWithText(label(R.string.settings_carried_equipment)).assertIsDisplayed()
    assertDoneIsPrimaryAction()
  }

  @Test
  fun `place picker names the place under the equipment title`() {
    render(PickerTarget.Place("gym"), placeName = "Home Gym 42")

    compose.onNodeWithText(label(R.string.settings_sheet_picker_title)).assertIsDisplayed()
    compose.onNodeWithText("Home Gym 42").assertIsDisplayed()
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `place picker names the place under the equipment title in Russian`() {
    render(PickerTarget.Place("gym"), placeName = "Зал 42")

    compose.onNodeWithText(label(R.string.settings_sheet_picker_title)).assertIsDisplayed()
    compose.onNodeWithText("Зал 42").assertIsDisplayed()
  }

  private fun render(target: PickerTarget, placeName: String? = null) {
    compose.setContent {
      AppTheme {
        Surface {
          EquipmentPickerSheetContent(
            target = target,
            query = "",
            suggestions = emptyList(),
            results = emptyList(),
            selected = emptySet(),
            onEvent = {},
            placeName = placeName,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun assertDoneIsPrimaryAction() {
    val done = compose.onNodeWithTag(PlaceEditorTags.PICKER_DONE)
    done.assertIsDisplayed()
    compose
      .onNodeWithTag(PlaceEditorTags.PICKER_DONE, useUnmergedTree = true)
      .assert(hasAnyDescendant(hasTestTag(PlaceEditorTags.PICKER_DONE_ICON)))

    val doneBounds = done.fetchSemanticsNode().boundsInRoot
    val searchBounds =
      compose.onNodeWithTag(PlaceEditorTags.SEARCH).fetchSemanticsNode().boundsInRoot
    assertEquals("Done is not full width", searchBounds.width, doneBounds.width, 1f)
    val primaryAction = with(compose.density) { AppTheme.sizes.primaryAction.toPx() }
    assertTrue(
      "Done is only ${doneBounds.height}px tall",
      doneBounds.height >= primaryAction - 1f,
    )
  }

  private fun label(id: Int): String = context.getString(id)
}
