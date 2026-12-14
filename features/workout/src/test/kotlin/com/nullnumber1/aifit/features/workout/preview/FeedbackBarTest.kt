package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.LoadingDotsTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FeedbackBarTest {
  private val dispatcher = StandardTestDispatcher()

  @get:Rule val compose = createComposeRule(ComposeUiTestConfig(effectContext = dispatcher))

  @Test
  fun `rework shows a caption and elapsed seconds on virtual time`() {
    // One clock drives both the ticking effect and the elapsed value: no sleeps, no wall time.
    val source = ElapsedTimeSource { dispatcher.scheduler.currentTime * 1_000_000 }
    render(reworking = true, timeSource = source)

    compose.onNodeWithText(label(R.string.preview_reworking)).assertIsDisplayed()
    compose.onNodeWithText(pluralLabel(R.plurals.preview_rework_elapsed, 0)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.preview_rework_late)).assertDoesNotExist()

    advance(9_000)
    compose.onNodeWithText(pluralLabel(R.plurals.preview_rework_elapsed, 9)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.preview_reworking)).assertIsDisplayed()

    advance(1_000)
    compose.onNodeWithText(pluralLabel(R.plurals.preview_rework_elapsed, 10)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.preview_rework_late)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.preview_reworking)).assertDoesNotExist()

    advance(2_000)
    compose.onNodeWithText(pluralLabel(R.plurals.preview_rework_elapsed, 12)).assertIsDisplayed()
  }

  @Test
  fun `a second rework starts from zero with the normal caption`() {
    // One composition for both requests: a stale elapsed value here is a user-visible bug.
    val reworking = mutableStateOf(true)
    val source = ElapsedTimeSource { dispatcher.scheduler.currentTime * 1_000_000 }
    compose.setContent {
      AppTheme {
        Surface {
          FeedbackBar(
            feedback = "Make the metcon harder",
            reworking = reworking.value,
            error = null,
            confirmError = false,
            onFeedbackChange = {},
            onRework = {},
            onDismissConfirmError = {},
            timeSource = source,
          )
        }
      }
    }
    compose.waitForIdle()
    advance(12_000)
    compose.onNodeWithText(pluralLabel(R.plurals.preview_rework_elapsed, 12)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.preview_rework_late)).assertIsDisplayed()

    reworking.value = false
    compose.waitForIdle()
    reworking.value = true
    compose.waitForIdle()

    // Synchronously at the second press, before the first one-second tick.
    compose.onNodeWithText(pluralLabel(R.plurals.preview_rework_elapsed, 0)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.preview_reworking)).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.preview_rework_late)).assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `animated dots follow the last word of a wrapped caption`() {
    val caption = label(R.string.preview_reworking)
    render(reworking = true)
    compose.waitForIdle()
    assertTrue(layoutOf(caption).lineCount >= 2, "the caption does not wrap")

    assertDotsFollowLastWord(caption, "wrapped caption")
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `dots stay with the last word across narrow widths in English`() =
    sweepWidths(label(R.string.preview_reworking))

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `dots stay with the last word across narrow widths in Russian`() =
    sweepWidths(label(R.string.preview_reworking))

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `dots keep their reserved slot through the animation`() {
    val caption = label(R.string.preview_reworking)
    val source = ElapsedTimeSource { dispatcher.scheduler.currentTime * 1_000_000 }
    render(reworking = true, timeSource = source)
    compose.waitForIdle()

    fun snapshot(): Triple<Int, Float, Float> {
      val text = compose.onNodeWithText(caption, useUnmergedTree = true).fetchSemanticsNode()
      val layout = layoutOf(caption)
      val lastLine = layout.lineCount - 1
      val lastGlyph = checkNotNull(layout.getBoundingBox(caption.length - 1))
      val dots =
        compose.onNodeWithTag(LoadingDotsTags.ROOT, useUnmergedTree = true).fetchSemanticsNode()
      val gap = dots.boundsInRoot.left - (text.boundsInRoot.left + lastGlyph.right)
      assertTrue(
        abs(gap) <= with(compose.density) { 8.dp.toPx() },
        "dots are outside the caption's reserved space: $gap px",
      )
      return Triple(layout.lineCount, layout.getLineRight(lastLine), dots.boundsInRoot.width)
    }

    val start = snapshot()
    advance(600)
    assertEquals(start, snapshot())
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `Russian rework progress at normal font`() {
    renderRussian()
    compose.onRoot().captureRoboImage("src/test/screenshots/feedback_bar_reworking_ru_light.png")
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `Russian rework progress at double font`() {
    renderRussian()
    compose
      .onRoot()
      .captureRoboImage("src/test/screenshots/feedback_bar_reworking_ru_large_font_light.png")
  }

  @Test
  fun `dictation is inert and labelled Dictate during a rework`() {
    var dictated = 0
    // The host can still report Busy while it transitions; a rework must not speak as dictation.
    render(
      reworking = true,
      dictationButton = DictationButtonState.Busy,
      onDictate = { dictated++ },
    )

    val dictate = compose.onNodeWithContentDescription(label(CoreUiR.string.dictation_button_start))
    dictate.assertIsNotEnabled()
    dictate.performClick()
    compose
      .onNodeWithContentDescription(label(CoreUiR.string.dictation_button_busy))
      .assertDoesNotExist()
    assertEquals(0, dictated)
  }

  @Test
  fun `real dictation keeps its busy label outside a rework`() {
    render(reworking = false, dictationButton = DictationButtonState.Busy)

    compose
      .onNodeWithContentDescription(label(CoreUiR.string.dictation_button_busy))
      .assertIsNotEnabled()
  }

  @Test
  fun `a running rework offers Cancel and reports the tap to the host`() {
    var cancelled = 0
    compose.setContent {
      AppTheme {
        Surface {
          FeedbackBar(
            feedback = "Make the metcon harder",
            reworking = true,
            error = null,
            confirmError = false,
            onFeedbackChange = {},
            onRework = {},
            onDismissConfirmError = {},
            onCancel = { cancelled++ },
          )
        }
      }
    }

    compose.onNodeWithTag(FeedbackBarTags.CANCEL).assertIsDisplayed()
    compose.onNodeWithText(label(R.string.preview_rework_cancel)).performClick()
    assertEquals(1, cancelled)
  }

  private fun renderRussian() {
    compose.setContent {
      AppTheme {
        Surface(Modifier.fillMaxWidth()) {
          FeedbackBar(
            feedback = "Сделать меткон сложнее и увеличить вес в основных подходах",
            reworking = true,
            error = null,
            confirmError = false,
            onFeedbackChange = {},
            onRework = {},
            onDismissConfirmError = {},
            timeSource = ElapsedTimeSource { 0L },
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun render(
    reworking: Boolean,
    dictationButton: DictationButtonState = DictationButtonState.Idle,
    onDictate: () -> Unit = {},
    timeSource: TimeSource.WithComparableMarks = ElapsedTimeSource { 0L },
  ) {
    compose.setContent {
      AppTheme {
        Surface {
          FeedbackBar(
            feedback = "Make the metcon harder",
            reworking = reworking,
            error = null,
            confirmError = false,
            onFeedbackChange = {},
            onRework = {},
            onDismissConfirmError = {},
            onDictate = onDictate,
            dictationButton = dictationButton,
            timeSource = timeSource,
          )
        }
      }
    }
  }

  private fun advance(millis: Long) {
    dispatcher.scheduler.advanceTimeBy(millis)
    dispatcher.scheduler.runCurrent()
    compose.waitForIdle()
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private fun pluralLabel(resId: Int, count: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(resId, count, count)

  private fun layoutOf(caption: String): TextLayoutResult {
    val node = compose.onAllNodesWithText(caption, useUnmergedTree = true)[0].fetchSemanticsNode()
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
      "no text layout for $caption",
    )
    return layouts.single()
  }

  /**
   * The dots must sit next to the last glyph and on that glyph's line, not on a line of their own.
   */
  private fun assertDotsFollowLastWord(caption: String, context: String) {
    val text = compose.onNodeWithText(caption, useUnmergedTree = true).fetchSemanticsNode()
    val layout = layoutOf(caption)
    val lastLine = layout.lineCount - 1
    val lastGlyph = checkNotNull(layout.getBoundingBox(caption.length - 1))
    val dots =
      compose.onNodeWithTag(LoadingDotsTags.ROOT, useUnmergedTree = true).fetchSemanticsNode()
    val gap = dots.boundsInRoot.left - (text.boundsInRoot.left + lastGlyph.right)
    assertTrue(
      abs(gap) <= with(compose.density) { 8.dp.toPx() },
      "dots are $gap px from the last glyph: $context",
    )
    val baseline = text.boundsInRoot.top + layout.getLineBaseline(lastLine)
    assertTrue(
      abs(dots.boundsInRoot.bottom - baseline) <= with(compose.density) { 1.dp.toPx() },
      "dots do not share the last text line: $context",
    )
  }

  private fun sweepWidths(caption: String) {
    val width = mutableStateOf(200.dp)
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(width.value)) {
            FeedbackBar(
              feedback = "Make the metcon harder",
              reworking = true,
              error = null,
              confirmError = false,
              onFeedbackChange = {},
              onRework = {},
              onDismissConfirmError = {},
            )
          }
        }
      }
    }
    compose.waitForIdle()
    for (value in 200..360 step 8) {
      width.value = value.dp
      compose.waitForIdle()
      assertDotsFollowLastWord(caption, "width $value dp")
    }
  }
}
