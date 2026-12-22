package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.SaverScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The open value editor and its typed values are part of the saved state of the review (#665). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewEditorRestoreTest {
  @get:Rule val compose = createComposeRule()

  private val restoration = StateRestorationTester(compose)
  private val edits = mutableListOf<Pair<String, ReviewValues>>()
  private var phase by mutableStateOf<DebriefUiState>(DebriefUiState.Review(rows))

  @Test
  fun `the editor of a set is restored with its typed values`() {
    show()
    open(SET)
    type(ReviewEditors.KG, "62,5")
    type(ReviewEditors.REPS, "6")

    restoration.emulateSavedInstanceStateRestore()

    compose.onNodeWithTag(ReviewEditors.KG).assertTextContains("62,5")
    compose.onNodeWithTag(ReviewEditors.REPS).assertTextContains("6")
    save()
    assertEquals(listOf(SET to ReviewValues(kg = 62.5, reps = 6)), edits)
  }

  @Test
  fun `the editor of a run is restored with its typed values`() {
    show()
    open(RUN)
    type(ReviewEditors.DISTANCE, "2100")
    type(ReviewEditors.TIME, "10:30")

    restoration.emulateSavedInstanceStateRestore()

    compose.onNodeWithTag(ReviewEditors.DISTANCE).assertTextContains("2100")
    save()
    assertEquals(listOf(RUN to ReviewValues(distanceM = 2_100.0, timeSec = 630)), edits)
  }

  @Test
  fun `the editor of a timed block is restored with its time cap`() {
    show()
    open(FOR_TIME)
    compose.onNodeWithTag(ReviewEditors.CAPPED).performClick()
    type(ReviewEditors.ROUNDS, "4")

    restoration.emulateSavedInstanceStateRestore()

    compose.onNodeWithTag(ReviewEditors.CAPPED).assertIsOn()
    save()
    assertEquals(listOf(FOR_TIME to ReviewValues(rounds = 4, cappedOut = true)), edits)
  }

  @Test
  fun `a draft without its row is dropped and does not return with the row`() {
    show()
    open(SET)
    type(ReviewEditors.REPS, "6")

    compose.runOnIdle { phase = DebriefUiState.Idle }
    compose.waitForIdle()
    restoration.emulateSavedInstanceStateRestore()
    compose.runOnIdle { phase = DebriefUiState.Review(rows) }
    compose.waitForIdle()

    compose.onAllNodesWithTag(ReviewEditors.SAVE).assertCountEquals(0)
    open(SET)
    compose.onNodeWithTag(ReviewEditors.REPS).assertTextContains("8")
  }

  @Test
  fun `two Save taps in one frame edit the row once`() {
    show()
    open(SET)
    val node = compose.onNodeWithTag(ReviewEditors.SAVE).fetchSemanticsNode()
    val tap = assertNotNull(node.config[SemanticsActions.OnClick].action)

    compose.runOnUiThread { repeat(2) { check(tap()) } }
    compose.waitForIdle()

    assertEquals(1, edits.size)
  }

  @Test
  fun `the saver keeps every text as typed`() {
    val draft = ReviewEditorDraft.of(rows.first(), Locale.forLanguageTag("ru"))
    draft.inputs += ReviewEditors.KG to "62,"
    draft.capped = true

    val restored = assertNotNull(ReviewEditorDraft.Saver.restore(assertNotNull(saved(draft))))

    assertEquals(SET, restored.key)
    assertEquals(draft.inputs, restored.inputs)
    assertEquals(true, restored.capped)
  }

  @Test
  fun `a closed editor saves nothing`() {
    assertNull(saved(null))
  }

  private fun saved(draft: ReviewEditorDraft?): Any? =
    with(ReviewEditorDraft.Saver) { SaverScope { true }.save(draft) }

  private fun show() {
    restoration.setContent {
      AppTheme {
        Surface {
          DebriefSection(
            phase = phase,
            callbacks =
              DebriefCallbacks(
                {},
                {},
                {},
                {},
                { _, _ -> },
                { key, values -> edits += key to values },
                {},
                {},
                {},
                {},
              ),
            dictationButton = DictationButtonState.Idle,
            modelDownloadMb = null,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private fun open(key: String) {
    val node = compose.onNodeWithTag("summary-review-row-$key").fetchSemanticsNode()
    compose.runOnUiThread { node.config[SemanticsActions.OnClick].action?.invoke() }
    compose.waitForIdle()
    compose.onAllNodesWithTag(ReviewEditors.SAVE).assertCountEquals(1)
  }

  private fun type(field: String, text: String) {
    compose.onNodeWithTag(field).performTextReplacement(text)
    compose.waitForIdle()
  }

  private fun save() {
    compose.onNodeWithTag(ReviewEditors.SAVE).performClick()
    compose.waitForIdle()
    compose.onAllNodesWithTag(ReviewEditors.SAVE).assertCountEquals(0)
  }

  private companion object {
    const val SET = "s:0:0:0"
    const val RUN = "s:1:0:0"
    const val FOR_TIME = "b:2"

    val rows =
      listOf(
        ReviewRow(
          key = SET,
          title = ReviewTitle.Text("Back squat"),
          plan = ReviewValues(kg = 60.0, reps = 8),
          actual = ReviewValues(kg = 60.0, reps = 8),
          loadPrescribed = true,
        ),
        ReviewRow(
          key = RUN,
          title = ReviewTitle.Text("Run"),
          plan = ReviewValues(distanceM = 2_000.0),
          actual = ReviewValues(distanceM = 2_000.0, timeSec = 600),
          editor = ReviewEditorKind.Run,
        ),
        ReviewRow(
          key = FOR_TIME,
          title = ReviewTitle.Text("For time"),
          plan = ReviewValues(timeSec = 600),
          actual = ReviewValues(timeSec = 540, cappedOut = false),
          editor = ReviewEditorKind.Metcon,
          format = BlockFormat.ForTime,
        ),
      )
  }
}
