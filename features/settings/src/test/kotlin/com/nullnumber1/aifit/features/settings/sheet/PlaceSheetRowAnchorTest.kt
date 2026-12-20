package com.nullnumber1.aifit.features.settings.sheet

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.testing.assertAnchoredRows
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The place sheet is one island per section: every list row starts with a `ShapedIcon` anchor and
 * all headlines of an island share one text start. The search field is not a list row; it spans the
 * island width inside the island's content inset.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h2400dp-xxhdpi", fontScale = 2f)
class PlaceSheetRowAnchorTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `location and equipment rows are anchored and aligned`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          PlaceSheetContent(draft(), canDelete = true, onEvent = {})
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertAnchoredRows(
      PlaceSheetTags.USE_CURRENT,
      PlaceSheetTags.PICK_ON_MAP,
      PlaceSheetTags.LOCATION_VALUE,
      PlaceSheetTags.inventoryItem(EquipmentRef.BuiltIn(Equipment.Band)),
      PlaceSheetTags.inventoryItem(EquipmentRef.BuiltIn(Equipment.Dumbbell)),
      PlaceSheetTags.inventoryItem(EquipmentRef.BuiltIn(Equipment.Barbell)),
    )
    compose.assertNoMidWordLineBreaks()
  }

  private fun draft() =
    PlaceDraft(
      id = "gym",
      name = "Зал",
      type = PlaceType.Gym,
      weatherMatters = false,
      inventory =
        mapOf(
          EquipmentRef.BuiltIn(Equipment.Band) to EquipmentStatus.Available,
          EquipmentRef.BuiltIn(Equipment.Dumbbell) to EquipmentStatus.Unverified,
          EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Missing,
        ),
      location = GeoPoint(55.7558, 37.6173),
    )
}
