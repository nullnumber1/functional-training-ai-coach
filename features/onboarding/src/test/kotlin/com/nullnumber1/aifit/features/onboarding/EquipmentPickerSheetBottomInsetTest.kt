package com.nullnumber1.aifit.features.onboarding

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The last control of the first-run equipment picker must end above the navigation bar, both for
 * the gesture bar and the taller button bar, in both locales and at normal and double font size.
 * The real sheet is rendered, not only its content, because the inset is captured outside
 * Material3.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_QUALIFIERS)
class EquipmentPickerSheetBottomInsetTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `sheet clears the gesture navigation bar`() = checkSheet(GESTURE_NAV_DP)

  @Test fun `sheet clears the button navigation bar`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheet clears the gesture navigation bar at double font size`() = checkSheet(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheet clears the button navigation bar at double font size`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheet clears the gesture navigation bar`() = checkSheet(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheet clears the button navigation bar`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheet clears the gesture navigation bar at double font size`() =
    checkSheet(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheet clears the button navigation bar at double font size`() =
    checkSheet(BUTTON_NAV_DP)

  private fun checkSheet(navBarDp: Int) {
    compose.renderSheetWithNavigationBar(navBarDp) {
      var query by remember { mutableStateOf("") }
      EquipmentPickerSheet(
        place =
          PlaceDraft(
            id = "home",
            name = "Home",
            type = PlaceType.Home,
            weatherMatters = false,
          ),
        pool = pool,
        query = query,
        onQuery = { query = it },
        onEvent = {},
        onAddCustom = { _, _ -> },
        onDismiss = {},
      )
    }
    // Typing renders the pool rows instead of only the suggestion chips, so the body scrolls at
    // double font size and the helper's swipe-to-end path is exercised.
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).performTextInput(CUSTOM_QUERY)
    compose.assertLastElementClearsNavigationBar(
      compose.onNodeWithText(
        ApplicationProvider.getApplicationContext<Context>()
          .getString(CoreUiR.string.place_editor_done),
      ),
      navBarDp,
      "EquipmentPickerSheet",
    )
  }

  private companion object {
    val pool =
      Equipment.entries.map { EquipmentItemUi(EquipmentRef.BuiltIn(it)) } +
        (1..8).map { index ->
          EquipmentItemUi(
            ref = EquipmentRef.Custom("custom-$index"),
            customName = "Synthetic custom item $index",
          )
        }
  }
}

private const val EN_QUALIFIERS = "en-w411dp-h480dp-xxhdpi"
private const val RU_QUALIFIERS = "ru-w411dp-h480dp-xxhdpi"
private const val GESTURE_NAV_DP = 24
private const val BUTTON_NAV_DP = 48
// Matches only the synthetic custom pool entries, whose names are not localized.
private const val CUSTOM_QUERY = "custom item"
