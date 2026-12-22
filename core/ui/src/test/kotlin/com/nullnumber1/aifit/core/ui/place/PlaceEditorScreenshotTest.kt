package com.nullnumber1.aifit.core.ui.place

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Light and dark goldens of the shared place editor and equipment picker. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PlaceEditorScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun editorLight() = capture("place_editor_light", ThemeMode.Light, editor = true)

  @Test fun editorDark() = capture("place_editor_dark", ThemeMode.Dark, editor = true)

  @Test fun pickerLight() = capture("place_picker_light", ThemeMode.Light, editor = false)

  @Test fun pickerDark() = capture("place_picker_dark", ThemeMode.Dark, editor = false)

  private fun capture(name: String, mode: ThemeMode, editor: Boolean) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          Column {
            if (editor) {
              PlaceEditorBody(
                draft =
                  PlaceDraft(
                    id = "gym",
                    name = "Gym",
                    type = PlaceType.Gym,
                    weatherMatters = false,
                    inventory =
                      mapOf(
                        EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Available,
                        EquipmentRef.BuiltIn(Equipment.Kettlebell) to EquipmentStatus.Unverified,
                      ),
                  ),
                pool = emptyList(),
                onName = {},
                onNameDone = {},
                onType = {},
                onWeather = {},
                onAddEquipment = {},
                onRemoveItem = {},
                onItemStatus = { _, _ -> },
                onInventoryNote = {},
                onInventoryNoteDone = {},
                onDelete = {},
                onSave = {},
              )
            } else {
              EquipmentPickerBody(
                query = "",
                suggestions = placeSuggestions(PlaceType.Home),
                results = emptyList(),
                selected = setOf(EquipmentRef.BuiltIn(Equipment.Kettlebell)),
                onQuery = {},
                onPick = {},
                onAddCustom = {},
                onDone = {},
              )
            }
          }
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
