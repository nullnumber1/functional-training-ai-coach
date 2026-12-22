package com.nullnumber1.aifit.features.onboarding.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingRouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    val viewModel =
      OnboardingViewModel(
        defaultSeed = "Synthetic seed from the onboarding module",
        profile = PreviewDeps(),
        places = PreviewPlaces(),
        settings = PreviewDeps(),
        checker = PreviewAi(),
        clients = PreviewAi(),
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
      )
    compose.setContent { AppTheme { Surface { OnboardingRoute(viewModel, onDone = {}) } } }
    compose.waitForIdle()

    assertAllTextFromResources(compose, allow = { false })
  }

  @Test fun routeLight() = capture(ThemeMode.Light, "onboarding_route_light")

  @Test fun routeDark() = capture(ThemeMode.Dark, "onboarding_route_dark")

  @Test
  fun routeLoading() {
    val deps = PreviewDeps().apply { loadGate = CompletableDeferred() }
    capture(ThemeMode.Light, "onboarding_route_loading", deps)
  }

  @Test
  fun routeLoadError() {
    val deps = PreviewDeps().apply { failLoad = true }
    capture(ThemeMode.Light, "onboarding_route_load_error", deps)
  }

  @Test
  fun routeLoadErrorDark() {
    val deps = PreviewDeps().apply { failLoad = true }
    capture(ThemeMode.Dark, "onboarding_route_load_error_dark", deps)
  }

  private fun capture(mode: ThemeMode, name: String, deps: PreviewDeps = PreviewDeps()) {
    val ai = PreviewAi()
    val viewModel =
      OnboardingViewModel(
        defaultSeed = "Synthetic seed from the onboarding module",
        profile = deps,
        places = PreviewPlaces(),
        settings = deps,
        checker = ai,
        clients = ai,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
      )
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent {
      AppTheme(theme.value) { Surface { OnboardingRoute(viewModel, onDone = {}) } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
