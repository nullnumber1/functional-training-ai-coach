package com.nullnumber1.aifit.features.catalog.list

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import com.nullnumber1.aifit.features.catalog.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The last control of the catalog filter sheet must end above the navigation bar, both for the
 * gesture bar and the taller button bar, in both locales and at normal and double font size. The
 * real sheet is rendered, not only its content, because the inset is captured outside Material3.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_QUALIFIERS)
class FilterSheetBottomInsetTest {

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
      FilterSheet(
        filter =
          CatalogFilter(
            patterns = setOf(MovementPattern.Squat, MovementPattern.Hinge),
            equipment = setOf(Equipment.Barbell, Equipment.Dumbbell),
          ),
        patternCounts = MovementPattern.entries.associateWith { 4 },
        equipmentCounts = Equipment.entries.associateWith { 2 },
        onTogglePattern = {},
        onToggleEquipment = {},
        onClear = {},
        onDismiss = {},
      )
    }
    compose.assertLastElementClearsNavigationBar(
      compose.onNodeWithText(label(R.string.catalog_clear_filters)),
      navBarDp,
      "FilterSheet",
    )
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)
}

private const val EN_QUALIFIERS = "en-w411dp-h480dp-xxhdpi"
private const val RU_QUALIFIERS = "ru-w411dp-h480dp-xxhdpi"
private const val GESTURE_NAV_DP = 24
private const val BUTTON_NAV_DP = 48
