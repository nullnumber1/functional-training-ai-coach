package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The Rest control of the current exercise reports its length and refuses invalid taps (F8). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RestButtonTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `a planned rest is announced and routed to the host`() {
    val events = mutableListOf<String>()
    render(sampleRunState(withTimer = false), events)

    compose.onNodeWithContentDescription("Rest 90 seconds").assertIsDisplayed()
    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).assertIsEnabled().performClick()
    assertEquals(listOf("rest"), events)
  }

  /** During a rest the bar reports the phase, so the Rest control leaves the way clear. */
  @Test
  fun `the Rest control collapses while a rest runs`() {
    val resting = sampleRestState()
    render(resting, mutableListOf())

    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).assertDoesNotExist()
    compose.onNodeWithContentDescription("Rest 90 seconds").assertDoesNotExist()
  }

  @Test
  fun `zero rest is visible but disabled`() {
    render(sampleRunState(withTimer = false).copy(restSec = 0), mutableListOf())

    compose.onNodeWithContentDescription("Rest unavailable").assertIsDisplayed()
    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).assertIsNotEnabled()
  }

  @Test
  fun `a block without a rest action has no Rest control`() {
    render(sampleRunState(withTimer = false).copy(restSec = null), mutableListOf())

    compose.onNodeWithTag(RUN_REST_BUTTON_TAG).assertDoesNotExist()
  }

  private fun render(state: RunUiState, events: MutableList<String>) {
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          state,
          { events += "pause" },
          { events += "next" },
          { events += "round" },
          { events += "finish" },
          {},
          {},
          onRest = { events += "rest" },
        )
      }
    }
    compose.waitForIdle()
  }
}
