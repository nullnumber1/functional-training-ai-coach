package com.nullnumber1.aifit.features.workout.edit

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import com.nullnumber1.aifit.features.workout.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A long edit form must end above the navigation bar, not under the gesture or button area. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h480dp-xxhdpi")
class ModalSheetBottomInsetTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `item edit save clears the gesture navigation bar`() = checkSaveClearsNavigationBar(24)

  @Test
  @Config(qualifiers = "en-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `item edit save clears the button navigation bar at double font size`() =
    checkSaveClearsNavigationBar(48)

  @Test
  @Config(qualifiers = "ru-w411dp-h480dp-xxhdpi")
  fun `Russian item edit save clears the button navigation bar`() = checkSaveClearsNavigationBar(48)

  @Test
  @Config(qualifiers = "ru-w411dp-h480dp-xxhdpi", fontScale = 2f)
  fun `Russian item edit save clears the gesture navigation bar at double font size`() =
    checkSaveClearsNavigationBar(24)

  private fun checkSaveClearsNavigationBar(navBarDp: Int) {
    val saveLabel =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.workout_edit_save)
    compose.renderSheetWithNavigationBar(navBarDp) {
      ItemEditSheet(allFieldsState(), {}, {}, {}, {}, {})
    }
    compose.assertLastElementClearsNavigationBar(
      compose.onNodeWithText(saveLabel),
      navBarDp,
      "ItemEditSheet",
    )
  }

  private fun allFieldsState(): ItemEditState {
    val original =
      Item(
        exerciseId = "custom-movement",
        newExercise = null,
        sets = 4,
        reps = 8,
        timeSec = 60,
        distanceM = 400,
        calories = 20,
        load = Load(kg = 40.0, rpe = null, percent1rm = null),
        restSec = 90,
        note = null,
      )
    return ItemEditState(
      exerciseId = "custom-movement",
      exerciseName = "Custom movement",
      pattern = null,
      sets = 4,
      reps = 8,
      kg = 40.0,
      calories = 20,
      distanceM = 400,
      timeSec = 60,
      restSec = 90,
      original = original,
    )
  }
}
