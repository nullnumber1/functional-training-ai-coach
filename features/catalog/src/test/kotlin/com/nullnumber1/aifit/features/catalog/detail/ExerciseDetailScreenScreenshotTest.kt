package com.nullnumber1.aifit.features.catalog.detail

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.model.ExerciseLevel
import com.nullnumber1.aifit.core.ui.component.AssetImage
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.assertTextWithinBounds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseDetailScreenScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun contentLight() =
    capture(sampleDetailContent, ThemeMode.Light, "exercise_detail_content_light")

  @Test
  fun contentDark() = capture(sampleDetailContent, ThemeMode.Dark, "exercise_detail_content_dark")

  @Test fun levelLight() = capture(withLevel(), ThemeMode.Light, "exercise_detail_level_light")

  @Test fun levelDark() = capture(withLevel(), ThemeMode.Dark, "exercise_detail_level_dark")

  @Test
  fun customLight() = capture(sampleCustomContent, ThemeMode.Light, "exercise_detail_custom_light")

  @Test
  fun customDark() = capture(sampleCustomContent, ThemeMode.Dark, "exercise_detail_custom_dark")

  @Test
  fun singlePointLight() =
    capture(singlePoint(), ThemeMode.Light, "exercise_detail_single_point_light")

  @Test
  fun singlePointDark() =
    capture(singlePoint(), ThemeMode.Dark, "exercise_detail_single_point_dark")

  @Test
  fun loadingLight() =
    capture(ExerciseDetailUiState.Loading, ThemeMode.Light, "exercise_detail_loading_light")

  @Test
  fun loadingDark() =
    capture(ExerciseDetailUiState.Loading, ThemeMode.Dark, "exercise_detail_loading_dark")

  @Test
  fun noMusclesLight() = capture(noMuscles(), ThemeMode.Light, "exercise_detail_no_muscles_light")

  @Test
  fun noMusclesDark() = capture(noMuscles(), ThemeMode.Dark, "exercise_detail_no_muscles_dark")

  @Test
  fun errorLight() =
    capture(ExerciseDetailUiState.Error, ThemeMode.Light, "exercise_detail_error_light")

  @Test
  fun errorDark() =
    capture(ExerciseDetailUiState.Error, ThemeMode.Dark, "exercise_detail_error_dark")

  @Test
  fun notFoundLight() =
    capture(ExerciseDetailUiState.NotFound, ThemeMode.Light, "exercise_detail_not_found_light")

  @Test
  fun notFoundDark() =
    capture(ExerciseDetailUiState.NotFound, ThemeMode.Dark, "exercise_detail_not_found_dark")

  @Test
  fun withImagesLight() =
    capture(withImages(), ThemeMode.Light, "exercise_detail_with_images_light")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun largeFontLight() =
    capture(sampleDetailContent, ThemeMode.Light, "exercise_detail_large_font_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russianLight() = captureRussian(ThemeMode.Light, "exercise_detail_ru_light")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFontLight() =
    captureRussian(ThemeMode.Light, "exercise_detail_ru_large_font_light")

  private fun captureRussian(mode: ThemeMode, name: String) {
    capture(sampleDetailContent, mode, name)
    assertTextWithinBounds(compose)
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h1400dp-xxhdpi")
  fun tallContentLight() =
    capture(sampleDetailContent, ThemeMode.Light, "exercise_detail_tall_content_light")

  @Test
  fun assetImageMissingPath() {
    compose.setContent {
      AppTheme {
        Surface {
          AssetImage(
            path = "missing.png",
            contentDescription = null,
            modifier = Modifier.fillMaxWidth().height(AppTheme.sizes.emptyStateIcon * 2),
          )
        }
      }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/exercise_asset_image_missing.png")
  }

  private fun withLevel() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(level = ExerciseLevel.Expert),
    )

  private fun singlePoint() =
    sampleDetailContent.copy(topKg = listOf(ChartPoint("Dec 12", 65f)), lastSessions = emptyList())

  private fun noMuscles() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(muscles = emptyList()),
    )

  private fun withImages() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(images = listOf("missing.png")),
    )

  private fun capture(state: ExerciseDetailUiState, mode: ThemeMode, name: String) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) { Surface { ExerciseDetailScreen(state, {}, {}) } }
    }
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }
}
