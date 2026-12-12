package com.nullnumber1.aifit.features.settings.sheet

import android.app.Activity
import android.content.Context
import android.view.View
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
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

  private var hostView: View? = null

  @Test fun snackbarAboveSaveEnFont1() = checkClearance()

  @Test
  fun snackbarAdjacentWithSystemInsetsEnFont1() {
    render(LONG_RUSSIAN_SEED, withInsets = true)
    val save = compose.onNodeWithText(label(R.string.settings_sheet_save))
    val saveBounds = save.getBoundsInRoot()
    val snackbar =
      compose
        .onNodeWithText(label(R.string.settings_sheet_dictation_no_microphone))
        .getBoundsInRoot()
    assertGap(saveBounds, snackbar)
    save.assertHasClickAction().performClick()
  }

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

  private fun render(seed: String, withInsets: Boolean = false) {
    val messages = MutableStateFlow<SettingsDictationMessage?>(null)
    compose.setContent {
      hostView = LocalView.current
      AppTheme {
        Surface {
          SeedSheetContent(value = seed, onValueChange = {}, onSave = {}, messages = messages)
        }
      }
    }
    compose.waitForIdle()
    if (withInsets) dispatchSystemInsets()
    compose.runOnIdle { messages.value = SettingsDictationMessage.Microphone }
    compose.waitForIdle()
  }

  private fun dispatchSystemInsets() {
    compose.runOnIdle {
      val view = hostView!!
      WindowCompat.setDecorFitsSystemWindows((view.context as Activity).window, false)
      ViewCompat.dispatchApplyWindowInsets(
        view.rootView,
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 144))
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, 600))
          .setVisible(WindowInsetsCompat.Type.ime(), true)
          .build(),
      )
    }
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
