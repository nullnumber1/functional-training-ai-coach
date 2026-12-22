package com.nullnumber1.aifit.features.onboarding.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.OnboardingContent
import com.nullnumber1.aifit.features.onboarding.OnboardingReducer
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import com.nullnumber1.aifit.features.onboarding.OnboardingUiState
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * #700: a custom item is added once and clears the search; a screen created again right after the
 * add must not bring the old search back and offer the same item a second time.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingCustomAddAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  private val restoration = StateRestorationTester(compose)
  private val adds = mutableListOf<String>()
  private var state by
    mutableStateOf(
      OnboardingUiState(
        step = OnboardingStep.Places,
        seed = "Synthetic seed.",
        frequency = 2,
        places =
          listOf(
            PlaceDraft(id = "home", name = "Home", type = PlaceType.Home, weatherMatters = false),
          ),
      ),
    )

  @Test
  fun `a recreation right after a custom add keeps the search empty and adds nothing again`() {
    restoration.setContent {
      AppTheme {
        Surface {
          OnboardingContent(
            state = state,
            onEvent = { event -> state = OnboardingReducer.reduce(state, event) },
            onCheckConnection = {},
            onFinish = {},
            pool = emptyList(),
            onAddCustom = { _, query -> adds += query },
          )
        }
      }
    }
    compose.waitForIdle()

    compose.onAllNodesWithTag(PlaceEditorTags.ADD_EQUIPMENT)[0].performScrollTo().performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(PlaceEditorTags.SEARCH).performTextInput("outdoor leg press")
    compose.waitForIdle()
    compose.onNodeWithText("Add outdoor leg press as custom item").performScrollTo().performClick()
    compose.waitForIdle()
    assertEquals(listOf("outdoor leg press"), adds)
    assertEquals("", searchText())

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    compose.onNodeWithTag(PlaceEditorTags.SEARCH).assertExists()
    assertEquals("", searchText())
    compose.onNodeWithText("Add outdoor leg press as custom item").assertDoesNotExist()
    assertEquals(1, adds.size)
  }

  private fun searchText(): String =
    compose
      .onNodeWithTag(PlaceEditorTags.SEARCH)
      .fetchSemanticsNode()
      .config[SemanticsProperties.EditableText]
      .text
}
