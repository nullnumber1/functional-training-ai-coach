package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.preview.PreviewActionTags
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.preview.vm.WorkoutPreviewRoute
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The height of the fade at the top of the plan. */
private val TOP_FADE = 24.dp

/** The header may stand a little lower than the fade ends, but it still leads the screen. */
private val LEAD = 40.dp

private const val OPENED_BLOCKS = 6
private const val LAST_OPENED_BLOCK = OPENED_BLOCKS - 1

/** Acceptance tests of #717, part 1: the block a preview opens at is not dimmed by the top fade. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OpenedBlockFadeAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `the header of the block is below the fade`() = assertOpensBelowFade(2)

  @Test
  @Config(fontScale = 2f)
  fun `the header of the block is below the fade at double font`() = assertOpensBelowFade(2)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `the header of the block is below the fade in Russian at double font`() =
    assertOpensBelowFade(2)

  @Test
  @Config(qualifiers = "en-w800dp-h360dp-land-xxhdpi")
  fun `the header of the block is below the fade in a low window`() = assertOpensBelowFade(2)

  @Test fun `the header of the first block is below the fade`() = assertOpensBelowFade(0)

  @Test
  fun `the last block of a long plan shows its whole header`() {
    open(longPlan(), LAST_OPENED_BLOCK)

    assertHeaderClear(LAST_OPENED_BLOCK)
  }

  @Test
  @Config(qualifiers = "en-w411dp-h1600dp-xhdpi")
  fun `a plan that does not scroll shows the whole header`() {
    open(PreviewVmFixtures.record, 2)

    assertEquals(0f, scrollValue(), "setup: the plan fits")
    assertHeaderClear(2)
  }

  @Test
  fun `a restored preview keeps the position of the user`() {
    val restoration = StateRestorationTester(compose)
    val record = longPlan()
    restoration.setContent { Preview(record, 2) }
    compose.waitForIdle()
    header(LAST_OPENED_BLOCK - 1).performScrollTo()
    compose.waitForIdle()
    val before = top(LAST_OPENED_BLOCK - 1)

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(before, top(LAST_OPENED_BLOCK - 1), 1f, "the position after the restore")
  }

  @Test
  fun `a restored preview that was not scrolled keeps the block below the fade`() {
    val restoration = StateRestorationTester(compose)
    val record = longPlan()
    restoration.setContent { Preview(record, 2) }
    compose.waitForIdle()

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertLeads(2)
  }

  private fun assertOpensBelowFade(block: Int) {
    open(longPlan(), block)

    assertLeads(block)
  }

  private fun assertLeads(block: Int) {
    assertTrue(scrollValue() > 0f, "setup: the plan is scrolled to the block")
    assertHeaderClear(block)
    val offset = top(block) - viewport().top
    assertTrue(offset <= px(LEAD.value), "the header is $offset px below the top of the plan")
  }

  /** The whole header is on the screen, and no part of it is under the fade. */
  private fun assertHeaderClear(block: Int) {
    val node: SemanticsNode = header(block).fetchSemanticsNode()
    val bounds = node.boundsInRoot
    val area = viewport()
    assertTrue(bounds.height >= node.size.height - 1f, "the header is cut: $bounds, ${node.size}")
    assertTrue(bounds.bottom <= area.bottom + 1f, "the header $bounds leaves the plan $area")
    if (scrollValue() > 0f) {
      val offset = bounds.top - area.top
      val fade = px(TOP_FADE.value)
      assertTrue(offset >= fade - 1f, "the header starts at $offset px, the fade ends at $fade px")
    }
  }

  private fun open(record: WorkoutRecord, block: Int) {
    compose.setContent { Preview(record, block) }
    compose.waitForIdle()
  }

  @Composable
  private fun Preview(record: WorkoutRecord, block: Int) {
    val viewModel = remember {
      PreviewVmFixtures.viewModel(workouts = OpenedPlan(record))
    }
    AppTheme {
      Surface {
        WorkoutPreviewRoute(
          viewModel,
          onBack = {},
          onOpenRun = {},
          workoutId = record.id,
          blockIndex = block,
        )
      }
    }
  }

  private fun header(block: Int): SemanticsNodeInteraction =
    compose.onNode(isHeading() and hasAnyAncestor(hasTestTag(PreviewActionTags.block(block))))

  private fun top(block: Int): Float = header(block).fetchSemanticsNode().positionInRoot.y

  private fun viewport(): Rect =
    compose.onNodeWithTag(PreviewActionTags.SCROLL).fetchSemanticsNode().boundsInRoot

  private fun scrollValue(): Float =
    compose
      .onNodeWithTag(PreviewActionTags.SCROLL)
      .fetchSemanticsNode()
      .config[SemanticsProperties.VerticalScrollAxisRange]
      .value()

  private fun px(dp: Float): Float = dp * compose.density.density

  private fun longPlan(): WorkoutRecord {
    val item = Item("back-squat", null, 3, 8, null, null, null, null, null, null)
    val timer = TimerSpec(null, null, null, null, null, null)
    val block = Block(BlockKind.Strength, BlockFormat.Sets, timer, listOf(item, item, item), null)
    val record = PreviewVmFixtures.record
    return record.copy(plan = record.plan.copy(blocks = List(OPENED_BLOCKS) { block }))
  }
}

private class OpenedPlan(private val record: WorkoutRecord) :
  WorkoutRepository by PreviewVmFixtures.workouts {
  override fun observe(id: String): Flow<WorkoutRecord?> = flowOf(record)

  override suspend fun get(id: String): WorkoutRecord? = record
}
