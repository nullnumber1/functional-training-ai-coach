package com.nullnumber1.aifit.features.onboarding.vm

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

  @Test fun snackbarAboveFooterEnFont1() = checkClearance()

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

  private fun render(longSeed: Boolean): OnboardingViewModel {
    val ai = PreviewAi()
    val deps = PreviewDeps()
    val vm =
      OnboardingViewModel(
        defaultSeed = "Synthetic seed from the onboarding module",
        profile = deps,
        equipment = PreviewEquipment(),
        settings = deps,
        checker = ai,
        clients = ai,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
      )
    compose.setContent {
      AppTheme { Surface { OnboardingRoute(vm, onDone = {}) } }
    }
    compose.waitForIdle()
    compose.runOnIdle {
      if (longSeed) vm.onEvent(OnboardingEvent.Seed(LONG_RUSSIAN_SEED))
      vm.onDictationPermissionDenied()
    }
    compose.waitForIdle()
    return vm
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
