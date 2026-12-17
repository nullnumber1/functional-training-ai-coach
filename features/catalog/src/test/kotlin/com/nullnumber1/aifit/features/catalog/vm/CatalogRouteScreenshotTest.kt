package com.nullnumber1.aifit.features.catalog.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.testing.assertAllTextFromResources
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CatalogRouteScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-rXA-w411dp-h891dp-xxhdpi")
  fun `all visible texts come from resources`() {
    val viewModel =
      CatalogViewModel(
        FakeCatalog(),
        FakeEquipment(),
        FakeWorkouts(listOf(generated())),
        FakeConfirmer(),
      )
    compose.setContent { AppTheme { Surface { CatalogRoute(viewModel, onOpen = {}) } } }
    compose.waitForIdle()

    assertAllTextFromResources(
      compose,
      allow = { text ->
        // Synthetic rows, one proposal and the row/filter counts from the preview fixtures.
        text in
          setOf(
            "Back squat",
            "Goblet squat",
            "Ring dip",
            "Bird dog",
            "Opposite arm and leg reach.",
            "4",
            "1",
          )
      },
    )
  }

  @Test
  fun catalogRoute() {
    val viewModel =
      CatalogViewModel(
        FakeCatalog(),
        FakeEquipment(),
        FakeWorkouts(listOf(generated())),
        FakeConfirmer(),
      )
    capture("catalog_route_light") { CatalogRoute(viewModel, onOpen = {}) }
  }

  @Test
  fun exerciseDetailRoute() {
    val record = completed("w1", "2026-12-05T12:00:00Z", SetLog(0, 0, 0, 60.0, 5, null, true))
    // A titleless synthetic plan keeps this preview golden on its original caption layout.
    val titleless = record.copy(plan = record.plan.copy(title = ""))
    val viewModel =
      ExerciseDetailViewModel(
        "squat",
        FakeCatalog(),
        FakeWorkouts(listOf(titleless)),
        catalogZone,
      )
    capture("exercise_detail_route_light") { ExerciseDetailRoute(viewModel, onBack = {}) }
  }

  private fun capture(name: String, content: @Composable () -> Unit) {
    val theme = mutableStateOf(ThemeSettings())
    compose.setContent { AppTheme(theme.value) { Surface(content = content) } }
    compose.waitForIdle()
    compose.assertScreenLayout()
    compose.assertContrastGuard()
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
