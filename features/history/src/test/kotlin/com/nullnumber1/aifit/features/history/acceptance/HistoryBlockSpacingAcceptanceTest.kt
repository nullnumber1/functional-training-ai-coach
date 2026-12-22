package com.nullnumber1.aifit.features.history.acceptance

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.history.R
import kotlin.test.Test
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #643 on History detail: the space before the title of the next block is the
 * space between sections, and the title stays close to its own island.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class HistoryBlockSpacingAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `blocks are apart as sections`() = checkBetweenBlocks()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `blocks are apart as sections at double font`() = checkBetweenBlocks()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `blocks are apart as sections in Russian`() = checkBetweenBlocks()

  @Test
  @Config(qualifiers = "ru-w360dp-h800dp-xxhdpi", fontScale = 2f)
  fun `blocks are apart as sections in Russian at double font in a narrow window`() =
    checkBetweenBlocks()

  @Test
  @Config(qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `blocks are apart as sections in Russian at double font in the narrowest window`() =
    checkBetweenBlocks()

  @Test fun `a block title stays close to its island`() = checkTitleToIsland()

  @Test
  @Config(qualifiers = "ru-w320dp-h800dp-xxhdpi", fontScale = 2f)
  fun `a wrapped block title stays close to its island`() = checkTitleToIsland()

  /** DESIGN.md: `spacing.s` from a section title to its group. */
  @Test
  fun `the first block stays close to the section title`() {
    compose.showBlocks(threeBlocks)

    compose.assertGap(
      AppTheme.spacing.s,
      compose.sectionTitle(R.string.history_detail_blocks),
      compose.shownBlocks().first().title,
      "section title to the first block",
    )
  }

  @Test fun `the last block adds no space before the next section`() = checkAfterBlocks(3)

  @Test fun `a single block adds no space before the next section`() = checkAfterBlocks(1)

  private fun checkBetweenBlocks() {
    compose.showBlocks(threeBlocks)

    val blocks = compose.shownBlocks()
    assertBlockCount(threeBlocks.size, blocks)
    blocks.zipWithNext().forEachIndexed { index, (upper, lower) ->
      compose.assertGap(
        AppTheme.spacing.xl,
        upper.rows.last(),
        lower.title,
        "block ${index + 1} to the next title",
      )
    }
  }

  private fun checkTitleToIsland() {
    compose.showBlocks(threeBlocks)

    val blocks = compose.shownBlocks()
    assertBlockCount(threeBlocks.size, blocks)
    blocks.forEachIndexed { index, block ->
      compose.assertGap(
        AppTheme.spacing.s,
        block.title,
        block.rows.first(),
        "title of block ${index + 1} to its island",
      )
    }
  }

  private fun checkAfterBlocks(count: Int) {
    val shown = if (count == 1) listOf(historyBlock(BlockFormat.Amrap, amrapTimer)) else threeBlocks
    compose.showBlocks(shown)

    val blocks = compose.shownBlocks()
    assertBlockCount(count, blocks)
    compose.assertGap(
      AppTheme.spacing.xl,
      blocks.last().rows.last(),
      compose.sectionTitle(R.string.history_detail_edits),
      "last block to the next section",
    )
  }
}
