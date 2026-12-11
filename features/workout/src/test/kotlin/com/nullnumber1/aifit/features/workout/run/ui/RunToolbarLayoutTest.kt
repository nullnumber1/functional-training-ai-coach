package com.nullnumber1.aifit.features.workout.run.ui

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Item 1 and item 2 of the run controls audit: spacing and no clipped action labels. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class RunToolbarLayoutTest {
  @get:Rule val compose = createComposeRule()
  private var measurer: TextMeasurer? = null

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `en actions keep the minimum gap`() = checkGaps()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `ru actions keep the minimum gap`() = checkGaps()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en large actions keep the minimum gap`() = checkGaps()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru large actions keep the minimum gap`() = checkGaps()

  @Test
  @Config(sdk = [35], qualifiers = "en-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `en narrow large actions move to overflow instead of clipping`() = checkUnclipped()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h891dp-xxhdpi", fontScale = 2f)
  fun `ru narrow large actions move to overflow instead of clipping`() = checkUnclipped()

  private fun checkGaps() {
    render()
    val bounds =
      mutableListOf(compose.onNodeWithTag(RUN_START_PAUSE_TAG).fetchSemanticsNode().boundsInRoot)
    secondaryLabels().forEach { text ->
      val nodes = compose.onAllNodesWithText(text).fetchSemanticsNodes()
      if (nodes.isNotEmpty()) bounds += nodes.first().boundsInRoot
    }
    assertTrue(bounds.size >= 2, "fewer than two adjacent run controls")
    bounds.sortBy { it.left }
    val minGap = with(compose.density) { AppTheme.spacing.xs.toPx() }
    for (index in 1 until bounds.size) {
      val gap = bounds[index].left - bounds[index - 1].right
      assertTrue(gap >= minGap - 1f, "controls $index are closer than spacing.xs: $gap px")
      assertTrue(gap >= -1f, "controls $index overlap")
    }
  }

  private fun checkUnclipped() {
    render()
    val root = compose.onRoot().fetchSemanticsNode().boundsInRoot
    val hidden = mutableListOf<String>()
    secondaryLabels().forEach { text ->
      val nodes = compose.onAllNodesWithText(text).fetchSemanticsNodes()
      if (nodes.isEmpty()) {
        hidden += text
        return@forEach
      }
      val node = compose.onNodeWithText(text)
      val bounds = nodes.first().boundsInRoot
      assertTrue(bounds.left >= root.left && bounds.right <= root.right, "$text is off screen")
      val layout = textLayout(node)
      val naturalWidth =
        checkNotNull(measurer)
          .measure(AnnotatedString(text), layout.layoutInput.style)
          .size
          .width
      assertTrue(
        naturalWidth <= layout.layoutInput.constraints.maxWidth + 1f,
        "$text is clipped: needs $naturalWidth px, has ${layout.layoutInput.constraints.maxWidth} px",
      )
      assertEquals(1, layout.lineCount, "$text wraps")
    }
    if (hidden.isNotEmpty()) {
      compose.onNodeWithTag("run_toolbar_overflow").performClick()
      hidden.forEach { compose.onNodeWithText(it).assertExists() }
    }
  }

  private fun render() {
    compose.setContent {
      AppTheme {
        measurer = rememberTextMeasurer()
        Surface {
          RunToolbar(
            state = largestActions(),
            onStartPause = {},
            onNextBlock = {},
            onRoundTap = {},
            onFinish = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  /** Start/pause, add round, early finish and next block: the largest action set. */
  private fun largestActions(): RunUiState =
    sampleAmrapState().copy(canCountRounds = true, canFinishEarly = true, isLastBlock = false)

  private fun secondaryLabels(): List<String> =
    listOf(
      label(R.string.run_add_round),
      label(R.string.run_finish),
      label(R.string.run_next_block),
    )

  private fun textLayout(node: SemanticsNodeInteraction): TextLayoutResult {
    val results = mutableListOf<TextLayoutResult>()
    val laidOut =
      node.fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
    assertEquals(true, laidOut)
    return results.single()
  }

  private fun label(resId: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId)
}
