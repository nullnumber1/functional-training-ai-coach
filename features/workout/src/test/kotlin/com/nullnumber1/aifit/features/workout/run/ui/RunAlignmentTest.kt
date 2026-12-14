package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import kotlin.math.abs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Items 3, 4 and 5 of the run screen audit: centered and evenly spaced captions and buttons. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunAlignmentTest {
  @get:Rule val compose = createComposeRule()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `en rounds label is centered on the number`() = checkRoundsCentered()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `ru rounds label is centered on the number`() = checkRoundsCentered()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large rounds label is centered on the number`() = checkRoundsCentered()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large rounds label is centered on the number`() = checkRoundsCentered()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `en block captions keep the gap and share the baseline`() = checkBlockProgress()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `ru block captions keep the gap and share the baseline`() = checkBlockProgress()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large block captions keep the gap and share the baseline`() = checkBlockProgress()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large block captions keep the gap and share the baseline`() = checkBlockProgress()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `en dialog buttons keep the gap`() = checkDialogButtons()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `ru dialog buttons keep the gap`() = checkDialogButtons()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large dialog buttons keep the gap`() = checkDialogButtons()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large dialog buttons keep the gap`() = checkDialogButtons()

  private fun checkRoundsCentered() {
    val count = 5
    renderScreen(sampleRunState().copy(canCountRounds = true, roundsCounted = count))
    // At fontScale 2 the counter can start below the viewport, which clips its bounds. The number
    // is
    // the taller of the two, so scrolling it fully into view brings the caption along.
    val numberId =
      checkNotNull(unmergedNode(plural(R.plurals.run_round_unit, count)).parent)
        .children
        .first { node ->
          node.config.getOrNull(SemanticsProperties.Text).orEmpty().any {
            it.text == count.toString()
          }
        }
        .id
    compose
      .onNode(SemanticsMatcher("rounds number") { it.id == numberId }, useUnmergedTree = true)
      .performScrollTo()
    val caption = unmergedNode(plural(R.plurals.run_round_unit, count))
    val number =
      checkNotNull(caption.parent).children.first { node -> node.id == numberId }.boundsInRoot
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(
      abs(centerY(number) - centerY(caption.boundsInRoot)) <= tolerance,
      "rounds label is not centered",
    )
  }

  private fun checkBlockProgress() {
    renderScreen(sampleRunState())
    val left = bounds(label(R.string.run_block_position, 2, 4))
    val right = bounds(plural(R.plurals.run_minutes_left, 18))
    val minGap = with(compose.density) { AppTheme.spacing.s.toPx() }
    val tolerance = with(compose.density) { 1.dp.toPx() }
    assertTrue(right.left - left.right >= minGap - 1f, "block captions are too close")
    assertTrue(
      abs(left.bottom - right.bottom) <= tolerance,
      "block captions are not bottom aligned",
    )
  }

  private fun checkDialogButtons() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface(Modifier.fillMaxWidth()) {
          RunConfirmationDialogContent(
            title = label(R.string.run_cancel_title),
            body = label(R.string.run_cancel_body),
            confirmLabel = label(R.string.run_cancel_confirm),
            onConfirm = {},
            onDismiss = {},
          )
        }
      }
    }
    compose.waitForIdle()
    val dismiss = bounds(label(R.string.run_keep_workout))
    val confirm = bounds(label(R.string.run_cancel_confirm))
    val minGap = with(compose.density) { AppTheme.spacing.s.toPx() }
    val horizontal = confirm.left - dismiss.right
    val vertical = maxOf(confirm.top - dismiss.bottom, dismiss.top - confirm.bottom)
    assertTrue(
      horizontal >= minGap - 1f || vertical >= minGap - 1f,
      "dialog buttons are too close: horizontal $horizontal px, vertical $vertical px",
    )
  }

  private fun renderScreen(state: RunUiState) {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        WorkoutRunScreen(RunScreenState.Ready(state), {}, {}, {}, {}, {}, {}, {})
      }
    }
    compose.waitForIdle()
  }

  private fun bounds(text: String): Rect =
    compose.onNodeWithText(text).fetchSemanticsNode().boundsInRoot

  /** A leaf text node, so its parent is the RoundsCounter row and its siblings are the digits. */
  private fun unmergedNode(text: String) =
    compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()

  private fun centerY(bounds: Rect): Float = (bounds.top + bounds.bottom) / 2f

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  private fun plural(resId: Int, count: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(resId, count, count)
}
