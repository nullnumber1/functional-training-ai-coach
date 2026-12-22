package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.SavedStateHandle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.model.INVENTORY_NOTE_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.testing.assertField
import com.nullnumber1.aifit.core.ui.testing.assertFullFieldKeepsItsText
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
import kotlin.time.Clock
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Typing in the middle of a full field of a new place keeps its end (#702). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class OnboardingPlaceTextLimitTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `the name keeps its end`() {
    addPlace()

    field(PlaceEditorTags.NAME).assertFullFieldKeepsItsText(FREE_TEXT_MAX_LENGTH, ::settle)
  }

  @Test
  fun `the note keeps its end`() {
    addPlace()

    field(PlaceEditorTags.INVENTORY_NOTE)
      .performScrollTo()
      .assertFullFieldKeepsItsText(INVENTORY_NOTE_MAX_LENGTH, ::settle)
  }

  @Test
  fun `the equipment search takes a text over the limit whole`() {
    addPlace()
    field(PlaceEditorTags.ADD_EQUIPMENT).performScrollTo().performClick()
    settle()
    val query = "x".repeat(FREE_TEXT_MAX_LENGTH) + "END"

    field(PlaceEditorTags.SEARCH).performTextInput(query)
    settle()

    field(PlaceEditorTags.SEARCH).assertField(query, TextRange(query.length))
  }

  private fun field(tag: String) = compose.onNodeWithTag(tag)

  private fun settle() = compose.waitForIdle()

  private fun addPlace() {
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
        places = PreviewPlaces(),
        settings = PreviewDeps(),
        checker = PreviewAi(),
        clients = PreviewAi(),
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedState = handle,
      )
    compose.setContent { AppTheme { Surface { OnboardingRoute(viewModel, onDone = {}) } } }
    settle()
    compose.onNodeWithText("Add place").performClick()
    settle()
  }
}
