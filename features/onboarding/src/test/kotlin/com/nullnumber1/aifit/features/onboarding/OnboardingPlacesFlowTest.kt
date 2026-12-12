package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.vm.KEY_FREQUENCY
import com.nullnumber1.aifit.features.onboarding.vm.KEY_SEED
import com.nullnumber1.aifit.features.onboarding.vm.KEY_STEP
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingRoute
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingViewModel
import com.nullnumber1.aifit.features.onboarding.vm.PreviewAi
import com.nullnumber1.aifit.features.onboarding.vm.PreviewDeps
import com.nullnumber1.aifit.features.onboarding.vm.PreviewPlaces
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F1/F17: onboarding cannot continue with no place; a completed home place is persisted. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w600dp-h891dp-xxhdpi")
class OnboardingPlacesFlowTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `Continue is blocked with no place and a home place with a kettlebell is saved`() {
    val places = PreviewPlaces()
    val handle =
      SavedStateHandle().apply {
        set(KEY_STEP, OnboardingStep.Places.name)
        set(KEY_SEED, "synthetic seed")
        set(KEY_FREQUENCY, 2)
      }
    val viewModel =
      OnboardingViewModel(
        defaultSeed = "synthetic default seed",
        profile = PreviewDeps(),
        places = places,
        settings = PreviewDeps(),
        checker = PreviewAi(),
        clients = PreviewAi(),
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedState = handle,
      )
    var finished = false

    compose.setContent {
      AppTheme { Surface { OnboardingRoute(viewModel, onDone = { finished = true }) } }
    }
    compose.waitForIdle()

    compose.onNodeWithText("Next").assertIsNotEnabled()

    compose.onNodeWithText("Add place").performClick()
    compose.onNodeWithTag(PlaceEditorTags.NAME).performTextInput("Apartment")
    compose.onNodeWithContentDescription("Home").performClick()

    compose.onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT).performClick()
    compose
      .onNodeWithTag(PlaceEditorTags.pickerItem(EquipmentRef.BuiltIn(Equipment.Kettlebell)))
      .performScrollTo()
      .performClick()
    compose.onNodeWithText("Done").performClick()

    compose.onNodeWithText("Next").assertIsEnabled().performClick()
    compose.onNodeWithText("Finish").performClick()
    compose.waitForIdle()

    val saved = places.stored.value.single()
    assertEquals("Apartment", saved.name)
    assertEquals(PlaceType.Home, saved.type)
    assertEquals(
      EquipmentStatus.Unverified,
      saved.inventory[EquipmentRef.BuiltIn(Equipment.Kettlebell)],
    )
    assertTrue(finished)
  }
}
