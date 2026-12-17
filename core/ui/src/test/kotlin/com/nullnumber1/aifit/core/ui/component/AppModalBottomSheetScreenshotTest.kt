package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.R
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

/** The shared modal sheet keeps its body inside the window on both themes and font scales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class AppModalBottomSheetScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val theme = mutableStateOf(ThemeSettings())

  @Test fun light() = capture(ThemeMode.Light, "app_modal_sheet_light")

  @Test fun dark() = capture(ThemeMode.Dark, "app_modal_sheet_dark")

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeLight() = capture(ThemeMode.Light, "app_modal_sheet_large_font_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = capture(ThemeMode.Light, "app_modal_sheet_ru_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeLight() = capture(ThemeMode.Light, "app_modal_sheet_ru_large_font_light")

  private fun capture(mode: ThemeMode, name: String) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) {
        AppModalBottomSheet(onDismissRequest = {}) {
          Text(
            stringResource(R.string.modal_sheet_sample_title),
            style = MaterialTheme.typography.titleLarge,
          )
          Text(
            stringResource(R.string.modal_sheet_sample_text),
            style = MaterialTheme.typography.bodyMedium,
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
