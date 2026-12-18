package com.nullnumber1.aifit.features.checkin.generation

import android.content.Context
import android.provider.Settings
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ui.component.LoadingDotsTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.R
import kotlin.test.assertFailsWith
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class GenerationProgressTest {

  @get:Rule val compose = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()
  private val originalScale = animatorDurationScale(context.contentResolver)

  @Before
  fun pinMotion() {
    Settings.Global.putFloat(
      context.contentResolver,
      Settings.Global.ANIMATOR_DURATION_SCALE,
      0f,
    )
  }

  @After
  fun restoreMotion() {
    Settings.Global.putFloat(
      context.contentResolver,
      Settings.Global.ANIMATOR_DURATION_SCALE,
      originalScale,
    )
  }

  @Test
  fun `early caption has no ellipsis and shows dots on its baseline`() {
    render(late = false)
    assertCaption(R.string.today_generating)
  }

  @Test
  fun `late caption has no ellipsis and shows dots on its baseline`() {
    render(late = true)
    assertCaption(R.string.today_generating_late)
  }

  @Test
  @Config(fontScale = 2f)
  fun `dots stay on the caption baseline at double font size`() {
    render(late = false)
    assertCaption(R.string.today_generating)
  }

  @Test
  fun `caption follows the streaming stage`() {
    listOf(
        WorkoutStreamStage.Connecting to R.string.today_generating,
        WorkoutStreamStage.Receiving to R.string.today_generating_receiving,
        WorkoutStreamStage.Validating to R.string.today_generating_validating,
        WorkoutStreamStage.Repairing to R.string.today_generating_repairing,
      )
      .forEach { (stage, resId) ->
        render(progress = WorkoutStreamProgress(stage))
        assertCaption(resId)
      }
  }

  @Test
  fun `connecting caption uses the late variant`() {
    render(late = true, progress = WorkoutStreamProgress(WorkoutStreamStage.Connecting))
    assertCaption(R.string.today_generating_late)
  }

  @Test fun `received characters are hidden and two blocks are reported`() = assertStreamSemantics()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `received characters are hidden and two blocks are reported in Russian`() =
    assertStreamSemantics()

  private fun assertStreamSemantics() {
    render(
      progress =
        WorkoutStreamProgress(
          WorkoutStreamStage.Receiving,
          receivedChars = 432,
          completedBlocks = 0,
        ),
      elapsedSeconds = 5,
    )
    compose.onNodeWithText("432", substring = true).assertDoesNotExist()
    compose.onNodeWithTag(GenerationTags.BLOCKS).assertDoesNotExist()
    compose.onNodeWithText(plural(R.plurals.today_generating_elapsed, 5)).assertExists()

    render(
      progress =
        WorkoutStreamProgress(
          WorkoutStreamStage.Receiving,
          receivedChars = 432,
          completedBlocks = 2,
        ),
      elapsedSeconds = 5,
    )
    val blocks = compose.onNodeWithTag(GenerationTags.BLOCKS).fetchSemanticsNode()
    assertEquals(
      plural(R.plurals.today_generating_blocks, 2),
      blocks.config.getOrNull(SemanticsProperties.StateDescription),
    )
    compose.onNodeWithText(plural(R.plurals.today_generating_elapsed, 5)).assertExists()

    render(progress = WorkoutStreamProgress(WorkoutStreamStage.Validating))
    compose.onNodeWithTag(GenerationTags.BLOCKS).assertDoesNotExist()
    compose.onNodeWithTag(GenerationTags.ELAPSED).assertDoesNotExist()
  }

  @Test
  fun `progress resources contain no ellipsis markup`() {
    listOf(
        R.string.today_generating,
        R.string.today_generating_late,
        R.string.today_generating_receiving,
        R.string.today_generating_validating,
        R.string.today_generating_repairing,
        R.string.today_cancel,
      )
      .forEach { assertNoMarkup(context.getString(it)) }
    listOf(
        R.plurals.today_generating_elapsed,
        R.plurals.today_generating_blocks,
        R.plurals.today_generating_blocks_unit,
      )
      .forEach { id ->
        listOf(0, 1, 2, 5, 11, 21).forEach { count ->
          assertNoMarkup(context.resources.getQuantityString(id, count, count))
        }
      }
  }

  @Test
  @Config(fontScale = 2f)
  fun `streaming layout fits at double font size in English`() = assertStreamingFits()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `streaming layout fits at double font size in Russian`() = assertStreamingFits()

  @Test
  @Config(fontScale = 2f)
  fun `text bounds helper rejects a clipped label`() {
    val clipped = "Проверка переполнения текста"
    compose.setContent {
      AppTheme {
        Surface {
          Box(Modifier.width(40.dp).height(2.dp)) { Text(clipped) }
        }
      }
    }
    val node = compose.onNodeWithText(clipped, useUnmergedTree = true).fetchSemanticsNode()
    assertFailsWith<AssertionError> { assertTextFits(node) }
  }

  private fun assertStreamingFits() {
    val progress =
      WorkoutStreamProgress(
        WorkoutStreamStage.Receiving,
        receivedChars = 420,
        completedBlocks = 2,
      )
    render(onCancel = {}, progress = progress, elapsedSeconds = 12)
    val caption = context.getString(R.string.today_generating_receiving)
    listOf(
        caption,
        plural(R.plurals.today_generating_elapsed, 12),
        context.getString(R.string.today_cancel),
      )
      .forEach { text ->
        assertTextFits(compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode())
      }
    assertNodeFits(
      compose.onNodeWithTag(GenerationTags.BLOCKS, useUnmergedTree = true).fetchSemanticsNode(),
      "blocks tile",
    )
    assertDots(caption)
  }

  private fun assertNodeFits(node: SemanticsNode, name: String) {
    val bounds = node.boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue("$name is empty: $bounds", bounds.width > 0f && bounds.height > 0f)
    assertTrue(
      "$name is clipped horizontally: $bounds",
      bounds.left >= -1f && bounds.right <= screen.width + 1f,
    )
    assertTrue(
      "$name is clipped vertically: $bounds",
      bounds.top >= -1f && bounds.bottom <= screen.height + 1f,
    )
  }

  /**
   * Every visible text node fits its own layout and the screen on both axes. `hasVisualOverflow` is
   * not used: Compose 1.13 reports a false width overflow whenever a text box equals its intrinsic
   * width (EditSheetsScreenshotTest, SummaryScreenTest), and all these labels are laid out exactly
   * to their intrinsic width. The intrinsic width check still fails on a real clip.
   */
  private fun assertTextFits(node: SemanticsNode) {
    val name = node.config.getOrNull(SemanticsProperties.Text)?.joinToString() ?: "unknown text"
    val layout = textLayout(node)
    val bounds = node.boundsInRoot
    val maxIntrinsic = layout.multiParagraph.intrinsics.maxIntrinsicWidth
    val details =
      "size=${layout.size}, maxIntrinsic=$maxIntrinsic, lines=${layout.lineCount}, bounds=$bounds"
    assertFalse("$name overflows its height: $details", layout.didOverflowHeight)
    assertTrue("$name wrapped: $details", layout.lineCount == 1)
    assertTrue(
      "$name is clipped in ${layout.size}: needs=$maxIntrinsic",
      maxIntrinsic <= layout.size.width + 1f,
    )
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue(
      "$name is clipped horizontally: $bounds",
      bounds.left >= -1f && bounds.right <= screen.width + 1f,
    )
    assertTrue(
      "$name is clipped vertically: $bounds",
      bounds.top >= -1f && bounds.bottom <= screen.height + 1f,
    )
    assertTrue(
      "$name is narrower than its layout: $bounds vs ${layout.size}",
      bounds.width >= layout.size.width - 1f,
    )
    assertTrue(
      "$name is shorter than its layout: $bounds vs ${layout.size}",
      bounds.height >= layout.size.height - 1f,
    )
  }

  /** The dots must keep their own width, gap and baseline even next to a long weighted caption. */
  private fun assertDots(caption: String) {
    val text = compose.onNodeWithText(caption, useUnmergedTree = true).fetchSemanticsNode()
    val dots =
      compose.onNodeWithTag(LoadingDotsTags.ROOT, useUnmergedTree = true).fetchSemanticsNode()
    val bounds = dots.boundsInRoot
    val screen = compose.onRoot().fetchSemanticsNode().size
    assertTrue("dots collapsed to zero width", bounds.width > 0f)
    assertTrue(
      "dots are outside the screen: $bounds",
      bounds.left >= -1f &&
        bounds.right <= screen.width + 1f &&
        bounds.top >= -1f &&
        bounds.bottom <= screen.height + 1f,
    )
    val gap = bounds.left - text.boundsInRoot.right
    assertTrue(
      "dots gap $gap is smaller than the caption spacing",
      gap >= with(compose.density) { AppTheme.spacing.xs.toPx() } - 1f,
    )
    assertEquals(
      "dots bottom vs text baseline",
      text.boundsInRoot.top + textLayout(text).firstBaseline,
      bounds.bottom,
      1f,
    )
  }

  private fun assertCaption(resId: Int) {
    val caption = context.getString(resId)
    assertNoMarkup(caption)
    compose.onNodeWithText(caption).assertExists()
    compose.onNodeWithTag(LoadingDotsTags.ROOT).assertExists()
    assertDotsOnBaseline(caption)
  }

  /** The bottom of the dots row must coincide with the text baseline, not with its descenders. */
  private fun assertDotsOnBaseline(caption: String) {
    val text = compose.onNodeWithText(caption, useUnmergedTree = true).fetchSemanticsNode()
    val action = checkNotNull(text.config[SemanticsActions.GetTextLayoutResult])
    val layouts = mutableListOf<TextLayoutResult>()
    assertTrue(checkNotNull(action.action)(layouts))
    val baseline = text.boundsInRoot.top + checkNotNull(layouts.firstOrNull()).firstBaseline
    val dots = compose.onNodeWithTag(LoadingDotsTags.ROOT, useUnmergedTree = true)
    assertEquals(
      "dots bottom vs text baseline",
      baseline,
      dots.fetchSemanticsNode().boundsInRoot.bottom,
      1f,
    )
  }

  private fun assertNoMarkup(text: String) {
    assertFalse("unicode ellipsis in $text", text.contains('\u2026'))
    assertFalse("three dots in $text", text.contains("..."))
  }

  private fun plural(id: Int, count: Int): String =
    context.resources.getQuantityString(id, count, count)

  private fun textLayout(node: SemanticsNode): TextLayoutResult {
    val action = checkNotNull(node.config[SemanticsActions.GetTextLayoutResult])
    val results = mutableListOf<TextLayoutResult>()
    assertTrue(checkNotNull(action.action)(results))
    return results.single()
  }

  private data class Input(
    val late: Boolean = false,
    val onCancel: (() -> Unit)? = null,
    val progress: WorkoutStreamProgress? = null,
    val elapsedSeconds: Int? = null,
  )

  private val input = mutableStateOf(Input())
  private var contentSet = false

  /**
   * One activity composition per test; the inputs change through state, never through setContent.
   */
  private fun render(
    late: Boolean = false,
    onCancel: (() -> Unit)? = null,
    progress: WorkoutStreamProgress? = null,
    elapsedSeconds: Int? = null,
  ) {
    input.value = Input(late, onCancel, progress, elapsedSeconds)
    if (!contentSet) {
      contentSet = true
      compose.setContent {
        AppTheme {
          Surface {
            val current = input.value
            GenerationProgress(
              late = current.late,
              onCancel = current.onCancel,
              progress = current.progress,
              elapsedSeconds = current.elapsedSeconds,
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }
}
