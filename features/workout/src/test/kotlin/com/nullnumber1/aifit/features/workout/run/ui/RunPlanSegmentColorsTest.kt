package com.nullnumber1.aifit.features.workout.run.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuard
import com.nullnumber1.aifit.core.ui.testing.assertContrastGuardAcrossThemes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import kotlin.math.roundToInt
import kotlin.test.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A planned set is an island on the phase-tinted run screen: its container must stay visible on
 * every phase background, and its text must keep WCAG contrast.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunPlanSegmentColorsTest {
  @get:Rule val compose = createComposeRule()

  private val settings = mutableStateOf(ThemeSettings(mode = ThemeMode.Light))
  private var phase by mutableStateOf(RunPhase.Ready)

  private val themes =
    listOf(
      "light" to ThemeSettings(mode = ThemeMode.Light),
      "dark" to ThemeSettings(mode = ThemeMode.Dark),
      "pure black" to ThemeSettings(mode = ThemeMode.Dark, pureBlack = true),
    )

  @Test
  fun `set segment differs from every phase background in every theme`() {
    render()
    themes.forEach { (themeName, theme) ->
      settings.value = theme
      RunPhase.entries.forEach { current ->
        phase = current
        compose.waitForIdle()
        assertSegmentStandsOut(current, themeName)
      }
    }
  }

  @Test
  fun `set segment text keeps its contrast in every phase and theme`() {
    render()
    RunPhase.entries.forEach { current ->
      phase = current
      themes.forEach { (_, theme) ->
        settings.value = theme
        compose.waitForIdle()
        compose.assertContrastGuard()
      }
      // Extended variants (pure black and one Vibrant seed in both modes) are driven through the
      // same state so every phase is measured, not only the last one.
      compose.assertContrastGuardAcrossThemes(settings)
    }
  }

  /**
   * Samples the drawn pixels instead of the declared role, so the check covers the composable: the
   * middle of the segment's top padding is the container fill, the root edge at the same height is
   * the phase background.
   */
  private fun assertSegmentStandsOut(phase: RunPhase, theme: String) {
    val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
    val bounds =
      compose
        .onAllNodesWithTag("$RUN_PLAN_SET_TAG:0:0", useUnmergedTree = true)[0]
        .fetchSemanticsNode()
        .boundsInRoot
    val y = (bounds.top + SAMPLE_INSET_PX).roundToInt()
    val inside = Color(bitmap.getPixel(bounds.center.x.roundToInt(), y))
    val outside = Color(bitmap.getPixel(SAMPLE_INSET_PX, y))
    assertNotEquals(outside, inside, "set segment blends into the $phase background in $theme")
  }

  private fun render() {
    compose.setContent {
      AppTheme(settings.value) {
        PhaseBackground(phase, Modifier.fillMaxSize()) {
          RunPlanList(
            sampleBlock().items.map { it.copy(item = it.item.copy(restSec = 90)) },
            Modifier.padding(AppTheme.spacing.l),
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private companion object {
    /** Inside the segment's padding and inside the root's horizontal margin, in pixels. */
    const val SAMPLE_INSET_PX = 4
  }
}
