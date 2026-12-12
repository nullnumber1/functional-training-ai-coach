package com.nullnumber1.aifit.features.checkin.vm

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
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.R
import java.io.IOException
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

  private var hostView: View? = null

  @Test fun snackbarAboveGenerateEnFont1() = checkClearance()

  @Test
  fun snackbarAdjacentWithSystemInsetsEnFont1() {
    render(withLongNote = false, withInsets = true)
    val generate = compose.onNodeWithText(label(R.string.checkin_generate))
    val generateBounds = generate.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.checkin_no_microphone)).getBoundsInRoot()
    assertGap(generateBounds, snackbar)
    generate.assertHasClickAction().performClick()
  }

  @Test
  fun snackbarAboveRetryWhenOptionsFail() {
    render(withLongNote = false, optionsFailure = true)
    val retry = compose.onNodeWithText(label(CoreUiR.string.error_state_retry))
    val retryBounds = retry.getBoundsInRoot()
    val snackbar = compose.onNodeWithText(label(R.string.checkin_no_microphone)).getBoundsInRoot()
    assertTrue(
      "snackbar has no size: $snackbar",
      snackbar.right - snackbar.left > 0.dp && snackbar.bottom - snackbar.top > 0.dp,
    )
    assertGap(retryBounds, snackbar, adjacent = false)
    retry.assertHasClickAction().performClick()
  }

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

  private fun render(
    withLongNote: Boolean,
    optionsFailure: Boolean = false,
    withInsets: Boolean = false,
  ): CheckinViewModel {
    val generator =
      FakeGenerator().apply {
        if (optionsFailure) this.optionsFailure = IOException("synthetic options failure")
      }
    val vm = CheckinViewModel(generator, dictation = FakeDictation())
    compose.setContent {
      hostView = LocalView.current
      AppTheme { Surface { CheckinRoute(vm, {}, {}, {}) } }
    }
    compose.waitForIdle()
    if (withInsets) dispatchSystemInsets()
    compose.runOnIdle {
      if (withLongNote) vm.onEvent(CheckinReducer.Event.NoteChanged(LONG_RUSSIAN_NOTE))
      vm.onDictationPermissionDenied()
    }
    compose.waitForIdle()
    return vm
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

  private fun capture(name: String, withLongNote: Boolean) {
    render(withLongNote)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun assertGap(
    action: androidx.compose.ui.unit.DpRect,
    snackbar: androidx.compose.ui.unit.DpRect,
    adjacent: Boolean = true,
  ) {
    val minGap = AppTheme.spacing.xs
    val clear = snackbar.bottom <= action.top || action.bottom <= snackbar.top
    assertTrue("snackbar covers the action: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
    if (adjacent) {
      assertTrue("snackbar is not adjacent to the action: $gap", gap <= AppTheme.spacing.section)
    }
  }

  private companion object {
    const val LONG_RUSSIAN_NOTE =
      "Перед тренировкой слегка болит левое колено, раньше дискомфорт усиливается после бега " +
        "по неровной поверхности, поэтому сегодня запланирована только спокойная силовая работа."
  }
}
