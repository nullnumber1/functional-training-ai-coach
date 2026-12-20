package com.nullnumber1.aifit.features.workout.edit

import android.content.Context
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.testing.assertLastElementClearsNavigationBar
import com.nullnumber1.aifit.core.ui.testing.renderSheetWithNavigationBar
import com.nullnumber1.aifit.features.workout.R
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The Save control of the timer editor sheet must end above the navigation bar, both for the
 * gesture bar and the taller button bar, in both locales and at normal and double font size. The
 * real sheet is rendered, not only its content, because the inset is captured outside Material3.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_QUALIFIERS)
class TimerEditSheetBottomInsetTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `sheet clears the gesture navigation bar`() = checkSheet(GESTURE_NAV_DP)

  @Test fun `sheet clears the button navigation bar`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheet clears the gesture navigation bar at double font size`() = checkSheet(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun `sheet clears the button navigation bar at double font size`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheet clears the gesture navigation bar`() = checkSheet(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun `Russian sheet clears the button navigation bar`() = checkSheet(BUTTON_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheet clears the gesture navigation bar at double font size`() =
    checkSheet(GESTURE_NAV_DP)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun `Russian sheet clears the button navigation bar at double font size`() =
    checkSheet(BUTTON_NAV_DP)

  private fun checkSheet(navBarDp: Int) {
    compose.renderSheetWithNavigationBar(navBarDp) {
      TimerEditSheet(
        state = TimerEditState(BlockFormat.Intervals, TimerSpec(null, null, null, 30, 15, 8)),
        onEvent = {},
        onSave = {},
        onDismiss = {},
      )
    }
    compose.assertLastElementClearsNavigationBar(
      compose.onNodeWithText(label(R.string.workout_edit_save)),
      navBarDp,
      "TimerEditSheet",
    )
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)
}

private const val EN_QUALIFIERS = "en-w411dp-h480dp-xxhdpi"
private const val RU_QUALIFIERS = "ru-w411dp-h480dp-xxhdpi"
private const val GESTURE_NAV_DP = 24
private const val BUTTON_NAV_DP = 48
