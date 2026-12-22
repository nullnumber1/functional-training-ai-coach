package com.nullnumber1.aifit.features.checkin.today

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.ui.testing.FadeEdge
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.testing.assertScrollEdgeFade
import com.nullnumber1.aifit.core.ui.testing.scrollUnderTopEdge
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The Today viewport ends over the pinned actions at every font scale. The content is longer than
 * the window, so the bottom edge really is faded when the check runs.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi")
class TodayFadeEdgeTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(fontScale = 1f)
  fun `bottom fade meets the pinned actions at font scale one`() = checkBottomFade()

  @Test
  @Config(fontScale = 2f)
  fun `bottom fade meets the pinned actions at font scale two`() = checkBottomFade()

  private fun checkBottomFade() {
    compose.setContent {
      AppTheme { Surface { TodayScreen(ready(), {}, {}, {}, {}, {}) } }
    }
    compose.waitForIdle()
    compose.assertScrollEdgeFade(TodayActionTags.SCROLL, TodayActionTags.PINNED, FadeEdge.Bottom)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi", fontScale = 1f)
  fun scrolledEnFont1() = captureScrolled("today_scrolled_en_font_1")

  @Test
  @Config(qualifiers = "en-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun scrolledEnFont2() = captureScrolled("today_scrolled_en_font_2")

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi", fontScale = 1f)
  fun scrolledRuFont1() = captureScrolled("today_scrolled_ru_font_1")

  @Test
  @Config(qualifiers = "ru-w411dp-h700dp-xxhdpi", fontScale = 2f)
  fun scrolledRuFont2() = captureScrolled("today_scrolled_ru_font_2")

  /** Content under the top edge in every background the fade has to end in (#640). */
  private fun captureScrolled(name: String) {
    val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(settings.value) { Surface { TodayScreen(ready(), {}, {}, {}, {}, {}) } }
    }
    compose.scrollUnderTopEdge(TodayActionTags.SCROLL) {
      compose
        .onAllNodes(hasTestTag(BlockRowTags.ROOT), useUnmergedTree = true)[0]
        .fetchSemanticsNode()
    }
    listOf(
        "light" to ThemeSettings(mode = ThemeMode.Light),
        "dark" to ThemeSettings(mode = ThemeMode.Dark),
        "pure_black" to ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
      )
      .forEach { (suffix, theme) ->
        settings.value = theme
        compose.waitForIdle()
        compose.assertScreenLayout()
        compose.assertContrastGuard()
        compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
      }
    compose.assertContrastGuardAcrossThemes(settings)
  }

  private fun ready() =
    TodayUiState.Ready(
      next =
        NextWorkoutUi(
          id = "synthetic",
          title = "Full body strength with a title long enough to wrap",
          estimatedMinutes = 45,
          blocks =
            List(10) { index ->
              BlockLine(
                BlockKind.entries[index % BlockKind.entries.size],
                BlockFormat.Flow,
                index + 1,
              )
            },
          inProgress = false,
        ),
      daysSinceLast = 3,
      generating = false,
      error = null,
    )
}
