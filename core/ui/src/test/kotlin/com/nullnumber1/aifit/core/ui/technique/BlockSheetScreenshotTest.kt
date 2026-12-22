package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The shared block sheet in both languages, themes and font scales (#627). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class BlockSheetScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val theme = mutableStateOf(ThemeSettings())

  private val english =
    sheetTarget(
      sheetExercise("Back squat", sets = 4, load = Load(80.0, null, null)),
      sheetExercise("Push-up"),
    )
  private val russian =
    sheetTarget(
      sheetExercise("Приседание со штангой", sets = 4, load = Load(80.0, null, null)),
      sheetExercise(LONGEST_RU_EXERCISE),
    )

  @Test fun light() = capture(english, ThemeMode.Light, "block_sheet_light")

  @Test fun dark() = capture(english, ThemeMode.Dark, "block_sheet_dark")

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeLight() = capture(english, ThemeMode.Light, "block_sheet_large_font_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = capture(russian, ThemeMode.Light, "block_sheet_ru_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianDark() = capture(russian, ThemeMode.Dark, "block_sheet_ru_dark")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeLight() = capture(russian, ThemeMode.Light, "block_sheet_ru_large_font_light")

  @Test
  fun modalSheet() {
    theme.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(theme.value) { Surface { BlockSheetHost(english, onDismiss = {}) } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/block_sheet_modal.png")
  }

  private fun capture(target: BlockSheetTarget, mode: ThemeMode, name: String) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) { Surface { BlockSheetContent(target, onExerciseClick = {}) } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
