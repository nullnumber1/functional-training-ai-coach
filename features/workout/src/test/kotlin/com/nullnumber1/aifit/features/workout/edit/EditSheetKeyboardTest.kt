package com.nullnumber1.aifit.features.workout.edit

import android.content.Context
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The keyboard audit: a long sheet must open expanded and keep its input above the keyboard. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class EditSheetKeyboardTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `item edit sheet with the weight field opens expanded`() {
    lateinit var sheetState: SheetState
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        sheetState = rememberItemEditSheetState()
        ModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          ItemEditSheetContent(itemState(), {}, {}, {}, {})
        }
      }
    }
    settleSheet()

    assertEquals(SheetValue.Expanded, sheetState.currentValue)
    compose.onNodeWithText(label(R.string.workout_edit_kg)).assertIsDisplayed()
  }

  @Test
  fun `item edit weight field scrolls into view and takes focus`() {
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        val sheetState = rememberItemEditSheetState()
        ModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          ItemEditSheetContent(itemState(), {}, {}, {}, {})
        }
      }
    }
    settleSheet()

    val weight = compose.onNode(hasSetTextAction())
    weight.performScrollTo().assertIsDisplayed().performClick()
    weight.assertIsFocused()
    compose.onNodeWithText(label(R.string.workout_edit_kg)).assertIsDisplayed()
  }

  @Test
  fun `exercise picker sheet with a long list opens expanded`() {
    lateinit var sheetState: SheetState
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        sheetState = rememberExercisePickerSheetState()
        ModalBottomSheet(onDismissRequest = {}, sheetState = sheetState) {
          ExercisePickerSheetContent(options(), "", {}, {})
        }
      }
    }
    settleSheet()

    assertEquals(SheetValue.Expanded, sheetState.currentValue)
    compose.onNodeWithText(label(R.string.workout_edit_search)).assertIsDisplayed()
    compose.onNodeWithText("Exercise 3").assertIsDisplayed()
  }

  private fun settleSheet() {
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(OPEN_ANIMATION_MS)
    compose.mainClock.advanceTimeByFrame()
    compose.waitForIdle()
  }

  private fun itemState() =
    ItemEditState(
      exerciseId = "back-squat",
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
          exerciseId = "back-squat",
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

  private fun options() =
    (1..30).map { index ->
      ExerciseOption("exercise-$index", "Exercise $index", MovementPattern.Squat)
    }

  private fun label(id: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id, *args)

  private companion object {
    const val OPEN_ANIMATION_MS = 2_000L
  }
}
