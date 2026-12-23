package com.nullnumber1.aifit.features.summary

import androidx.activity.findViewTreeOnBackPressedDispatcherOwner
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

/** A fact whose fields are all unknown reads "Not recorded" and never as a blank cell (#697). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewNotRecordedTest {
  @get:Rule val compose = createComposeRule()

  private var state by mutableStateOf(SummaryUiState(workoutTitle = "Synthetic session"))
  private val edits = mutableListOf<ReviewValues>()

  @Test
  fun `a run without distance and time is not recorded and its empty plan stays blank`() {
    show(run(ReviewValues()))

    assertRowTexts(RUN, NOT_RECORDED)
  }

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a run without distance and time is not recorded in Russian`() {
    show(run(ReviewValues()))

    assertRowTexts(RUN, "Не записано")
  }

  @Test
  fun `a block result without values is not recorded`() {
    show(block(ReviewValues(cappedOut = false)))

    assertRowTexts(BLOCK, "10 min", NOT_RECORDED)
  }

  @Test
  fun `rows that already say something keep their lines`() {
    show(
      run(null),
      block(ReviewValues(cappedOut = true)),
      set("s:1:0:0", ReviewValues(done = false)),
      set("s:1:0:1", ReviewValues()).copy(editableKg = true),
      set("s:1:0:2", ReviewValues(reps = 6)),
    )

    assertRowTexts(RUN, NOT_RECORDED)
    assertRowTexts(BLOCK, "10 min", "Time cap")
    assertRowTexts("s:1:0:0", "8 reps", "Skipped")
    assertFalse(NOT_RECORDED in rowTexts("s:1:0:1"), "an empty weight cell is not a marker")
    assertRowTexts("s:1:0:2", "8 reps", "6 reps")
  }

  @Test
  fun `a value entered in the run editor replaces the marker`() {
    show(run(ReviewValues()))

    openEditor()
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("0:21")
    compose.onNodeWithTag(ReviewEditors.SAVE).performClick()
    compose.waitForIdle()

    assertRowTexts(RUN, "21 s")
  }

  @Test
  fun `the only value of a run cannot be cleared into a blank fact`() {
    show(run(ReviewValues(timeSec = 21)))

    openEditor()
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("")
    compose.onNodeWithTag(ReviewEditors.SAVE).assertIsNotEnabled()
    pressBack()

    assertEquals(emptyList(), edits)
    assertRowTexts(RUN, "21 s")
  }

  @Test
  fun `Back from the editor of a marked row stores nothing`() {
    show(run(ReviewValues()))

    openEditor()
    compose.onNodeWithTag(ReviewEditors.TIME).performTextReplacement("0:21")
    pressBack()

    compose.onAllNodesWithTag(ReviewEditors.SAVE).assertCountEquals(0)
    assertEquals(emptyList(), edits)
    assertRowTexts(RUN, NOT_RECORDED)
  }

  @Test
  fun `two taps on a marked row open one editor`() {
    show(run(ReviewValues()))
    val tap = tapOf(RUN)

    compose.runOnUiThread { repeat(2) { check(tap()) } }
    compose.waitForIdle()

    compose.onAllNodesWithTag(ReviewEditors.SAVE).assertCountEquals(1)
  }

  private fun show(vararg rows: ReviewRow) {
    state = state.copy(debrief = DebriefUiState.Review(rows.toList()))
    val callbacks =
      DebriefCallbacks(
        onContinue = {},
        onAnswer = {},
        onSend = {},
        onEnough = {},
        onKgChanged = { _, _ -> },
        onRowEdited = { key, values ->
          edits += values
          state = SummaryReducer.reduce(state, SummaryReducer.Event.ReviewRowEdited(key, values))
        },
        onRetry = {},
        onSaveWithoutDetails = {},
        onSave = {},
        onDictate = {},
      )
    compose.setContent {
      AppTheme {
        Surface {
          DebriefSection(
            phase = checkNotNull(state.debrief),
            callbacks = callbacks,
            dictationButton = DictationButtonState.Idle,
            modelDownloadMb = null,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun assertRowTexts(key: String, vararg texts: String) =
    assertEquals(texts.toList(), rowTexts(key))

  /** Every text of the row, so a blank plan and a marker shown once are checked together. */
  private fun rowTexts(key: String): List<String> {
    val inRow = hasAnyAncestor(hasTestTag("summary-review-row-$key"))
    return compose
      .onAllNodes(
        SemanticsMatcher.keyIsDefined(SemanticsProperties.Text) and inRow,
        useUnmergedTree = true,
      )
      .fetchSemanticsNodes()
      .flatMap { node -> node.config[SemanticsProperties.Text].map { it.text } }
  }

  private fun openEditor() {
    val tap = tapOf(RUN)
    compose.runOnUiThread { check(tap()) }
    compose.waitForIdle()
  }

  private fun tapOf(key: String): () -> Boolean {
    val node = compose.onNodeWithTag("summary-review-row-$key").fetchSemanticsNode()
    return assertNotNull(node.config[SemanticsActions.OnClick].action)
  }

  private fun pressBack() {
    val dialog = assertNotNull(ShadowDialog.getLatestDialog(), "the editor is not shown")
    val owner = assertNotNull(dialog.window?.decorView?.findViewTreeOnBackPressedDispatcherOwner())
    compose.runOnUiThread { owner.onBackPressedDispatcher.onBackPressed() }
    compose.waitForIdle()
  }

  private fun run(actual: ReviewValues?) =
    ReviewRow(
      key = RUN,
      title = ReviewTitle.Text("Outdoor run"),
      plan = ReviewValues(),
      actual = actual,
      editor = ReviewEditorKind.Run,
    )

  private fun block(actual: ReviewValues?) =
    ReviewRow(
      key = BLOCK,
      title = ReviewTitle.Text("For time"),
      plan = ReviewValues(timeSec = 600),
      actual = actual,
      editor = ReviewEditorKind.Metcon,
      format = BlockFormat.ForTime,
    )

  private fun set(key: String, actual: ReviewValues) =
    ReviewRow(
      key = key,
      title = ReviewTitle.Text("Back squat"),
      plan = ReviewValues(reps = 8),
      actual = actual,
    )

  private companion object {
    const val RUN = "s:0:0:0"
    const val BLOCK = "b:0"
    const val NOT_RECORDED = "Not recorded"
  }
}
