package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** F1/F17: the Places step gates Continue, and a complete home place is accepted. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingPlacesFlowTest {

  @get:Rule val compose = createComposeRule()

  private class Harness {
    var state by
      mutableStateOf(
        OnboardingUiState(step = OnboardingStep.Places, seed = "synthetic seed", frequency = 2),
      )
  }

  @Test
  fun `Continue is blocked with no place and allowed once a home place has a kettlebell`() {
    val harness = Harness()

    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = harness.state,
            onEvent = { harness.state = OnboardingReducer.reduce(harness.state, it) },
            onCheckConnection = {},
            onFinish = {},
          )
        }
      }
    }

    compose.onNodeWithText("Next").assertIsNotEnabled()

    compose.onNodeWithText("Add place").performClick()
    compose.onNodeWithTag(PLACE_NAME_TAG).performTextInput("Apartment")
    compose.onNodeWithContentDescription("Home").performClick()

    compose.onNodeWithText("Add equipment").performClick()
    compose.onNodeWithText("Kettlebells").performScrollTo().performClick()
    compose.onNodeWithText("Done").performClick()

    compose.onNodeWithText("Next").assertIsEnabled().performClick()

    assertEquals(OnboardingStep.Coach, harness.state.step)
    assertEquals("Apartment", harness.state.places.single().name)
    assertEquals(
      com.nullnumber1.aifit.core.model.PlaceType.Home,
      harness.state.places.single().type,
    )
    assertEquals(
      com.nullnumber1.aifit.core.model.EquipmentStatus.Unverified,
      harness.state.places.single().inventory.values.single(),
    )
  }

  private companion object {
    const val PLACE_NAME_TAG = "onboarding-place-name"
  }
}
