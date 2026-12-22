package com.nullnumber1.aifit.features.workout.preview.vm

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.preview.FeedbackBar
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import kotlin.test.assertEquals
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The feedback line must show exactly what is typed (#688).
 *
 * The route test is the regression guard. The other tests separate the two suspects: the state flow
 * of the view model and the subcomposition the field is placed in.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutPreviewFeedbackTypingTest {

  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val trace = mutableListOf<Event>()

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `route keeps the typed order and the cursor at the end`() {
    val vm = PreviewVmFixtures.viewModel(appScope = appScope)
    compose.setContent {
      AppTheme { Surface { WorkoutPreviewRoute(vm, onBack = {}, onOpenRun = {}) } }
    }

    typeAndCheckEachLetter(feedbackField())
  }

  /** The same view model and flow, without the subcomposition of the preview screen. */
  @Test
  fun `the same state flow keeps the typed order in a plain column`() {
    val vm = PreviewVmFixtures.viewModel(appScope = appScope)
    compose.setContent {
      val state by vm.state.collectAsStateWithLifecycle()
      AppTheme {
        Surface {
          Column {
            FeedbackBar(
              feedback = (state as? PreviewUiState.Content)?.feedback.orEmpty(),
              reworking = false,
              error = null,
              confirmError = false,
              onFeedbackChange = vm::onFeedbackChange,
              onRework = {},
              onDismissConfirmError = {},
            )
          }
        }
      }
    }

    typeAndCheckEachLetter(feedbackField())
  }

  /** No flow at all: the state is written in the callback itself and the cursor is still lost. */
  @Test
  fun `a value captured outside a subcomposition reaches the field one pass late`() {
    val text = mutableStateOf("")
    compose.setContent {
      val captured = text.value
      Subcomposed { TracedField(captured) { text.value = it } }
    }
    compose.waitForIdle()
    trace.clear()

    val field = compose.onNodeWithTag(FIELD)
    field.performTextInput(PHRASE.take(1))
    compose.waitForIdle()

    // One letter was entered; the field was composed with the old empty value and then, in the
    // same frame, with the new one. The old value clamps the cursor to 0, nothing moves it back.
    assertEquals(listOf("typed 1", "field 0", "field 1"), trace.map { it.name }, "$trace")
    assertEquals(trace[1].frameMs, trace[2].frameMs, "$trace")
    assertEquals(PHRASE.take(1), field.text())
    assertEquals(TextRange(0), field.selection())
  }

  @Test
  fun `a value read inside the subcomposition keeps the typed order`() {
    val text = mutableStateOf("")
    compose.setContent { Subcomposed { TracedField(text.value) { text.value = it } } }
    compose.waitForIdle()
    trace.clear()

    typeAndCheckEachLetter(compose.onNodeWithTag(FIELD))
    val expected = PHRASE.indices.flatMap { listOf("typed ${it + 1}", "field ${it + 1}") }
    assertEquals(expected, trace.map { it.name }, "$trace")
  }

  /** The same shape as the body of the preview screen: the content is composed while measuring. */
  @Composable
  private fun Subcomposed(content: @Composable () -> Unit) {
    SubcomposeLayout { constraints ->
      val placeables = subcompose(Unit, content).map { it.measure(constraints) }
      layout(constraints.maxWidth, constraints.maxHeight) { placeables.forEach { it.place(0, 0) } }
    }
  }

  /**
   * A text field that records text lengths only. Like the String overload of BasicTextField, it
   * writes its own state on input, so it is recomposed even when its caller is not.
   */
  @Composable
  private fun TracedField(value: String, onValueChange: (String) -> Unit) {
    var edits by remember { mutableIntStateOf(0) }
    if (edits >= 0) trace += Event("field ${value.length}", compose.mainClock.currentTime)
    // The test is about the String overload, the state overload does not have this problem.
    @Suppress("DEPRECATION")
    BasicTextField(
      value = value,
      onValueChange = {
        trace += Event("typed ${it.length}", compose.mainClock.currentTime)
        edits++
        onValueChange(it)
      },
      modifier = Modifier.testTag(FIELD),
    )
  }

  private fun typeAndCheckEachLetter(field: SemanticsNodeInteraction) {
    PHRASE.forEachIndexed { index, letter ->
      field.performTextInput(letter.toString())
      compose.waitForIdle()
      assertEquals(PHRASE.take(index + 1), field.text(), "text after letter ${index + 1}")
      assertEquals(TextRange(index + 1), field.selection(), "cursor after letter ${index + 1}")
    }
  }

  /** The copy that is only measured has no semantics, so the placed field is the only match. */
  private fun feedbackField(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction())

  private fun SemanticsNodeInteraction.text(): String =
    fetchSemanticsNode().config[SemanticsProperties.EditableText].text

  private fun SemanticsNodeInteraction.selection(): TextRange =
    fetchSemanticsNode().config[SemanticsProperties.TextSelectionRange]

  private data class Event(val name: String, val frameMs: Long)

  private companion object {
    const val PHRASE = "less volume"
    const val FIELD = "traced-field"
  }
}
