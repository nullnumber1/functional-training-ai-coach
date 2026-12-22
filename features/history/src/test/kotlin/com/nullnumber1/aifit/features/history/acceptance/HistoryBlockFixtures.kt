package com.nullnumber1.aifit.features.history.acceptance

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.unit.Dp
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.ui.component.island.IslandSegmentKey
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.R
import com.nullnumber1.aifit.features.history.detail.DETAIL_BLOCK_HEADER_KIND_TAG
import com.nullnumber1.aifit.features.history.detail.DetailBlockUi
import com.nullnumber1.aifit.features.history.detail.DetailItemUi
import com.nullnumber1.aifit.features.history.detail.HistoryDetailScreen
import com.nullnumber1.aifit.features.history.detail.sampleDetailContent
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val TOLERANCE_PX = 1f

internal val noTimer = TimerSpec(null, null, null, null, null, null)

/** An AMRAP of 14 minutes, the block of the ticket. */
internal val amrapTimer = noTimer.copy(durationSec = 840)

internal fun historyBlock(
  format: BlockFormat,
  timer: TimerSpec = noTimer,
  kind: BlockKind = BlockKind.Metcon,
  result: MetconResult? = null,
  rating: BlockRating? = null,
) =
  DetailBlockUi(
    kind,
    format,
    timer,
    listOf(
      DetailItemUi(
        "Burpee",
        Item("synthetic_burpee", null, null, null, null, null, null, null, null, null),
        emptyList(),
      ),
    ),
    result,
    rating,
    completed = true,
  )

/** An untimed block, a timed one with a result and an untimed one: every kind of neighbour. */
internal val threeBlocks =
  listOf(
    historyBlock(BlockFormat.Sets, kind = BlockKind.Strength, rating = BlockRating.Hard),
    historyBlock(
      BlockFormat.Amrap,
      amrapTimer,
      result = MetconResult(1, 8, 96, null, cappedOut = false),
      rating = BlockRating.Ok,
    ),
    historyBlock(BlockFormat.Flow, kind = BlockKind.Mobility),
  )

/** History detail with [blocks] and one saved edit below them. */
internal fun ComposeContentTestRule.showBlocks(blocks: List<DetailBlockUi>) {
  val content =
    sampleDetailContent.copy(
      rationale = "",
      checkin = null,
      blocks = blocks,
      edits = sampleDetailContent.edits.take(1),
      effort = null,
      howItWent = null,
    )
  setContent { AppTheme { Surface { HistoryDetailScreen(content, onBack = {}) } } }
  waitForIdle()
}

/** The title of a block and the rows of its island, from top to bottom. */
internal class ShownBlock(val title: SemanticsNode, val rows: List<SemanticsNode>)

/** Blocks of the screen in order; an island row belongs to the last block title above it. */
internal fun ComposeContentTestRule.shownBlocks(): List<ShownBlock> {
  val titles =
    onAllNodes(hasTestTag(DETAIL_BLOCK_HEADER_KIND_TAG), useUnmergedTree = true)
      .fetchSemanticsNodes()
      .map { it.heading() }
      .sortedBy { it.top }
  val rows =
    onAllNodes(SemanticsMatcher.keyIsDefined(IslandSegmentKey), useUnmergedTree = true)
      .fetchSemanticsNodes()
      .sortedBy { it.top }
  val end = sectionTitle(R.string.history_detail_edits).top
  return titles.mapIndexed { index, title ->
    val next = titles.getOrNull(index + 1)?.top ?: end
    ShownBlock(title, rows.filter { it.top >= title.bottom && it.top < next }).also {
      assertTrue(it.rows.isNotEmpty(), "block ${index + 1} has no rows")
    }
  }
}

/** The heading of a section of the screen. */
internal fun ComposeContentTestRule.sectionTitle(label: Int): SemanticsNode {
  val text = ApplicationProvider.getApplicationContext<Context>().getString(label)
  return onNode(hasText(text), useUnmergedTree = true).fetchSemanticsNode().heading()
}

private fun SemanticsNode.heading(): SemanticsNode =
  generateSequence(this) { it.parent }.first { SemanticsProperties.Heading in it.config }

/** Edges of the laid out node; bounds in root are cut at the visible part of the screen. */
internal val SemanticsNode.top: Float
  get() = positionInRoot.y

internal val SemanticsNode.bottom: Float
  get() = positionInRoot.y + size.height

internal fun ComposeContentTestRule.assertGap(
  expected: Dp,
  upper: SemanticsNode,
  lower: SemanticsNode,
  name: String,
) {
  val gap = lower.top - upper.bottom
  val token = with(density) { expected.toPx() }
  assertTrue(abs(gap - token) <= TOLERANCE_PX, "$name: $gap px, expected $expected ($token px)")
}

/** All nodes under this one, itself excluded. */
internal fun SemanticsNode.descendants(): List<SemanticsNode> = children.flatMap {
  listOf(it) + it.descendants()
}

internal fun SemanticsNode.shownText(): String =
  config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString(" ") { it.text }

internal fun SemanticsNode.spokenText(): String =
  config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ")

internal fun assertBlockCount(expected: Int, blocks: List<ShownBlock>) =
  assertEquals(expected, blocks.size, "blocks on the screen")
