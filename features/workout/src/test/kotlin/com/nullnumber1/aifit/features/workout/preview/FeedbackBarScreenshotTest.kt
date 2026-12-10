package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import android.provider.Settings
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.LoadingDotsTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustSheetContent
import com.nullnumber1.aifit.features.workout.run.vm.RunAdjustments
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FeedbackBarScreenshotTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val originalScale = animatorDurationScale(resolver)

  // One virtual clock drives the ticking effect and the caption; no wall-clock waiting.
  private val timeSource = ElapsedTimeSource { dispatcher.scheduler.currentTime * 1_000_000L }

  @Before
  fun pinMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun restoreMotion() {
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, originalScale)
  }

  @Test
  fun reworkingEarlyLight() =
    captureBar(ThemeMode.Light, "feedback_bar_reworking_early_light", 5, late = false)

  @Test
  fun reworkingLateLight() =
    captureBar(ThemeMode.Light, "feedback_bar_reworking_late_light", 12, late = true)

  @Test
  fun reworkingLateDark() =
    captureBar(ThemeMode.Dark, "feedback_bar_reworking_late_dark", 12, late = true)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun reworkingLateLargeFontLight() =
    captureBar(ThemeMode.Light, "feedback_bar_reworking_late_large_font_light", 12, late = true)

  @Test
  fun adjustReworkingLight() =
    captureSheet(ThemeMode.Light, "run_adjust_reworking_light", 12, late = true)

  @Test
  fun adjustReworkingDark() =
    captureSheet(ThemeMode.Dark, "run_adjust_reworking_dark", 12, late = true)

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun adjustReworkingLargeFontLight() =
    captureSheet(ThemeMode.Light, "run_adjust_reworking_large_font_light", 12, late = true)

  private fun captureBar(mode: ThemeMode, name: String, seconds: Int, late: Boolean) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          FeedbackBar(
            feedback = "Make the metcon harder",
            reworking = true,
            error = null,
            confirmError = false,
            onFeedbackChange = {},
            onRework = {},
            onDismissConfirmError = {},
            dictationButton = DictationButtonState.Busy,
            timeSource = timeSource,
          )
        }
      }
    }
    capture(name, seconds, late)
  }

  private fun captureSheet(mode: ThemeMode, name: String, seconds: Int, late: Boolean) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = mode)) {
        Surface {
          RunAdjustSheetContent(
            RunAdjustments(
              feedback = "Make the metcon harder",
              reworking = true,
              dictationButton = DictationButtonState.Busy,
            ),
            {},
            SnackbarHostState(),
            timeSource,
          )
        }
      }
    }
    capture(name, seconds, late)
  }

  private fun capture(name: String, seconds: Int, late: Boolean) {
    // Apply the composition and mark the start at zero, then advance virtual time to the caption
    // under test; the dots are pinned by pinMotion().
    compose.waitForIdle()
    dispatcher.scheduler.runCurrent()
    dispatcher.scheduler.advanceTimeBy(seconds * 1_000L)
    dispatcher.scheduler.runCurrent()
    compose.waitForIdle()

    // The golden must capture the intended caption, not the initial "0 s" frame.
    val captionText = label(if (late) R.string.preview_rework_late else R.string.preview_reworking)
    compose.onNodeWithText(captionText).assertIsDisplayed()
    compose
      .onNodeWithText(pluralLabel(R.plurals.preview_rework_elapsed, seconds))
      .assertIsDisplayed()

    // A wrapped caption must not squeeze the progress dots away or look like an ellipsis glyph.
    val dots =
      compose.onNodeWithTag(LoadingDotsTags.ROOT, useUnmergedTree = true).fetchSemanticsNode()
    val caption = compose.onNodeWithText(captionText, useUnmergedTree = true).fetchSemanticsNode()
    assertTrue(dots.boundsInRoot.width > 0f, "progress dots have zero width at large fonts")
    val gap = dots.boundsInRoot.left - caption.boundsInRoot.right
    val minGap = with(compose.density) { AppTheme.spacing.xs.toPx() }
    assertTrue(gap >= minGap - 1f, "progress dots are closer than the caption's spacing gap")
    compose.onRoot().captureRoboImage("src/test/screenshots/$name.png")
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private fun pluralLabel(resId: Int, count: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(resId, count, count)
}
