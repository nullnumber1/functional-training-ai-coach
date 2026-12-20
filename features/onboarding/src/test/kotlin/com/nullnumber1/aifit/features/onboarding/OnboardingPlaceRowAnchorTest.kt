package com.nullnumber1.aifit.features.onboarding

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.testing.assertAnchoredRows
import com.nullnumber1.aifit.core.ui.testing.assertNoMidWordLineBreaks
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The onboarding place step renders the shared place editor: its equipment rows carry the same
 * `ShapedIcon` anchor and share one text start, as they do in the settings sheet.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h2400dp-xxhdpi", fontScale = 2f)
class OnboardingPlaceRowAnchorTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `equipment rows are anchored and aligned in the place step`() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          OnboardingContent(
            OnboardingUiState(step = OnboardingStep.Places, places = listOf(draft())),
            {},
            {},
            {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertAnchoredRows(
      PlaceEditorTags.inventoryItem(EquipmentRef.BuiltIn(Equipment.Band)),
      PlaceEditorTags.inventoryItem(EquipmentRef.BuiltIn(Equipment.Dumbbell)),
      PlaceEditorTags.inventoryItem(EquipmentRef.BuiltIn(Equipment.Barbell)),
    )
    compose.assertNoMidWordLineBreaks()
  }

  private fun draft() =
    PlaceDraft(
      id = "home",
      name = "Дом",
      type = PlaceType.Home,
      weatherMatters = false,
      inventory =
        mapOf(
          EquipmentRef.BuiltIn(Equipment.Band) to EquipmentStatus.Available,
          EquipmentRef.BuiltIn(Equipment.Dumbbell) to EquipmentStatus.Unverified,
          EquipmentRef.BuiltIn(Equipment.Barbell) to EquipmentStatus.Missing,
        ),
    )
}
