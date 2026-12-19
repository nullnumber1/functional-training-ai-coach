package com.nullnumber1.aifit.features.settings.sheet

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import com.nullnumber1.aifit.features.settings.vm.PlaceDraft
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The place form's Save control must end above the navigation bar after scrolling to the bottom.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h480dp-xxhdpi")
class PlaceSheetBottomInsetTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `save clears the gesture navigation bar`() = checkSaveClearsNavigationBar(24)

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `save clears the button navigation bar at double font size`() =
    checkSaveClearsNavigationBar(48)

  @Test
  @Config(qualifiers = "ru-w411dp-h480dp-xxhdpi")
  fun `Russian save clears the button navigation bar`() = checkSaveClearsNavigationBar(48)

  @Test
  @Config(qualifiers = "ru-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `Russian save clears the gesture navigation bar at double font size`() =
    checkSaveClearsNavigationBar(24)

  private fun checkSaveClearsNavigationBar(navBarDp: Int) {
    compose.renderSheetWithNavigationBar(navBarDp) {
      PlaceSheet(
        draft = draft(),
        canDelete = true,
        showDelete = true,
        pool = emptyList(),
        onEvent = {},
        onDismiss = {},
      )
    }
    val saveLabel =
      ApplicationProvider.getApplicationContext<Context>()
        .getString(com.nullnumber1.aifit.core.ui.R.string.place_editor_save)
    compose.assertLastElementClearsNavigationBar(
      compose.onNodeWithText(saveLabel),
      navBarDp,
      "PlaceSheet",
    )
  }

  private fun draft() =
    PlaceDraft(
      id = "gym",
      name = "Gym",
      type = PlaceType.Gym,
      weatherMatters = false,
      inventory =
        mapOf(
          EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available,
          EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified,
          EquipmentRef.BuiltIn(Equipment.Dumbbell) to EquipmentStatus.Missing,
          EquipmentRef.BuiltIn(Equipment.PullUpBar) to EquipmentStatus.Available,
        ),
    )
}
