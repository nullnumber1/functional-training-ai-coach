package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertHasClickAction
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
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.FrequencyPickerTags
import com.nullnumber1.aifit.core.ui.place.EquipmentItemUi
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingContentTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `seed field has a dictation button that calls the handler`() {
    var dictations = 0
    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = OnboardingUiState(step = OnboardingStep.About, seed = "typed seed"),
            onEvent = {},
            onCheckConnection = {},
            onFinish = {},
            onDictate = { dictations++ },
            dictationButton = DictationButtonState.Idle,
          )
        }
      }
    }

    compose
      .onNodeWithText("Tell the coach about yourself: goals, experience, limits")
      .assertExists()
    compose.onNodeWithContentDescription("Dictate").assertHasClickAction().performClick()

    assertEquals(1, dictations)
  }

  @Test
  fun `other frequency saves the typed value on next`() {
    var state by
      mutableStateOf(
        OnboardingUiState(step = OnboardingStep.Frequency, seed = "Synthetic seed."),
      )
    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = state,
            onEvent = { event -> state = OnboardingReducer.reduce(state, event) },
            onCheckConnection = {},
            onFinish = {},
          )
        }
      }
    }

    compose.onNodeWithText("Other").performClick()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextInput("5")
    compose.onNodeWithText("Next").assertIsEnabled().performClick()

    assertEquals(5, state.frequency)
    assertEquals(OnboardingStep.Places, state.step)
  }

  @Test
  fun `out of range frequency shows the error and blocks next`() {
    var state by
      mutableStateOf(
        OnboardingUiState(step = OnboardingStep.Frequency, seed = "Synthetic seed."),
      )
    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = state,
            onEvent = { event -> state = OnboardingReducer.reduce(state, event) },
            onCheckConnection = {},
            onFinish = {},
          )
        }
      }
    }

    compose.onNodeWithText("Other").performClick()
    compose.onNodeWithTag(FrequencyPickerTags.FIELD).performTextInput("9")

    compose.onNodeWithText("Enter a number from 1 to 7").assertExists()
    compose.onNodeWithText("Next").assertIsNotEnabled()
    assertEquals(null, state.frequency)
  }

  @Test
  fun `picking other with an empty field keeps next disabled without an error`() {
    var state by
      mutableStateOf(
        OnboardingUiState(step = OnboardingStep.Frequency, seed = "Synthetic seed.", frequency = 2),
      )
    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = state,
            onEvent = { event -> state = OnboardingReducer.reduce(state, event) },
            onCheckConnection = {},
            onFinish = {},
          )
        }
      }
    }

    compose.onNodeWithText("Next").assertIsEnabled()
    compose.onNodeWithText("Other").performClick()

    compose.onNodeWithText("Next").assertIsNotEnabled()
    compose.onNodeWithText("Enter a number from 1 to 7").assertDoesNotExist()
    compose.onNodeWithText("From 1 to 7").assertExists()
  }

  @Test
  fun `empty places step shows the designed empty state instead of a line of text`() {
    compose.setContent {
      AppTheme {
        Surface { OnboardingContent(OnboardingUiState(step = OnboardingStep.Places), {}, {}, {}) }
      }
    }

    compose.onNodeWithText("Add your first place").assertExists()
    compose.onNodeWithText("Train at the gym, at home or outdoors").assertExists()
    compose.onNodeWithTag(OnboardingPlacesTags.ADD_PLACE).assertExists()
  }

  @Test
  fun `coach base url field shows the reason it cannot be saved`() {
    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state =
              OnboardingUiState(
                step = OnboardingStep.Coach,
                baseUrl = "http://provider.invalid/v1",
                baseUrlError = OnboardingBaseUrlError.NotHttps,
              ),
            onEvent = {},
            onCheckConnection = {},
            onFinish = {},
          )
        }
      }
    }

    compose.onNodeWithText("Base URL").assertExists()
    compose.onNodeWithText("Use an https address").assertExists()
  }

  @Test
  fun `picker searches custom items by name and shows selected ones as added`() {
    val custom = EquipmentRef.Custom("outdoor_leg_press")
    val pool =
      listOf(
        EquipmentItemUi(EquipmentRef.BuiltIn(Equipment.Kettlebell)),
        EquipmentItemUi(custom, "Outdoor leg press"),
      )
    val state =
      OnboardingUiState(
        step = OnboardingStep.Places,
        places =
          listOf(
            PlaceDraft(
              id = "home",
              name = "Home",
              type = PlaceType.Home,
              weatherMatters = false,
              inventory = mapOf(custom to EquipmentStatus.Unverified),
            ),
          ),
      )

    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = state,
            onEvent = {},
            onCheckConnection = {},
            onFinish = {},
            pool = pool,
          )
        }
      }
    }

    // The place card resolves a stored custom ref through the pool, never as a raw id.
    compose.onNodeWithText("Outdoor leg press").assertExists()
    compose.onNodeWithText("custom:outdoor_leg_press").assertDoesNotExist()

    compose.onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT).performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).performTextInput("press")
    compose.onNodeWithTag(PlaceEditorTags.pickerItem(custom)).assertExists()
    compose.onNodeWithText("Added").assertExists()
    compose.onNodeWithText("Add press as custom item").assertDoesNotExist()
  }
}
