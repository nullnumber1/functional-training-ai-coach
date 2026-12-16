package com.nullnumber1.aifit.features.history.detail

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.R
import kotlin.math.abs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The History detail heading aligns its leading icon the same way as the Today block row. */
@RunWith(AndroidJUnit4::class)
class HistoryBlockHeaderIconAlignmentTest {

  @get:Rule val compose = createComposeRule()

  private val context = ApplicationProvider.getApplicationContext<Context>()

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi", fontScale = 2f)
  fun `rated warmup heading top aligns icon with kind at double font`() {
    val state = oneWarmupBlock()
    show(state)
    val kind = context.getString(BlockKind.Warmup.labelRes())
    val format = context.getString(BlockFormat.Flow.labelRes())
    val rating = context.getString(R.string.history_detail_rating_ok)

    // The badge wrapped under the labels, so the content column has at least three lines.
    val column = bounds(DETAIL_BLOCK_HEADER_TEXT_TAG)
    val badge = badgeBounds(kind, rating)
    assertTrue(
      "rating badge should sit inside the text column: $badge, $column",
      badge.left >= column.left - px(1.dp),
    )
    val labelLines =
      layoutOf(DETAIL_BLOCK_HEADER_KIND_TAG).lineCount + layoutOfText(format).lineCount
    assertTrue("expected at least two label lines, got $labelLines", labelLines >= 2)

    val icon = bounds(DETAIL_BLOCK_HEADER_ICON_TAG)
    val kindBounds = bounds(DETAIL_BLOCK_HEADER_KIND_TAG)
    assertTrue(
      "icon top ${icon.top} does not match kind top ${kindBounds.top}",
      abs(icon.top - kindBounds.top) <= px(1.dp),
    )
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w360dp-h1800dp-xxhdpi")
  fun `two line heading keeps icon centered on the text column`() {
    val state = oneWarmupBlock()
    show(state)
    val kind = context.getString(BlockKind.Warmup.labelRes())
    val format = context.getString(BlockFormat.Flow.labelRes())
    val rating = context.getString(R.string.history_detail_rating_ok)

    // The badge stays trailing, leaving two lines in the content column.
    val column = bounds(DETAIL_BLOCK_HEADER_TEXT_TAG)
    val badge = badgeBounds(kind, rating)
    assertTrue(
      "rating badge should stay beside the text column: $badge, $column",
      badge.left >= column.right - px(1.dp),
    )
    assertTrue("kind wrapped", layoutOf(DETAIL_BLOCK_HEADER_KIND_TAG).lineCount == 1)
    assertTrue("format wrapped", layoutOfText(format).lineCount == 1)

    val icon = bounds(DETAIL_BLOCK_HEADER_ICON_TAG)
    assertTrue(
      "icon center ${icon.center.y} does not match text column center ${column.center.y}",
      abs(icon.center.y - column.center.y) <= px(1.dp),
    )
  }

  private fun show(state: HistoryDetailUiState.Content) {
    compose.setContent { AppTheme { Surface { HistoryDetailScreen(state, {}) } } }
    compose.waitForIdle()
  }

  private fun oneWarmupBlock(): HistoryDetailUiState.Content =
    sampleDetailContent.copy(
      rationale = "",
      checkin = null,
      edits = emptyList(),
      effort = null,
      howItWent = null,
      place = null,
      blocks =
        listOf(
          DetailBlockUi(
            BlockKind.Warmup,
            BlockFormat.Flow,
            TimerSpec(null, null, null, null, null, null),
            emptyList(),
            null,
            BlockRating.Ok,
            true,
          ),
        ),
    )

  private fun px(value: Dp): Float = with(compose.density) { value.toPx() }

  private fun bounds(tag: String) =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

  private fun badgeBounds(kind: String, rating: String) =
    compose
      .onNode(
        hasContentDescription(
          context.getString(R.string.history_detail_rating_description, kind, rating),
        ),
        useUnmergedTree = true,
      )
      .fetchSemanticsNode()
      .boundsInRoot

  private fun layoutOf(tag: String): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    val node = compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()
    assertTrue(
      "no text layout for $tag",
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
    )
    return layouts.single()
  }

  private fun layoutOfText(text: String): TextLayoutResult {
    val layouts = mutableListOf<TextLayoutResult>()
    val node = compose.onNodeWithText(text, useUnmergedTree = true).fetchSemanticsNode()
    assertTrue(
      "no text layout for $text",
      node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts) == true,
    )
    return layouts.single()
  }
}
