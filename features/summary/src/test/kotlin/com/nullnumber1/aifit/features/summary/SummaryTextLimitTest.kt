package com.nullnumber1.aifit.features.summary

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.testing.assertFullFieldKeepsItsText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Typing in the middle of a full field keeps its end (#702). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryTextLimitTest {
  @get:Rule val compose = createComposeRule()

  private var state by mutableStateOf(SummaryUiState(workoutTitle = "Morning strength", effort = 8))
  private var question by
    mutableStateOf(DebriefUiState.Question("Which weight?", emptyList(), "", 1))

  @Test
  fun `how it went keeps its end`() {
    show(debrief = false)

    compose.onNode(hasSetTextAction() and hasText("How did it go?")).assertFullFieldKeepsItsText(
      FREE_TEXT_MAX_LENGTH,
    ) {
      compose.waitForIdle()
    }
  }

  @Test
  fun `the debrief answer keeps its end`() {
    show(debrief = true)

    compose.onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_ANSWER).assertFullFieldKeepsItsText(
      FREE_TEXT_MAX_LENGTH,
    ) {
      compose.waitForIdle()
    }
  }

  private fun show(debrief: Boolean) {
    val answer: (String) -> Unit = { question = question.copy(answer = it) }
    val callbacks = DebriefCallbacks({}, answer, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})
    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state = state,
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = { state = state.copy(howItWent = it) },
            onDictate = {},
            onSave = {},
            debrief = question.takeIf { debrief },
            debriefCallbacks = callbacks,
          )
        }
      }
    }
    compose.waitForIdle()
  }
}
