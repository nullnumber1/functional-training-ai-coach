package com.nullnumber1.aifit.features.summary

import android.content.Context
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.features.summary.acceptance.CursorLineStage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val WORD = "Deadlift"
private val keyboard = 300.dp

/**
 * A keyboard that has just opened takes the word at the cursor into its composition. The text field
 * then asks to show its cursor, although the cursor has not moved (#727).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryComposingFlingTest {
  @get:Rule val compose = createComposeRule()

  private lateinit var view: View
  private val stage by lazy {
    CursorLineStage(
      compose,
      SummaryTags.SCROLL,
      ApplicationProvider.getApplicationContext<Context>().getString(R.string.summary_how_it_went),
      hasSetTextAction(),
    ) { note, onNote ->
      val current = LocalView.current
      SideEffect { view = current }
      SummaryScreen(
        state =
          SummaryUiState(
            workoutTitle = "Full body",
            blocks = List(6) { BlockSummary("Block $it", BlockRating.Ok, BlockKind.Strength) },
            effort = 8,
            howItWent = note,
          ),
        onEffort = {},
        onBlockRating = { _, _ -> },
        onHowItWent = onNote,
        onDictate = {},
        onSave = {},
        // The error of the coach leaves room under the note for the fling.
        debrief = DebriefUiState.Failed(AiFailureKind.Server),
      )
    }
  }

  @Test
  fun `a keyboard that composes the word at the cursor does not turn the fling back`() {
    stage.open(WORD)
    stage.focusAndCloseKeyboard(0, keyboard)
    stage.tapAndFling(0)
    val selection = stage.selection

    composeWord()
    stage.coverDuringFling(keyboard)

    assertEquals(WORD, stage.text, "setup: the text stays")
    assertEquals(selection, stage.selection, "setup: the cursor stays")
  }

  private fun composeWord() = compose.runOnUiThread {
    val connection = assertNotNull(view.onCreateInputConnection(EditorInfo()), "setup: no input")
    repeat(2) {
      assertTrue(connection.setComposingRegion(0, WORD.length), "setup: nothing is composed")
    }
  }
}
