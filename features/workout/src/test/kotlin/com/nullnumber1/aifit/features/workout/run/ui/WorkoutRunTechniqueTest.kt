package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.NewExercise
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunTechniqueTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `technique button announces the exercise and sends one event`() {
    val events = mutableListOf<String>()
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(
          sampleRunState().copy(techniqueAvailable = true),
          {},
          {},
          {},
          {},
          {},
          {},
          onTechnique = { events += "technique" },
        )
      }
    }

    compose.onAllNodesWithContentDescription("Technique for Back squat").assertCountEquals(1)
    compose.onNodeWithContentDescription("Technique for Back squat").performClick()
    assertEquals(listOf("technique"), events)
  }

  @Test
  fun `technique button follows the hero item of a non sets block`() {
    val state =
      sampleRunState()
        .copy(
          block = sampleBlock().copy(format = BlockFormat.Amrap),
          itemIndex = null,
          techniqueAvailable = true,
        )
    render(state)
    compose.onAllNodesWithContentDescription("Technique for Back squat").assertCountEquals(1)
  }

  @Test
  fun `no technique button without catalog content`() {
    render(sampleRunState())
    compose.onAllNodesWithContentDescription("Technique for Back squat").assertCountEquals(0)
  }

  @Test
  fun `no technique button for a suggested exercise`() {
    val suggested =
      sampleRunState().copy(techniqueAvailable = true).let { state ->
        val item = state.block.items[0]
        state.copy(
          block =
            state.block.copy(
              items =
                listOf(
                  item.copy(
                    suggestion = true,
                    item =
                      Item(
                        exerciseId = null,
                        newExercise =
                          NewExercise(
                            "Bear crawl",
                            MovementPattern.Locomotion,
                            emptyList(),
                            "Synthetic suggestion",
                          ),
                        sets = item.item.sets,
                        reps = item.item.reps,
                        timeSec = null,
                        distanceM = null,
                        calories = null,
                        load = null,
                        restSec = null,
                        note = null,
                      ),
                  ),
                ),
            ),
        )
      }
    render(suggested)
    compose.onAllNodesWithContentDescription("Technique for Bear crawl").assertCountEquals(0)
  }

  private fun render(state: RunUiState) {
    compose.setContent {
      AppTheme {
        WorkoutRunScreenContent(state, {}, {}, {}, {}, {}, {})
      }
    }
  }
}
