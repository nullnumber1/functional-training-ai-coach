package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Dismiss must leave the workout untouched; each confirmation reports exactly one event. Mutation
 * checks: removing either onRestart() or onCancelWorkout() fails this test.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunMenuTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `menu dismiss keeps the workout and confirmation reports the chosen action once`() {
    val events = mutableListOf<String>()
    render(events)

    choose("Start over")
    compose.onNodeWithText("Keep workout").performClick()
    assertEquals(emptyList<String>(), events)

    choose("Start over")
    compose.onNodeWithText("Start over").performClick()
    assertEquals(listOf("restart"), events)

    choose("Cancel workout")
    compose.onNodeWithText("Keep workout").performClick()
    assertEquals(listOf("restart"), events)

    choose("Cancel workout")
    compose.onNodeWithText("Cancel workout").performClick()
    assertEquals(listOf("restart", "cancel"), events)
  }

  private fun choose(item: String) {
    compose.onNodeWithContentDescription("Workout options").performClick()
    compose.onNodeWithText(item).performClick()
  }

  private fun render(events: MutableList<String>) {
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          sampleRunState(),
          {},
          {},
          {},
          {},
          {},
          {},
          onRestart = { events += "restart" },
          onCancelWorkout = { events += "cancel" },
        )
      }
    }
  }
}
