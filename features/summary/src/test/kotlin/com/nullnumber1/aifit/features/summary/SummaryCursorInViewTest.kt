package com.nullnumber1.aifit.features.summary

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowInsets
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertCursorLineClearOfFades
import com.nullnumber1.aifit.core.ui.testing.assertCursorMoveKeepsAccessibleText
import com.nullnumber1.aifit.core.ui.testing.assertFingerScrollWinsOverCursor
import com.nullnumber1.aifit.core.ui.testing.outlinedTextTop
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A long note above the keyboard: the line with the cursor is never under a fade (#722). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryCursorInViewTest {
  @get:Rule val compose = createComposeRule()

  private var state by
    mutableStateOf(SummaryUiState(workoutTitle = "Synthetic workout", howItWent = NOTE))
  private var debrief by mutableStateOf<DebriefUiState?>(null)
  private var keyboard by mutableStateOf(0.dp)

  @Test fun everyLineIsClearEnFont1() = checkEveryLine()

  @Test
  @Config(qualifiers = "en-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun everyLineIsClearEnFont2() = checkEveryLine()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun everyLineIsClearRuFont1() = checkEveryLine()

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi", fontScale = 2f)
  fun everyLineIsClearRuFont2() = checkEveryLine()

  @Test
  fun fingerScrollWinsWhileTheKeyboardOpens() {
    render()
    compose.assertFingerScrollWinsOverCursor(
      field = compose.onNode(hasSetTextAction()),
      viewport = compose.onNodeWithTag(SummaryTags.SCROLL),
      line = LATE,
      textTop = textTop(),
    ) {
      keyboard = KEYBOARD * it
    }
  }

  @Test
  fun fingerScrollWinsInTheAnswer() {
    showAnswer()
    compose.assertFingerScrollWinsOverCursor(answer(), scroll(), LATE, answerTop())
  }

  @Test
  fun fingerScrollWinsInTheAnswerWhileTheKeyboardOpens() {
    showAnswer()
    compose.assertFingerScrollWinsOverCursor(answer(), scroll(), LATE, answerTop()) {
      keyboard = KEYBOARD * it
    }
  }

  @Test
  fun movedCursorKeepsTheAccessibleTextOfTheAnswer() {
    showAnswer()
    answer().performScrollTo().performClick()
    compose.assertCursorMoveKeepsAccessibleText(answer())
  }

  private fun showAnswer() {
    state = state.copy(howItWent = "Synthetic note")
    debrief = DebriefUiState.Question("How many reps?", emptyList(), NOTE, 0)
    render()
  }

  private fun answer() = compose.onNodeWithTag(SummaryTags.DEBRIEF_QUESTION_ANSWER)

  private fun scroll() = compose.onNodeWithTag(SummaryTags.SCROLL)

  private fun answerTop() = textTop(R.string.summary_debrief_answer)

  private fun textTop(label: Int = R.string.summary_how_it_went): Dp {
    val text = ApplicationProvider.getApplicationContext<Context>().getString(label)
    val inField = hasText(text) and hasAnyAncestor(hasSetTextAction())
    return compose.outlinedTextTop(compose.onNode(inField, useUnmergedTree = true))
  }

  private fun checkEveryLine() {
    render()
    val note = compose.onNode(hasSetTextAction())
    note.performScrollTo().performClick()
    compose.runOnIdle { keyboard = KEYBOARD }
    compose.waitForIdle()

    (LINES downTo 0).plus(0..LINES).forEach { line ->
      val offset = NOTE.lines().take(line).sumOf { it.length + 1 }
      note.performTextInputSelection(TextRange(offset))
      compose.assertCursorLineClearOfFades(
        field = note,
        viewport = compose.onNodeWithTag(SummaryTags.SCROLL),
        textTop = textTop(),
      )
    }
  }

  private fun render() {
    compose.setContent {
      val bottom = with(compose.density) { keyboard.roundToPx() }
      val insets =
        WindowInsetsCompat.Builder()
          .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, bottom))
          .setVisible(WindowInsetsCompat.Type.ime(), bottom > 0)
          .build()
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowInsets(insets)) {
        AppTheme {
          Surface {
            SummaryScreen(
              state = state,
              onEffort = {},
              onBlockRating = { _, _ -> },
              onHowItWent = { state = state.copy(howItWent = it) },
              onDictate = {},
              onSave = {},
              debrief = debrief,
              debriefCallbacks = callbacks,
            )
          }
        }
      }
    }
    compose.waitForIdle()
  }

  private val callbacks =
    DebriefCallbacks(
      onContinue = {},
      onAnswer = { debrief = (debrief as DebriefUiState.Question).copy(answer = it) },
      onSend = {},
      onEnough = {},
      onKgChanged = { _, _ -> },
      onRowEdited = { _, _ -> },
      onRetry = {},
      onSaveWithoutDetails = {},
      onSave = {},
      onDictate = {},
    )

  private companion object {
    val KEYBOARD = 300.dp
    const val LINES = 24
    const val LATE = 20
    val NOTE = (0..LINES).joinToString("\n") { "Line $it" }
  }
}
