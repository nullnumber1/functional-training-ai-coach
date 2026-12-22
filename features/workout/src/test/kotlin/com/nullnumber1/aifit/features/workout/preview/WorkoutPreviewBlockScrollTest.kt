package com.nullnumber1.aifit.features.workout.preview

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.model.PlanUiMapper
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Where the preview stands when it is opened at a block of the plan. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewBlockScrollTest {

  @get:Rule val compose = createComposeRule()

  @Test fun `opening at a block puts its header right below the top fade`() = assertBlockBelowFade()

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `opening at a block puts its header below the top fade at double font`() =
    assertBlockBelowFade()

  private fun assertBlockBelowFade() {
    setContent(blockIndex = 2)
    compose.waitForIdle()

    val fadeEnd = scrollArea().boundsInRoot.top + topFade()

    assertTrue(
      abs(blockTop(2) - fadeEnd) <= 1f,
      "Block starts at ${blockTop(2)} while the top fade ends at $fadeEnd",
    )
  }

  @Test
  fun `a block too close to the end of the plan is shown whole`() {
    val last = plan.blocks.lastIndex
    setContent(blockIndex = last)
    compose.waitForIdle()

    val viewport = scrollArea()
    val scroll = viewport.config[SemanticsProperties.VerticalScrollAxisRange]
    assertEquals(scroll.maxValue(), scroll.value(), "setup: the plan is scrolled to its end")
    val block =
      compose
        .onNodeWithTag(PreviewActionTags.block(last), useUnmergedTree = true)
        .fetchSemanticsNode()
    assertTrue(blockTop(last) >= viewport.boundsInRoot.top + topFade(), "The header is dimmed")
    assertTrue(
      blockTop(last) + block.size.height <= viewport.boundsInRoot.bottom,
      "The block is cut at the bottom",
    )
  }

  private fun scrollArea(): SemanticsNode =
    compose.onNodeWithTag(PreviewActionTags.SCROLL).fetchSemanticsNode()

  /** Height of the fade at the top edge of the scroll area. */
  private fun topFade(): Float = with(compose.density) { AppTheme.spacing.xl.toPx() }

  @Test
  fun `a restored preview keeps the owner's scroll position instead of the block`() {
    val restoration = StateRestorationTester(compose)
    restoration.setContent { Preview(blockIndex = 2) }
    compose.onNodeWithTag(PreviewActionTags.block(0), useUnmergedTree = true).performScrollTo()
    val before = blockTop(0)

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals(before, blockTop(0), 1f)
  }

  private fun blockTop(index: Int): Float =
    compose
      .onNodeWithTag(PreviewActionTags.block(index), useUnmergedTree = true)
      .fetchSemanticsNode()
      .positionInRoot
      .y

  private fun setContent(blockIndex: Int) {
    compose.setContent { Preview(blockIndex) }
  }

  @Composable
  private fun Preview(blockIndex: Int) {
    AppTheme {
      WorkoutPreviewScreen(
        content,
        onBack = {},
        onStart = {},
        onItemClick = { _, _ -> },
        onTimerClick = {},
        onAddItem = {},
        onConfirmSuggestion = { _, _ -> },
        feedbackField = rememberTextFieldState(),
        onRework = {},
        onDismissConfirmError = {},
        timeSource = ElapsedTimeSource { 0L },
        blockIndex = blockIndex,
      )
    }
  }

  private val plan =
    WorkoutPlan(
      title = "Synthetic session",
      rationale = "Synthetic rationale.",
      estimatedMinutes = 45,
      blocks =
        List(6) {
          Block(
            BlockKind.Strength,
            BlockFormat.Sets,
            TimerSpec(null, null, null, null, null, null),
            listOf(Item("squat", null, 3, 8, null, null, null, null, null, null)),
            null,
          )
        },
    )

  private val content =
    PreviewUiState.Content(
      title = plan.title,
      rationale = plan.rationale,
      estimatedMinutes = plan.estimatedMinutes,
      blocks =
        PlanUiMapper.map(plan, mapOf("squat" to "Back squat"), emptySet(), emptySet(), emptyMap()),
      feedback = "",
      reworking = false,
      reworkError = null,
    )
}
