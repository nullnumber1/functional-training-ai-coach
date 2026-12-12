package com.nullnumber1.aifit.features.onboarding.vm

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
import com.nullnumber1.aifit.features.onboarding.OnboardingEvent
import com.nullnumber1.aifit.features.onboarding.R
import java.time.ZoneId
import kotlin.time.Clock
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The dictation snackbar must leave the footer action visible, separated and clickable. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingSnackbarClearanceTest {
  @get:Rule val compose = createComposeRule()

  private var hostView: View? = null

  @Test fun snackbarAboveFooterEnFont1() = checkClearance()

  @Test
  fun snackbarAdjacentWithSystemInsetsEnFont1() {
    render(longSeed = false, withInsets = true)
    val next = compose.onNodeWithText(label(R.string.onboarding_next))
    val nextBounds = next.getBoundsInRoot()
    val snackbar =
      compose.onNodeWithText(label(R.string.onboarding_no_microphone)).getBoundsInRoot()
    assertGap(nextBounds, snackbar)
    next.assertHasClickAction().performClick()
  }

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveFooterEnFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarAboveFooterRuFont1() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarAboveFooterRuFont2() = checkClearance()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun snackbarRuFont1() = capture("onboarding_snackbar_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun snackbarRuFont2() = capture("onboarding_snackbar_ru_font_2")

  private fun checkClearance() {
    val vm = render(longSeed = false)
    val next = compose.onNodeWithText(label(R.string.onboarding_next))
    val nextBounds = next.getBoundsInRoot()
    val snackbar =
      compose.onNodeWithText(label(R.string.onboarding_no_microphone)).getBoundsInRoot()
    assertGap(nextBounds, snackbar)
    next.assertHasClickAction().performClick()
  }

  private fun render(longSeed: Boolean, withInsets: Boolean = false): OnboardingViewModel {
    val ai = PreviewAi()
    val deps = PreviewDeps()
    val vm =
      OnboardingViewModel(
        defaultSeed = "Synthetic seed from the onboarding module",
        profile = deps,
        equipment = PreviewEquipment(),
        places = PreviewPlaces(),
        settings = deps,
        checker = ai,
        clients = ai,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
      )
    compose.setContent {
      hostView = LocalView.current
      AppTheme { Surface { OnboardingRoute(vm, onDone = {}) } }
    }
    compose.waitForIdle()
    if (withInsets) dispatchSystemInsets()
    compose.runOnIdle {
      if (longSeed) vm.onEvent(OnboardingEvent.Seed(LONG_RUSSIAN_SEED))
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

  private fun capture(name: String) {
    render(longSeed = true)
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
    assertTrue("snackbar covers the footer action: $snackbar and $action", clear)
    val gap =
      if (snackbar.bottom <= action.top) action.top - snackbar.bottom
      else snackbar.top - action.bottom
    assertTrue("snackbar is closer than the spacing gap: $gap", gap >= minGap)
    assertTrue("snackbar is not adjacent to the action: $gap", gap <= AppTheme.spacing.section)
  }

  private companion object {
    const val LONG_RUSSIAN_SEED =
      "Тренируюсь три раза в неделю: понедельник и пятница силовые, среда меткон. " +
        "В зале есть штанга, гантели, параллельные брусья и рукоход; дома только коврик и резинки."
  }
}
