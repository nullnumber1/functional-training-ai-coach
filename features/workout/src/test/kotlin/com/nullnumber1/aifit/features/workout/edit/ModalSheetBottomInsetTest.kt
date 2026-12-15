package com.nullnumber1.aifit.features.workout.edit

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.math.roundToInt
import kotlin.test.assertTrue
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
    render(navBarDp) { ItemEditSheet(allFieldsState(), {}, {}, {}, {}, {}) }
    // The form is taller than the short window; bring the last control into the viewport first.
    val save = compose.onNodeWithText(saveLabel)
    save.performScrollTo()
    compose.onNode(hasScrollAction()).performTouchInput { swipeUp() }
    compose.waitForIdle()
    save.assertIsDisplayed()
    val bottomPx = save.fetchSemanticsNode().boundsInRoot.bottom
    val rootBottomPx =
      compose.onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.boundsInRoot.bottom }
    val limitPx = rootBottomPx - with(compose.density) { navBarDp.dp.toPx() }
    val tolerancePx = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      bottomPx <= limitPx + tolerancePx,
      "the save control ends under the navigation bar: bottom $bottomPx, limit $limitPx",
    )
  }

  private fun render(navBarDp: Int, content: @Composable () -> Unit) {
    val bottomPx = with(compose.density) { navBarDp.dp.toPx().roundToInt() }
    val insets =
      WindowInsetsCompat.Builder()
        .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, bottomPx))
        .build()
    compose.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme { Surface { content() } }
      }
    }
    compose.waitForIdle()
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
