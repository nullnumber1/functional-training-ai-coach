package com.nullnumber1.aifit.features.workout.edit

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The info button is a sibling of the existing tap target in the item sheet and the picker. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueEntryPointsTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `item row still opens the picker and the info button opens technique`() {
    var picked = 0
    var technique = 0
    compose.setContent {
      AppTheme {
        Surface {
          ItemEditSheetContent(itemState(), {}, { picked++ }, {}, {}, { technique++ })
        }
      }
    }

    compose.onNodeWithText("Back squat").performClick()
    assertEquals(1, picked)

    compose.onNodeWithContentDescription("Technique for Back squat").performClick()
    assertEquals(1, technique)
    assertEquals(1, picked)
  }

  @Test
  fun `picker row still selects and the info button opens technique`() {
    var picked: ExerciseOption? = null
    var technique: ExerciseOption? = null
    compose.setContent {
      AppTheme {
        Surface {
          ExercisePickerSheetContent(
            options = options(),
            query = "",
            onQueryChange = {},
            onPick = { picked = it },
            onTechnique = { technique = it },
          )
        }
      }
    }

    compose.onNodeWithText("Back squat").performClick()
    assertEquals("squat", picked?.id)

    compose.onNodeWithContentDescription("Technique for Bench press").performClick()
    assertEquals("press", technique?.id)
    assertEquals("squat", picked?.id)
  }

  private fun options() =
    listOf(
      ExerciseOption("squat", "Back squat", MovementPattern.Squat),
      ExerciseOption("press", "Bench press", MovementPattern.PushHorizontal),
    )

  private fun itemState() =
    ItemEditState(
      exerciseId = "squat",
      exerciseName = "Back squat",
      pattern = MovementPattern.Squat,
      sets = 4,
      reps = 8,
      kg = 60.0,
      calories = null,
      distanceM = null,
      timeSec = null,
      restSec = 90,
      original =
        Item(
          exerciseId = "squat",
          newExercise = null,
          sets = 4,
          reps = 8,
          timeSec = null,
          distanceM = null,
          calories = null,
          load = Load(kg = 60.0, rpe = null, percent1rm = null),
          restSec = 90,
          note = null,
        ),
    )
}
