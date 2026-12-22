package com.nullnumber1.aifit.core.ui.technique

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.component.SheetSnackbarHost
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertLayoutInvariants
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The shared technique sheet keeps its body and contrast on both themes and font scales. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class TechniqueSheetScreenshotTest {
  @get:Rule val compose = createComposeRule()
  private val theme = mutableStateOf(ThemeSettings())

  @Test fun light() = capture(ThemeMode.Light, "technique_sheet_light")

  @Test fun dark() = capture(ThemeMode.Dark, "technique_sheet_dark")

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeLight() = capture(ThemeMode.Light, "technique_sheet_large_font_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = captureRu(ThemeMode.Light, "technique_sheet_ru_light")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianLargeLight() = captureRu(ThemeMode.Light, "technique_sheet_ru_large_font_light")

  @Test
  fun modalSheet() {
    theme.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(theme.value) { TechniqueSheet("Back squat", emptyList(), steps, onDismiss = {}) }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/technique_sheet_modal.png")
  }

  @Test
  fun hostedSheet() {
    theme.value = ThemeSettings(mode = ThemeMode.Light)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          TechniqueSheetHost(
            target = TechniqueSheetTarget(TechniqueContent("Back squat", emptyList(), steps)),
            onDismiss = {},
          )
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/technique_sheet_host.png")
  }

  @Test
  fun infoButton() {
    compose.setContent { AppTheme { Surface { TechniqueInfoButton("Back squat", {}) } } }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/technique_info_button.png")
  }

  @Test fun nameLinkLight() = captureNameLink(ThemeMode.Light, "technique_name_link_light")

  @Test fun nameLinkDark() = captureNameLink(ThemeMode.Dark, "technique_name_link_dark")

  @Test
  fun snackbarHost() {
    compose.setContent {
      AppTheme { Surface { SheetSnackbarHost(SnackbarHostState()) { Text("Sheet body") } } }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.onRoot().captureRoboImage("src/test/screenshots/technique_snackbar_host.png")
  }

  private fun captureNameLink(mode: ThemeMode, name: String) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) {
        Surface { TechniqueNameLink("Back squat", {}, MaterialTheme.typography.titleMedium) }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertLayoutInvariants(compose.onRoot(), exerciseNames = setOf("Back squat"))
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  private fun capture(mode: ThemeMode, name: String) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          TechniqueSheetContent("Back squat", emptyList(), steps)
        }
      }
    }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }

  /** An empty Russian sheet exercises the moved localized image and empty-state strings. */
  private fun captureRu(mode: ThemeMode, name: String) {
    theme.value = ThemeSettings(mode = mode)
    compose.setContent {
      AppTheme(theme.value) {
        Surface {
          TechniqueSheetContent(
            "Трастеры",
            listOf("missing.png"),
            emptyList(),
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

  private val steps = listOf("Brace your core before the descent.", "Descend below parallel.")
}
