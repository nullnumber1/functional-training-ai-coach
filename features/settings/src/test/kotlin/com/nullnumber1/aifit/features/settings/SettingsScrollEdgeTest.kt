package com.nullnumber1.aifit.features.settings

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertNoFadeAtEdge
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.testing.scrollUnderTopEdge
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Scrolled Settings: content passes under the collapsed header without a hard cut, and the header
 * stays on the screen background (#655).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsScrollEdgeTest {
  @get:Rule val compose = createComposeRule()

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)
  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))

  @Before
  fun skipEntranceMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreSystemScale() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test fun `top fade meets the header at font scale one`() = checkTopFade()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `top fade meets the header at font scale two`() = checkTopFade()

  @Test fun scrolledEnFont1() = capture("settings_scrolled_en_font_1")

  @Test @Config(fontScale = 2f) fun scrolledEnFont2() = capture("settings_scrolled_en_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun scrolledRuFont1() = capture("settings_scrolled_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun scrolledRuFont2() = capture("settings_scrolled_ru_font_2")

  private fun checkTopFade() {
    render()
    compose.assertNoFadeAtEdge(SettingsTags.SCROLL, FadeEdge.Top)
    compose.assertScrollEdgeFade(SettingsTags.SCROLL, SettingsTags.TOP_BAR, FadeEdge.Top)
  }

  /** A real drag collapses the header first; then the edge below it cuts a line of content. */
  private fun capture(name: String) {
    render()
    compose.onNodeWithTag(SettingsTags.SCROLL).performTouchInput { swipeUp() }
    compose.waitForIdle()
    val target =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.settings_seed)
    compose.scrollUnderTopEdge(SettingsTags.SCROLL) {
      compose.onAllNodesWithText(target, useUnmergedTree = true).onFirst().fetchSemanticsNode()
    }
    CAPTURED_THEMES.forEach { (suffix, theme) ->
      settings.value = theme
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
    }
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun render() {
    compose.setContent {
      AppTheme(settings.value) { Surface { NoOpSettingsContent(previewSettingsUiState) } }
    }
    compose.waitForIdle()
  }

  private companion object {
    val CAPTURED_THEMES =
      listOf(
        "light" to ThemeSettings(mode = ThemeMode.Light),
        "dark" to ThemeSettings(mode = ThemeMode.Dark),
        "pure_black" to ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      )
  }
}
