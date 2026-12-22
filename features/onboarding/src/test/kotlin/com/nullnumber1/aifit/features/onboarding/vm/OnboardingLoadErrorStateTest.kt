package com.nullnumber1.aifit.features.onboarding.vm

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertEmptyStateIcon
import com.nullnumber1.aifit.core.ui.testing.assertEmptyStateScrollsToEnd
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.onboarding.R
import java.time.ZoneId
import kotlin.time.Clock
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The failed load of the onboarding has an icon and stays readable at the double font size. The
 * English goldens at the default font size belong to the screenshot tests of the screens.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingLoadErrorStateTest {

  @get:Rule val compose = createComposeRule()

  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Test fun loadError() = check()

  @Test
  @Config(fontScale = 2f)
  fun loadErrorDoubleFont() = check("onboarding_route_load_error_en_font_2")

  @Test
  @Config(qualifiers = RU)
  fun loadErrorRussian() = check("onboarding_route_load_error_ru_font_1")

  @Test
  @Config(qualifiers = RU, fontScale = 2f)
  fun loadErrorRussianDoubleFont() = check("onboarding_route_load_error_ru_font_2")

  private fun check(golden: String? = null) {
    val deps = PreviewDeps().apply { failLoad = true }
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
    compose.setContent {
      AppTheme(settings.value) { Surface { OnboardingRoute(viewModel, onDone = {}) } }
    }
    compose.assertEmptyStateIcon()
    compose.assertScreenLayout()
    if (golden != null) {
      listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark").forEach { (mode, suffix) ->
        settings.value = ThemeSettings(mode = mode)
        compose.waitForIdle()
        compose.assertContrastGuard()
        compose.onRoot().captureRoboImage("src/test/screenshots/${golden}_$suffix.png")
      }
      compose.assertContrastGuardAcrossThemes(settings)
    }
    val context: Context = ApplicationProvider.getApplicationContext()
    compose.assertEmptyStateScrollsToEnd(context.getString(R.string.onboarding_load_error_body))
  }

  private companion object {
    const val RU = "ru-w360dp-h800dp-xxhdpi"
  }
}
