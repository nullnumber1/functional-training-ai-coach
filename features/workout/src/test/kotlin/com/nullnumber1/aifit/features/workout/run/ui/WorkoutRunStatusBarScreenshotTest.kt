package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.roundToInt
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Scrolled goldens with a simulated status bar inset. The phase background may stay full-bleed, but
 * the scroll viewport is clipped at the inset, so the strip that holds the clock and status icons
 * keeps the plain phase colour in both themes and on the metcon background. Robolectric has no
 * system bars, so the inset is supplied explicitly.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
class WorkoutRunStatusBarScreenshotTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun scrolledLight() = capture(ThemeMode.Light, sampleRunState(), "run_scrolled_status_bar_light")

  @Test
  fun scrolledDark() = capture(ThemeMode.Dark, sampleRunState(), "run_scrolled_status_bar_dark")

  @Test
  fun scrolledMetconLight() =
    capture(ThemeMode.Light, sampleAmrapState(), "run_scrolled_status_bar_metcon_light")

  private fun capture(mode: ThemeMode, state: RunUiState, name: String) {
    val statusBarPx = with(compose.density) { SCROLLED_STATUS_BAR_DP.dp.toPx().roundToInt() }
    val scrollState = ScrollState(0)
    compose.setContent {
      DeviceConfigurationOverride(
        DeviceConfigurationOverride.WindowInsets(
          WindowInsetsCompat.Builder()
            .setInsets(
              WindowInsetsCompat.Type.statusBars(),
              Insets.of(0, statusBarPx, 0, 0),
            )
            .build(),
        ),
      ) {
        AppTheme(ThemeSettings(mode = mode)) {
          WorkoutRunScreenContent(
            state,
            {},
            {},
            {},
            {},
            {},
            {},
            scrollState = scrollState,
          )
        }
      }
    }
    compose.waitForIdle()
    runBlocking { scrollState.scrollTo(scrollState.maxValue) }
    compose.waitForIdle()
    // DeviceConfigurationOverride adds its own root; capture the inner one that holds the screen.
    compose.onAllNodes(isRoot())[1].captureRoboImage("src/test/screenshots/$name.png")
  }
}

private const val SCROLLED_STATUS_BAR_DP = 48
