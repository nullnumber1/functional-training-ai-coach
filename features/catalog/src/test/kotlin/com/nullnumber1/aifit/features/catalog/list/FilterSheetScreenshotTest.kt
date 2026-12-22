package com.nullnumber1.aifit.features.catalog.list

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.assertTextWithinBounds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The filter sheet in both locales, at normal and double font size and in both themes. Each state
 * is its own test so one recording run covers every golden: no filters and two filters.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = EN_QUALIFIERS)
class FilterSheetScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test fun englishLightNoFilters() = noFilters("light", ThemeMode.Light)

  @Test fun englishLightTwoFilters() = twoFilters("light", ThemeMode.Light)

  @Test fun englishDarkNoFilters() = noFilters("dark", ThemeMode.Dark)

  @Test fun englishDarkTwoFilters() = twoFilters("dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun englishLargeFontLightNoFilters() = noFilters("large_font_light", ThemeMode.Light)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun englishLargeFontLightTwoFilters() = twoFilters("large_font_light", ThemeMode.Light)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun englishLargeFontDarkNoFilters() = noFilters("large_font_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = EN_QUALIFIERS, fontScale = 2f)
  fun englishLargeFontDarkTwoFilters() = twoFilters("large_font_dark", ThemeMode.Dark)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun russianLightNoFilters() = noFilters("ru_light", ThemeMode.Light, checkTextBounds = true)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun russianLightTwoFilters() = twoFilters("ru_light", ThemeMode.Light, checkTextBounds = true)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun russianDarkNoFilters() = noFilters("ru_dark", ThemeMode.Dark, checkTextBounds = true)

  @Test
  @Config(qualifiers = RU_QUALIFIERS)
  fun russianDarkTwoFilters() = twoFilters("ru_dark", ThemeMode.Dark, checkTextBounds = true)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun russianLargeFontLightNoFilters() =
    noFilters("ru_large_font_light", ThemeMode.Light, checkTextBounds = true)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun russianLargeFontLightTwoFilters() =
    twoFilters("ru_large_font_light", ThemeMode.Light, checkTextBounds = true)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun russianLargeFontDarkNoFilters() =
    noFilters("ru_large_font_dark", ThemeMode.Dark, checkTextBounds = true)

  @Test
  @Config(qualifiers = RU_QUALIFIERS, fontScale = 2f)
  fun russianLargeFontDarkTwoFilters() =
    twoFilters("ru_large_font_dark", ThemeMode.Dark, checkTextBounds = true)

  private fun noFilters(suffix: String, mode: ThemeMode, checkTextBounds: Boolean = false) =
    capture("catalog_filter_sheet_empty_$suffix", CatalogFilter(), mode, checkTextBounds)

  private fun twoFilters(suffix: String, mode: ThemeMode, checkTextBounds: Boolean = false) =
    capture(
      "catalog_filter_sheet_$suffix",
      CatalogFilter(
        patterns = setOf(MovementPattern.Squat),
        equipment = setOf(Equipment.Barbell),
      ),
      mode,
      checkTextBounds,
    )

  private fun capture(
    name: String,
    filter: CatalogFilter,
    mode: ThemeMode,
    checkTextBounds: Boolean,
  ) {
    val theme = mutableStateOf(ThemeSettings(mode = mode))
    // Every option has a count: a stray zero would read as the header badge this ticket removes.
    val patternCounts = MovementPattern.entries.associateWith { 4 }
    val equipmentCounts = Equipment.entries.associateWith { 2 }
    compose.setContent {
      AppTheme(theme.value) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surfaceContainerLow) {
          FilterSheetContent(
            filter,
            patternCounts,
            equipmentCounts,
            {},
            {},
            {},
          )
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    if (checkTextBounds) assertTextWithinBounds(compose)
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}

private const val EN_QUALIFIERS = "en-w411dp-h891dp-xxhdpi"
private const val RU_QUALIFIERS = "ru-w411dp-h891dp-xxhdpi"
