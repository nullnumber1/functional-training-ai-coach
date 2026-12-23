package com.nullnumber1.aifit.features.workout.preview

import android.content.Context
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.FREE_RUN_TITLE
import com.nullnumber1.aifit.core.ui.testing.assertScreenLayout
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val NOTE = "Push and pull in balance.\nA short finisher."

/** The card of the coach's note is there only when the plan has a note (#715). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewCoachNoteTest {

  @get:Rule val compose = createComposeRule()

  private val restoration by lazy { StateRestorationTester(compose) }
  private var state by mutableStateOf(plan(""))

  @Test fun `a plan without a note has no card`() = assertNoCard("")

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun `a plan without a note has no card in Russian at double font`() = assertNoCard("")

  @Test fun `spaces and line breaks are not a note`() = assertNoCard(" \n ")

  @Test
  fun `a note is shown whole with its title`() {
    show(NOTE)

    assertCard(1)
    compose.onAllNodesWithText(NOTE, useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  fun `the card follows the note of a changed plan`() {
    show("")

    compose.runOnIdle { state = plan(NOTE) }
    assertCard(1)
    assertBlockOrder()

    compose.runOnIdle { state = plan(" ") }
    assertCard(0)
    assertBlockOrder()
    assertEquals(sectionGap(), gapBelowTiles(), 1f, "the gap after the note is gone")
  }

  @Test
  fun `a failed rework does not change the card`() {
    show("")
    compose.runOnIdle { state = state.copy(reworkError = ReworkErrorKind.Server) }
    assertCard(0)

    compose.runOnIdle { state = plan(NOTE).copy(reworkError = ReworkErrorKind.Server) }
    assertCard(1)
  }

  @Test
  fun `a restored preview has no card`() {
    show("")

    restoration.emulateSavedInstanceStateRestore()

    assertCard(0)
  }

  private fun assertNoCard(rationale: String) {
    show(rationale)

    assertCard(0)
    assertEquals(sectionGap(), gapBelowTiles(), 1f, "the gap between the tiles and the first block")
    compose.assertScreenLayout()
  }

  private fun assertCard(count: Int) {
    compose.waitForIdle()
    val title =
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.preview_coach_note)
    compose.onAllNodesWithText(title, useUnmergedTree = true).assertCountEquals(count)
  }

  private fun assertBlockOrder() {
    val tops = state.blocks.map { top(PreviewActionTags.block(it.index)) }
    assertEquals(tops.sorted(), tops, "the blocks changed their order")
  }

  private fun gapBelowTiles(): Float {
    val tiles = compose.onNodeWithTag(PREVIEW_CONTENT_COLUMN_TAG).fetchSemanticsNode()
    return top(PreviewActionTags.block(0)) - tiles.positionInRoot.y - tiles.size.height
  }

  private fun top(tag: String): Float =
    compose.onNodeWithTag(tag).fetchSemanticsNode().positionInRoot.y

  private fun sectionGap(): Float = with(compose.density) { AppTheme.spacing.xl.toPx() }

  private fun show(rationale: String) {
    state = plan(rationale)
    restoration.setContent {
      AppTheme {
        Surface {
          WorkoutPreviewScreen(
            state = state,
            onBack = {},
            onStart = {},
            onItemClick = { _, _ -> },
            onTimerClick = {},
            onAddItem = {},
            onConfirmSuggestion = { _, _ -> },
            feedbackField = rememberTextFieldState(),
            onRework = {},
            onDismissConfirmError = {},
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun plan(rationale: String) =
    PreviewUiState.Content(
      title = FREE_RUN_TITLE,
      rationale = rationale,
      estimatedMinutes = 60,
      blocks = listOf(block(0, BlockKind.Warmup), block(1, BlockKind.Metcon)),
      feedback = "",
      reworking = false,
      reworkError = null,
      isRunSession = true,
    )

  private fun block(index: Int, kind: BlockKind) =
    BlockUi(
      index = index,
      kind = kind,
      format = BlockFormat.ForTime,
      timer = TimerSpec(null, null, null, null, null, null),
      items = emptyList(),
      note = null,
      completed = false,
      locked = false,
    )
}
