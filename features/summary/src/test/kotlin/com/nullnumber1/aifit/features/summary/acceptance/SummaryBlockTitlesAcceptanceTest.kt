package com.nullnumber1.aifit.features.summary.acceptance

import android.content.Context
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryTags
import com.nullnumber1.aifit.features.summary.SummaryUiState
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ENGLISH = "en-w411dp-h891dp-xxhdpi"
private const val RUSSIAN = "ru-w411dp-h891dp-xxhdpi"
private const val NARROW = "ru-w320dp-h640dp-xxhdpi"
private const val LOW_WINDOW = "en-w891dp-h411dp-land-xxhdpi"
private const val TOLERANCE_DP = 1

/** Acceptance tests of #652: titles in the Blocks island of Summary start at the same x. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = ENGLISH)
class SummaryBlockTitlesAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  /** One block of every kind, so every icon is covered, and one title that wraps. */
  private val blocks =
    BlockKind.entries.mapIndexed { index, kind ->
      BlockSummary("Synthetic $index", BlockRating.Ok, kind)
    } +
      BlockSummary(
        "Силовая работа на верх тела с короткими паузами",
        BlockRating.Hard,
        BlockKind.Strength,
      )

  private val stage =
    ScrollEdgeStage(compose, SummaryTags.SCROLL) {
      SummaryScreen(
        state = SummaryUiState(workoutTitle = "Synthetic session", blocks = blocks, effort = 8),
        onEffort = {},
        onBlockRating = { _, _ -> },
        onHowItWent = {},
        onDictate = {},
        onSave = {},
      )
    }

  @Test fun `block titles start where the island title does`() = assertTitlesAligned()

  @Test
  @Config(fontScale = 2f)
  fun `block titles start where the island title does at font scale two`() = assertTitlesAligned()

  @Test
  @Config(qualifiers = RUSSIAN)
  fun `Russian block titles start where the island title does`() = assertTitlesAligned()

  @Test
  @Config(qualifiers = RUSSIAN, fontScale = 2f)
  fun `Russian block titles start where the island title does at font scale two`() =
    assertTitlesAligned()

  @Test
  @Config(qualifiers = NARROW, fontScale = 2f)
  fun `block titles start where the island title does in a narrow window`() = assertTitlesAligned()

  @Test
  @Config(qualifiers = LOW_WINDOW)
  fun `block titles start where the island title does in a low window beside a cutout`() =
    assertTitlesAligned(sideCutout = true)

  @Test
  fun `the icons of the blocks keep the same start`() {
    stage.open()

    val first = blockIcon(0)
    blocks.indices.forEach { assertSameStart(first, blockIcon(it), "the icon of block $it") }
  }

  @Test
  fun `the titles of all islands keep the same start`() {
    stage.open()

    val island = text(string(R.string.summary_blocks_label))
    listOf(R.string.summary_effort_label, R.string.summary_note_section).forEach {
      assertSameStart(island, text(string(it)), "the title ${string(it)}")
    }
  }

  private fun assertTitlesAligned(sideCutout: Boolean = false) {
    stage.open(sideCutout)

    val island = text(string(R.string.summary_blocks_label))
    blocks.forEach { assertSameStart(island, text(it.title), "the title ${it.title}") }
  }

  /** The position is not clipped, so blocks below the viewport are measured too. */
  private fun assertSameStart(expected: SemanticsNode, actual: SemanticsNode, name: String) {
    val step = actual.positionInRoot.x - expected.positionInRoot.x
    val tolerance = with(compose.density) { TOLERANCE_DP.dp.toPx() }
    assertTrue(abs(step) <= tolerance, "$name starts $step px off, the tolerance is $tolerance px")
  }

  private fun blockIcon(index: Int): SemanticsNode =
    compose.onNodeWithTag(SummaryTags.blockIcon(index), useUnmergedTree = true).fetchSemanticsNode()

  private fun text(value: String): SemanticsNode =
    compose.onNodeWithText(value, useUnmergedTree = true).fetchSemanticsNode()

  private fun string(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)
}
