package com.nullnumber1.aifit.features.workout.run.vm

import android.content.Context
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The dictation snackbar must leave the sheet's Rework action visible, separated and clickable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunAdjustSnackbarClearanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun snackbarAboveReworkEnFont1() = checkClearance()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveReworkEnFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarAboveReworkRuFont1() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveReworkRuFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarRuFont1() = capture("run_adjust_snackbar_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarRuFont2() = capture("run_adjust_snackbar_ru_font_2")

  private fun checkClearance() {
    render()
    val rework = compose.onNodeWithText(label(R.string.preview_rework))
    val reworkBounds = rework.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.preview_no_microphone)).getBoundsInRoot()
    assertGap(reworkBounds, snackbar)
    rework.assertHasClickAction().performClick()
  }

  private fun render() {
    val hostState = SnackbarHostState()
    val message = label(R.string.preview_no_microphone)
    compose.setContent {
      AppTheme {
        Surface {
          LaunchedEffect(message) { hostState.showSnackbar(message) }
          RunAdjustSheetContent(
            RunAdjustments(feedback = LONG_RUSSIAN_FEEDBACK),
            onEvent = {},
            snackbarHostState = hostState,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun capture(name: String) {
    render()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun assertGap(
    action: androidx.compose.ui.unit.DpRect,
    snackbar: androidx.compose.ui.unit.DpRect,
  ) {
    val minGap = AppTheme.spacing.xs
    val clear = snackbar.bottom <= action.top || action.bottom <= snackbar.top
    assertTrue("snackbar covers the Rework action: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
  }

  private companion object {
    const val LONG_RUSSIAN_FEEDBACK =
      "Меткон получился слишком тяжёлым: на третьем раунде пришлось снизить темп, " +
        "поэтому в следующий раз нужно добавить время отдыха и упростить выходы из приседания."
  }
}
