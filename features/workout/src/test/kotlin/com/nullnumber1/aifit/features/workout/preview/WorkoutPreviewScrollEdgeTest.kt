package com.nullnumber1.aifit.features.workout.preview

import android.graphics.Bitmap
import androidx.compose.material3.Surface
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.component.island.IslandSegmentKey
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The preview scroll edges, judged from rendered pixels at every font scale. The semantics keys of
 * the fade are set by the implementation under test, so they cannot witness it: the last row of the
 * viewport is compared with the first row of its neighbour, and the end of the scroll with the
 * island fill it must no longer fade (#523).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h914dp-xxhdpi")
class WorkoutPreviewScrollEdgeTest {

  @get:Rule val compose = createComposeRule()

  @Test
  @Config(fontScale = 1f)
  fun `bottom edge meets the pinned area before scrolling at font scale one`() = checkBottomEdge()

  @Test
  @Config(fontScale = 2f)
  fun `bottom edge meets the pinned area before scrolling at font scale two`() = checkBottomEdge()

  private fun checkBottomEdge() {
    setContent()
    // The SCROLL tag sits on the scrolled content, not on the viewport, so its bounds do not mark
    // the visible edge. The viewport is weighted directly above the pinned area: its bottom edge
    // is the top of PINNED.
    val viewport = tagged(PreviewActionTags.SCROLL).boundsInRoot
    val pinned = tagged(PreviewActionTags.PINNED).boundsInRoot
    val edge = pinned.top
    // Island bounds in root are clipped to the viewport; the crossing is read unclipped.
    val crossing =
      islandRows().any {
        val top = it.positionInRoot.y
        top < edge && top + it.size.height > edge
      }
    assertTrue(
      crossing,
      "no block island crosses the bottom edge of the viewport at $edge: " +
        islandRows().joinToString { "${it.positionInRoot.y}+${it.size.height}" },
    )
    val bitmap = capture()
    assertRowsMatch(
      bitmap,
      first = ceil(edge).toInt() - 1,
      second = ceil(edge).toInt(),
      columns = viewportColumns(viewport, bitmap),
      message = "the bottom fade end and the pinned area",
    )

    scrollToEnd()
    val endEdge = tagged(PreviewActionTags.PINNED).boundsInRoot.top
    val islands = islandRows().filter { it.boundsInRoot.height > 0f }
    assertTrue(islands.isNotEmpty(), "no island row was measured")
    val lastIsland = checkNotNull(islands.maxByOrNull { it.boundsInRoot.bottom })
    val island = lastIsland.boundsInRoot
    assertTrue(
      island.bottom <= endEdge + 1f,
      "the last island is not fully visible at the end of the scroll: $island above $endEdge",
    )
    val endBitmap = capture()
    val x = fillColumn(lastIsland)
    val middleRow = ((island.top + island.bottom) / 2f).roundToInt()
    val bottomRow = floor(island.bottom).toInt() - 2
    val fill = endBitmap.getPixel(x, middleRow)
    assertTrue(
      channelDelta(fill, endBitmap.getPixel(x, ceil(island.top).toInt() + 2)) <= CHANNEL_TOLERANCE,
      "the middle sample at x=$x reads content instead of the island fill",
    )
    assertTrue(
      channelDelta(fill, endBitmap.getPixel(x, bottomRow)) <= CHANNEL_TOLERANCE,
      "the bottom row of the last island is still faded: " +
        "${channelDelta(fill, endBitmap.getPixel(x, bottomRow))} from the middle",
    )
  }

  private fun setContent() {
    compose.setContent {
      AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
        Surface {
          WorkoutPreviewScreen(
            content(),
            {},
            {},
            { _, _ -> },
            {},
            {},
            { _, _ -> },
            {},
            {},
            {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  /** Rows of the segmented islands; they are the opaque cards the fades cut through. */
  private fun islandRows(): List<SemanticsNode> =
    compose
      .onAllNodes(SemanticsMatcher.keyIsDefined(IslandSegmentKey), useUnmergedTree = true)
      .fetchSemanticsNodes()

  private fun tagged(tag: String): SemanticsNode =
    compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode()

  private fun capture(): Bitmap = compose.onRoot().captureToImage().asAndroidBitmap()

  private fun scrollToEnd() {
    repeat(MAX_SCROLL_STEPS) {
      val node = checkNotNull(scrollable(tagged(PreviewActionTags.SCROLL)))
      val range = checkNotNull(node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange))
      if (range.value() >= range.maxValue()) return
      val moved = node.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, 100_000f)
      check(moved == true) { "the preview viewport refused to scroll" }
      compose.waitForIdle()
    }
    error("the preview did not reach the end of its scroll")
  }

  private fun scrollable(node: SemanticsNode): SemanticsNode? =
    if (node.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null) {
      node
    } else {
      node.children.firstNotNullOfOrNull { scrollable(it) }
    }

  private fun viewportColumns(viewport: Rect, bitmap: Bitmap): IntRange =
    max(1, ceil(viewport.left).toInt()) until min(bitmap.width - 1, floor(viewport.right).toInt())

  /**
   * A column inside [island] that no content draws over: the widest gap between its text and
   * described icons, kept away from the rounded outer corners. The centered text of a row is not a
   * reliable fill sample, the pixel between two ink bounds is.
   */
  private fun fillColumn(island: SemanticsNode): Int {
    val bounds = island.boundsInRoot
    val margin = dp(16f)
    val start = bounds.left + margin
    val end = bounds.right - margin
    val taken =
      island
        .descendants()
        .filter {
          it.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true ||
            it.config.getOrNull(SemanticsProperties.ContentDescription)?.isNotEmpty() == true
        }
        .map { it.boundsInRoot }
        .filter { it.width > 0f }
    var widestStart = start
    var widestEnd = start
    var cursor = start
    for (ink in taken.sortedBy { it.left }) {
      if (ink.left > cursor && ink.left - cursor > widestEnd - widestStart) {
        widestStart = cursor
        widestEnd = ink.left
      }
      cursor = maxOf(cursor, ink.right)
    }
    if (end > cursor && end - cursor > widestEnd - widestStart) {
      widestStart = cursor
      widestEnd = end
    }
    assertTrue(widestEnd > widestStart, "no free column inside the island ${island.boundsInRoot}")
    return ((widestStart + widestEnd) / 2f).roundToInt()
  }

  private fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap {
    listOf(it) + it.descendants()
  }

  private fun assertRowsMatch(
    bitmap: Bitmap,
    first: Int,
    second: Int,
    columns: IntRange,
    message: String,
  ) {
    var compared = 0
    var mismatched = 0
    var worst = 0
    var worstX = -1
    for (x in columns) {
      compared++
      val delta = channelDelta(bitmap.getPixel(x, first), bitmap.getPixel(x, second))
      if (delta > CHANNEL_TOLERANCE) {
        mismatched++
        if (delta > worst) {
          worst = delta
          worstX = x
        }
      }
    }
    assertTrue(compared > 0, "$message: no column was compared")
    assertTrue(
      mismatched == 0,
      "$message differ on $mismatched of $compared columns by more than $CHANNEL_TOLERANCE " +
        "(worst $worst at x=$worstX, rows $first and $second)",
    )
  }

  private fun channelDelta(first: Int, second: Int): Int =
    maxOf(
      abs((first shr 16 and 0xFF) - (second shr 16 and 0xFF)),
      abs((first shr 8 and 0xFF) - (second shr 8 and 0xFF)),
      abs((first and 0xFF) - (second and 0xFF)),
    )

  private fun dp(value: Float): Float = with(compose.density) { value.dp.toPx() }

  private fun content(): PreviewUiState.Content =
    PreviewUiState.Content(
      title = "Силовая тренировка всего тела",
      // A short note keeps the first block within the viewport even at double font size.
      rationale = "Сбалансированное занятие.",
      estimatedMinutes = 45,
      blocks = List(BLOCK_COUNT) { block(it, "Упражнение $it") },
      feedback = "",
      reworking = false,
      reworkError = null,
    )

  private fun block(index: Int, name: String): BlockUi =
    BlockUi(
      index = index,
      kind = BlockKind.Strength,
      format = BlockFormat.Sets,
      timer = TimerSpec(null, null, null, null, null, null),
      // Tall islands: the bottom edge of the viewport cuts through one, not through a gap.
      items =
        List(ITEMS_PER_BLOCK) { item ->
          ItemUi(
            item,
            "$name.$item",
            Item("synthetic", null, 3, 8, null, null, null, null, null, null),
            false,
          )
        },
      note = null,
      completed = false,
      locked = false,
    )

  private companion object {
    /** Per-channel tolerance: the tonal background changes slowly, a hard line does not. */
    const val CHANNEL_TOLERANCE = 2
    const val MAX_SCROLL_STEPS = 100
    const val BLOCK_COUNT = 12
    const val ITEMS_PER_BLOCK = 6
  }
}
