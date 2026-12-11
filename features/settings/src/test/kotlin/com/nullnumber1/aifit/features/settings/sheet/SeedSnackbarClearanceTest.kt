package com.nullnumber1.aifit.features.settings.sheet

import android.content.Context
import androidx.compose.material3.Surface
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
import com.nullnumber1.aifit.features.settings.R
import com.nullnumber1.aifit.features.settings.vm.SettingsDictationMessage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The dictation snackbar must leave the sheet's Save button visible, separated and clickable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SeedSnackbarClearanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun snackbarAboveSaveEnFont1() = checkClearance()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveSaveEnFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarAboveSaveRuFont1() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveSaveRuFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarRuFont1() = capture("settings_seed_snackbar_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarRuFont2() = capture("settings_seed_snackbar_ru_font_2")

  private fun checkClearance() {
    render(LONG_RUSSIAN_SEED)
    val save = compose.onNodeWithText(label(R.string.settings_sheet_save))
    val saveBounds = save.getBoundsInRoot()
    val snackbar =
      compose
        .onNodeWithText(label(R.string.settings_sheet_dictation_no_microphone))
        .getBoundsInRoot()
    assertGap(saveBounds, snackbar)
    save.assertHasClickAction().performClick()
  }

  private fun render(seed: String) {
    val messages = MutableStateFlow<SettingsDictationMessage?>(null)
    compose.setContent {
      AppTheme {
        Surface {
          SeedSheetContent(value = seed, onValueChange = {}, onSave = {}, messages = messages)
        }
      }
    }
    compose.waitForIdle()
    compose.runOnIdle { messages.value = SettingsDictationMessage.Microphone }
    compose.waitForIdle()
  }

  private fun capture(name: String) {
    render(LONG_RUSSIAN_SEED)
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
    assertTrue("snackbar covers the Save button: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
    assertTrue("snackbar is not adjacent to the action: $gap", gap <= AppTheme.spacing.section)
  }

  private companion object {
    const val LONG_RUSSIAN_SEED =
      "Тренируюсь три раза в неделю в зале, где есть штанга, гантели, параллельные брусья и " +
        "рукоход. Дома занимаюсь только на коврике с резинками, поэтому хочу план, который " +
        "легко адаптировать под поездки и короткие вечера."
  }
}
