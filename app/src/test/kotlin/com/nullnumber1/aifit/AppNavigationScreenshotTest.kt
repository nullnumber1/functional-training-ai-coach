package com.nullnumber1.aifit

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.navigation.Destination
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class AppNavigationScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun light() = capture(ThemeMode.Light, "app_navigation_light")

  @Test fun dark() = capture(ThemeMode.Dark, "app_navigation_dark")

  @Test fun bottomTabBarLight() = captureTabBar(ThemeMode.Light, "bottom_tab_bar_light")

  @Test fun bottomTabBarDark() = captureTabBar(ThemeMode.Dark, "bottom_tab_bar_dark")

  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  @Test
  fun bottomTabBarRuDoubleFont() = captureTabBar(ThemeMode.Light, "bottom_tab_bar_ru_font_scale_2")

  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  @Test
  fun russianLight() = capture(ThemeMode.Light, "app_navigation_ru_font_scale_1")

  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  @Test
  fun russianLargeFontLight() = capture(ThemeMode.Light, "app_navigation_ru_font_scale_2")

  private fun captureTabBar(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { BottomTabBar(Destination.Home) {} } }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun capture(mode: ThemeMode, name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = mode))
    compose.setContent { AppTheme(settings.value) { AppNavigation() } }
    // The graph is drawn once DataStore reports whether onboarding is done.
    compose.waitUntil(timeoutMillis = 5_000) {
      compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().isNotEmpty()
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(settings)
  }
}
