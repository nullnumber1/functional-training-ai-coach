package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.testing.assertFullFieldKeepsItsText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Typing in the middle of a full field keeps its end (#702). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingTextLimitTest {
  @get:Rule val compose = createComposeRule()

  private var state by mutableStateOf(OnboardingUiState(step = OnboardingStep.About, seed = ""))

  @Test
  fun `the text about yourself keeps its end`() {
    show()

    compose.onNode(hasSetTextAction()).assertFullFieldKeepsItsText(FREE_TEXT_MAX_LENGTH, ::settle)
  }

  @Test fun `the server address keeps its end`() = assertCoachField("Base URL")

  @Test fun `the model keeps its end`() = assertCoachField("Model")

  private fun assertCoachField(label: String) {
    state = state.copy(step = OnboardingStep.Coach)
    show()

    compose
      .onNode(hasSetTextAction() and hasText(label))
      .assertFullFieldKeepsItsText(FREE_TEXT_MAX_LENGTH, ::settle)
  }

  private fun settle() = compose.waitForIdle()

  private fun show() {
    compose.setContent {
      AppTheme {
        Surface {
          OnboardingContent(state, { state = OnboardingReducer.reduce(state, it) }, {}, {})
        }
      }
    }
    settle()
  }
}
