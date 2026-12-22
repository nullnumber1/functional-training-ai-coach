package com.nullnumber1.aifit.features.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.FrequencyPicker
import com.nullnumber1.aifit.core.ui.component.island.IslandChoiceRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The choice rows and one plain neighbour in en and ru, both font scales and both themes. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h1800dp-xxhdpi")
class SettingsChoiceRowsScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun enFont1Light() = capture("en_font_1_light", ThemeMode.Light)

  @Test fun enFont1Dark() = capture("en_font_1_dark", ThemeMode.Dark)

  @Test @Config(fontScale = 2f) fun enFont2Light() = capture("en_font_2_light", ThemeMode.Light)

  @Test @Config(fontScale = 2f) fun enFont2Dark() = capture("en_font_2_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun ruFont1Light() = capture("ru_font_1_light", ThemeMode.Light)

  @Test
  @Config(qualifiers = "ru-w411dp-h1800dp-xxhdpi")
  fun ruFont1Dark() = capture("ru_font_1_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun ruFont2Light() = capture("ru_font_2_light", ThemeMode.Light)

  @Test
  @Config(qualifiers = "ru-w411dp-h1800dp-xxhdpi", fontScale = 2f)
  fun ruFont2Dark() = capture("ru_font_2_dark", ThemeMode.Dark)

  private fun capture(name: String, mode: ThemeMode) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          ChoiceRowsSample()
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/settings_choice_rows_$name.png")
  }
}

@Composable
private fun ChoiceRowsSample() {
  Column(
    modifier = Modifier.padding(AppTheme.spacing.l),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xl),
  ) {
    IslandGroup(title = null) {
      row("frequency") {
        IslandRow(
          headline = stringResource(R.string.settings_frequency),
          leadingContent = { SettingsRowAnchor(Icons.Default.DateRange) },
          supportingContent = {
            FrequencyPicker(
              value = 2,
              onValueChange = {},
              optionLabel = { pluralStringResource(R.plurals.settings_frequency_option, it, it) },
            )
          },
        )
      }
      row("theme") {
        IslandChoiceRow(
          leading = AppIcons.Palette,
          headline = stringResource(R.string.settings_theme),
          options = ThemeModeUi.entries,
          selected = ThemeModeUi.System,
          optionLabel = { stringResource(it.label()) },
          onSelect = {},
        )
      }
      row("language") {
        LanguageRow(AppLocaleUi.System, {})
      }
      row("neighbour") {
        IslandRow(
          headline = stringResource(R.string.settings_color_palette),
          supporting = stringResource(R.string.settings_theme_system),
          leadingContent = { SettingsRowAnchor(AppIcons.Palette) },
        )
      }
    }
  }
}

private fun ThemeModeUi.label(): Int =
  when (this) {
    ThemeModeUi.System -> R.string.settings_theme_system
    ThemeModeUi.Light -> R.string.settings_theme_light
    ThemeModeUi.Dark -> R.string.settings_theme_dark
  }
