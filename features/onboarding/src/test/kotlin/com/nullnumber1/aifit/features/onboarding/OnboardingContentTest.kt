package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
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
}
