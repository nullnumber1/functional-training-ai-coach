package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.SheetSnackbarHost
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The shared sheet host must place its snackbar above the sheet's bottom action. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SheetSnackbarHostClearanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun snackbarAboveActionEnFont1() = checkClearance()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveActionEnFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarAboveActionRuFont1() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveActionRuFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarRuFont1() = capture("sheet_snackbar_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarRuFont2() = capture("sheet_snackbar_ru_font_2")

  private fun checkClearance() {
    render(SHORT_TEXT)
    val action = compose.onNodeWithText(label(R.string.preview_rework))
    val actionBounds = action.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.preview_no_microphone)).getBoundsInRoot()
    assertGap(actionBounds, snackbar)
    action.assertHasClickAction().performClick()
  }

  private fun render(contentText: String) {
    val hostState = SnackbarHostState()
    val message = label(R.string.preview_no_microphone)
    compose.setContent {
      AppTheme {
        Surface {
          LaunchedEffect(message) { hostState.showSnackbar(message) }
          SheetSnackbarHost(hostState) {
            Column(Modifier.fillMaxWidth()) {
              Text(contentText)
              Button(onClick = {}, modifier = Modifier.fillMaxWidth()) {
                Text(label(R.string.preview_rework))
              }
            }
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private fun capture(name: String) {
    render(LONG_RUSSIAN_TEXT)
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
    assertTrue("snackbar covers the sheet action: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
    assertTrue("snackbar is not adjacent to the action: $gap", gap <= AppTheme.spacing.section)
  }

  private companion object {
    const val SHORT_TEXT = "Feed"
    const val LONG_RUSSIAN_TEXT =
      "После тренировки нужно записать тяжесть подходов и то, как прошла разминка: " +
        "приседания со штангой дались легко, а вот тяга на параллельных брусьях потребовала " +
        "дополнительного подхода с отдыхом."
  }
}
