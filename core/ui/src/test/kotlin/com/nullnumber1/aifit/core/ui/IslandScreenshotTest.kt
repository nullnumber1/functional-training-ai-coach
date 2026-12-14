package com.nullnumber1.aifit.core.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.island.ChoiceRow
import com.nullnumber1.aifit.core.ui.component.island.ContentRowsIsland
import com.nullnumber1.aifit.core.ui.component.island.IslandChoiceRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.component.island.SwitchRow
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertIslandRowAnchors
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class IslandScreenshotTest {

  @get:Rule val compose = createComposeRule()
  private val themeSettings = mutableStateOf(ThemeSettings())

  @Test fun singleRowLight() = capture(ThemeMode.Light, fourRows = false, "island_single_light")

  @Test fun singleRowDark() = capture(ThemeMode.Dark, fourRows = false, "island_single_dark")

  @Test fun groupLight() = capture(ThemeMode.Light, fourRows = true, "island_group_light")

  @Test fun groupDark() = capture(ThemeMode.Dark, fourRows = true, "island_group_dark")

  @Test fun contentRowLight() = captureContentRow(ThemeMode.Light, "island_content_row_light")

  @Test fun contentRowDark() = captureContentRow(ThemeMode.Dark, "island_content_row_dark")

  @Test
  fun anchoredChoiceRowLight() =
    captureAnchoredChoice(ThemeMode.Light, "island_choice_anchored_light")

  @Test
  fun anchoredChoiceRowDark() = captureAnchoredChoice(ThemeMode.Dark, "island_choice_anchored_dark")

  @Test
  fun `switch row toggles from both headline and supporting text`() {
    val changes = mutableListOf<Boolean>()
    compose.setContent {
      AppTheme(themeSettings.value) {
        SwitchRow(
          headline = "Reminder",
          supporting = "10 minutes before",
          checked = false,
          onCheckedChange = { changes += it },
        )
      }
    }
    compose.onNodeWithText("Reminder").performClick()
    compose.onNodeWithText("10 minutes before").performClick()
    assertEquals(listOf(true, true), changes)
  }

  @Test
  fun `four options stay visible and selectable at double font scale`() {
    val options = listOf("Sets", "AMRAP", "EMOM", "Tabata")
    val selected = mutableListOf<String>()
    compose.setContent {
      val density = LocalDensity.current.density
      CompositionLocalProvider(LocalDensity provides Density(density, fontScale = 2f)) {
        AppTheme(themeSettings.value) {
          Surface {
            ChoiceRow(
              headline = "Format",
              options = options,
              selected = "Sets",
              optionLabel = { it },
              onSelect = { selected += it },
            )
          }
        }
      }
    }
    options.forEach { compose.onNodeWithText(it).assertIsDisplayed().assertHasClickAction() }
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/choice_row_large_font_light.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
    options.drop(1).forEach { compose.onNodeWithText(it).performClick() }
    assertEquals(options.drop(1), selected)
  }

  private fun capture(mode: ThemeMode, fourRows: Boolean, name: String) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(themeSettings.value) { Surface { IslandContent(fourRows) } }
    }
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun captureContentRow(mode: ThemeMode, name: String) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(themeSettings.value) { Surface { ContentRowsIsland() } }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }

  private fun captureAnchoredChoice(mode: ThemeMode, name: String) {
    themeSettings.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(themeSettings.value) {
        Surface {
          IslandGroup(title = "Session") {
            row("frequency") {
              IslandChoiceRow(
                leading = Icons.Default.DateRange,
                headline = "Training frequency",
                options = listOf(1, 2, 3),
                selected = 2,
                optionLabel = { "$it per week" },
                onSelect = {},
              )
            }
          }
        }
      }
    }
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.assertIslandRowAnchors()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(themeSettings)
  }
}

@Composable
private fun IslandContent(fourRows: Boolean) {
  Column(Modifier.padding(AppTheme.spacing.l)) {
    IslandGroup(title = "Session") {
      row("duration") {
        IslandRow(
          headline = "Duration",
          supporting = "45 minutes",
          leading = Icons.Default.Settings,
        )
      }
      if (fourRows) {
        row("reminder") {
          SwitchRow(
            headline = "Reminder",
            supporting = "10 minutes before",
            checked = true,
            onCheckedChange = {},
          )
        }
        row("format") {
          ChoiceRow(
            headline = "Format",
            options = listOf("Sets", "AMRAP"),
            selected = "Sets",
            optionLabel = { it },
            onSelect = {},
          )
        }
        row("note") { IslandRow(headline = "Note", trailing = { Text("Add") }, onClick = {}) }
      }
    }
  }
}
