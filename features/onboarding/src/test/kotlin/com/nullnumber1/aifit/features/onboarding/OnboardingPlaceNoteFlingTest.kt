package com.nullnumber1.aifit.features.onboarding

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.ui.place.PlaceDraft
import com.nullnumber1.aifit.core.ui.place.PlaceEditorTags
import com.nullnumber1.aifit.core.ui.testing.KeyboardFlingStage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The keyboard opens over the note of the place step while the form still moves (#727). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingPlaceNoteFlingTest {
  @get:Rule val compose = createComposeRule()

  private val stage by lazy {
    KeyboardFlingStage(compose, hasTestTag(PlaceEditorTags.INVENTORY_NOTE))
  }
  private var place by
    mutableStateOf(
      PlaceDraft(
        id = "home",
        name = "Home",
        type = PlaceType.Home,
        weatherMatters = false,
        // Enough rows for a form that scrolls.
        inventory =
          Equipment.entries.take(8).associate {
            EquipmentRef.BuiltIn(it) to EquipmentStatus.Available
          },
        inventoryNote = "Low ceiling",
      ),
    )

  @Test
  fun `the keyboard over the note does not stop a fling`() {
    show()
    stage.assertKeyboardDoesNotStopFling()
  }

  @Test
  fun `a keyboard that composes a word of the note does not stop a fling`() {
    show()
    stage.assertKeyboardDoesNotStopFling(composing = true)
  }

  @Test
  fun `a tap in the note without a scroll brings its line above the keyboard`() {
    show()
    stage.assertTapBringsLineAboveKeyboard()
  }

  @Test
  fun `typing after the fling brings the line of the note back`() {
    show()
    stage.assertTypingAfterFlingBringsLineBack()
  }

  private fun show() = stage.show {
    OnboardingContent(
      state = OnboardingUiState(step = OnboardingStep.Places, places = listOf(place)),
      onEvent = {
        if (it is OnboardingEvent.PlaceInventoryNote) place = place.copy(inventoryNote = it.value)
      },
      onCheckConnection = {},
      onFinish = {},
    )
  }
}
