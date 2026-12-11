package com.nullnumber1.aifit.features.checkin.vm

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
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The dictation snackbar must leave the Generate button visible, separated and clickable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinSnackbarClearanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun snackbarAboveGenerateEnFont1() = checkClearance()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveGenerateEnFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarAboveGenerateRuFont1() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveGenerateRuFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarRuFont1() = capture("checkin_snackbar_ru_font_1", withLongNote = true)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarRuFont2() = capture("checkin_snackbar_ru_font_2", withLongNote = true)

  private fun checkClearance() {
    val vm = render(withLongNote = false)
    val generate = compose.onNodeWithText(label(R.string.checkin_generate))
    val generateBounds = generate.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.checkin_no_microphone)).getBoundsInRoot()
    assertGap(generateBounds, snackbar)
    generate.assertHasClickAction().performClick()
  }

  private fun render(withLongNote: Boolean): CheckinViewModel {
    val vm = CheckinViewModel(FakeGenerator(), dictation = FakeDictation())
    compose.setContent {
      AppTheme { Surface { CheckinRoute(vm, {}, {}, {}) } }
    }
    compose.waitForIdle()
    compose.runOnIdle {
      if (withLongNote) vm.onEvent(CheckinReducer.Event.NoteChanged(LONG_RUSSIAN_NOTE))
      vm.onDictationPermissionDenied()
    }
    compose.waitForIdle()
    return vm
  }

  private fun capture(name: String, withLongNote: Boolean) {
    render(withLongNote)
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
    assertTrue("snackbar covers the Generate button: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
    assertTrue("snackbar is not adjacent to the action: $gap", gap <= AppTheme.spacing.section)
  }

  private companion object {
    const val LONG_RUSSIAN_NOTE =
      "Перед тренировкой слегка болит левое колено, раньше дискомфорт усиливается после бега " +
        "по неровной поверхности, поэтому сегодня запланирована только спокойная силовая работа."
  }
}
