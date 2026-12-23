package com.nullnumber1.aifit.features.catalog.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.catalog.detail.DETAIL_SESSION_ROW_TAG
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Free runs with and without a log, and a run from the coach with its own title (#680). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseDetailFreeRunScreenshotTest {
  @get:Rule val compose = createComposeRule()

  @Test fun english() = capture("exercise_detail_free_run_en_fs1")

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun englishDoubleFont() = capture("exercise_detail_free_run_en_fs2")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun russian() = capture("exercise_detail_free_run_ru_fs1")

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun russianDoubleFont() = capture("exercise_detail_free_run_ru_fs2")

  private fun capture(name: String) {
    val records =
      listOf(
        runRecord("logged", day = 18, log = runLog),
        runRecord("unlogged", day = 15),
        runRecord("coach", day = 12, title = "Easy river run"),
      )
    val viewModel =
      ExerciseDetailViewModel(OUTDOOR_RUN, runCatalog(), FakeWorkouts(records), catalogZone)
    val theme = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
    compose.setContent {
      AppTheme(theme.value) { Surface { ExerciseDetailRoute(viewModel, onBack = {}) } }
    }
    compose.waitForIdle()
    // The list is below the fold at the double font.
    compose.onNodeWithTag("$DETAIL_SESSION_ROW_TAG:2").performScrollTo()
    for ((mode, suffix) in listOf(ThemeMode.Light to "light", ThemeMode.Dark to "dark")) {
      theme.value = ThemeSettings(mode = mode)
      compose.waitForIdle()
      compose.assertScreenLayout()
      compose.assertContrastGuard()
      compose.onRoot().captureRoboImage("src/test/screenshots/${name}_$suffix.png")
    }
    compose.assertContrastGuardAcrossThemes(theme)
  }
}
