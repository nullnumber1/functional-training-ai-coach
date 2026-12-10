package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingScreenStateTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `seed frequency and equipment survive recreation`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { AppTheme { Surface { OnboardingScreen() } } }

    compose.onNode(hasSetTextAction()).performTextReplacement("edited seed")
    compose.onNodeWithText("Next").performClick()
    compose.onNodeWithText("2 per week").performClick()
    compose.onNodeWithText("Next").performClick()
    compose.onAllNodesWithText("Available")[1].performClick()

    restoration.emulateSavedInstanceStateRestore()

    compose.onNodeWithText("3 of 4").assertExists()
    compose.onAllNodesWithText("Available")[1].assertIsOn()
    compose.onNodeWithText("Back").performClick()
    compose.onNodeWithText("2 per week").assertIsOn()
    compose.onNodeWithText("Back").performClick()
    assertEquals("edited seed", editableText(0))
  }

  @Test
  fun `coach fields survive recreation but the API key is not saved`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { AppTheme { Surface { OnboardingScreen() } } }

    compose.onNodeWithText("Next").performClick()
    compose.onNodeWithText("2 per week").performClick()
    compose.onNodeWithText("Next").performClick()
    compose.onNodeWithText("Next").performClick()
    val fields = compose.onAllNodes(hasSetTextAction())
    fields.assertCountEquals(3)
    fields[0].performTextReplacement("https://provider.invalid/v1")
    fields[1].performTextReplacement("model-1")
    fields[2].performTextReplacement("synthetic-key")

    restoration.emulateSavedInstanceStateRestore()

    compose.onNodeWithText("4 of 4").assertExists()
    val restored = compose.onAllNodes(hasSetTextAction())
    assertEquals("https://provider.invalid/v1", editableText(0))
    assertEquals("model-1", editableText(1))
    assertEquals("", editableText(2))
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

  private fun editableText(index: Int): String =
    compose
      .onAllNodes(hasSetTextAction())[index]
      .fetchSemanticsNode()
      .config[
        SemanticsProperties.EditableText,
      ]
      .text
}
