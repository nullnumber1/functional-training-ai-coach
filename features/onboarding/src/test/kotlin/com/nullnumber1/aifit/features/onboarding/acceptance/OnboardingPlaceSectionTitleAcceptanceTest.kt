package com.nullnumber1.aifit.features.onboarding.acceptance

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.OnboardingContent
import com.nullnumber1.aifit.features.onboarding.OnboardingStep
import com.nullnumber1.aifit.features.onboarding.OnboardingUiState
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The onboarding place step shows the same body as the settings place sheet, so its inventory title
 * must start at the island edge and read as a heading in Russian at both font scales.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h2400dp-xxhdpi")
class OnboardingPlaceSectionTitleAcceptanceTest {

  @get:Rule val compose = createComposeRule()

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()

  @Test fun `inventory title starts at its island edge at font scale 1`() = checkTitle()

  @Test
  @Config(fontScale = 2f)
  fun `inventory title starts at its island edge at font scale 2`() = checkTitle()

  @Test
  fun `inventory title is a heading`() {
    render()

    val title =
      compose.onNodeWithText(inventoryTitle(), useUnmergedTree = true).fetchSemanticsNode()
    assertTrue("The inventory title is not exposed as a heading", title.isHeading())
  }

  private fun checkTitle() {
    render()
    val title =
      compose
        .onNodeWithText(inventoryTitle(), useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val island =
      compose
        .onNodeWithTag(PlaceEditorTags.ADD_EQUIPMENT, useUnmergedTree = true)
        .fetchSemanticsNode()
        .boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      "Inventory title starts at ${title.left} while its island starts at ${island.left}",
      abs(title.left - island.left) <= tolerance,
    )
  }

  private fun render() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxSize()) {
          OnboardingContent(
            state =
              OnboardingUiState(
                step = OnboardingStep.Places,
                places =
                  listOf(
                    PlaceDraft(
                      id = "home",
                      name = "Home",
                      type = PlaceType.Home,
                      weatherMatters = false,
                    ),
                  ),
              ),
            onEvent = {},
            onCheckConnection = {},
            onFinish = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun inventoryTitle(): String = context.getString(R.string.place_editor_inventory)
}

private fun SemanticsNode.isHeading(): Boolean =
  generateSequence(this) { it.parent }
    .any {
      it.config.getOrNull(SemanticsProperties.Heading) != null
    }
