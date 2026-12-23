package com.nullnumber1.aifit.core.ui.component

import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.testing.assertField
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** A field at its limit, with the text in the state of the screen (#702). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class LimitedInputTest {
  @get:Rule val compose = createComposeRule()

  private var text by mutableStateOf("")
  private val changes = mutableListOf<String>()

  @Test
  fun `typing in a full field changes neither the text nor the cursor`() {
    show("0123456789")

    field().performTextInputSelection(TextRange(4))
    field().performTextInput("a")
    compose.waitForIdle()

    field().assertField("0123456789", TextRange(4))
    assertEquals(emptyList<String>(), changes)
  }

  @Test
  fun `a paste is cut and the cursor stands after its accepted part`() {
    show("012345")

    field().performTextInputSelection(TextRange(3))
    field().performTextInput("abcdef")
    compose.waitForIdle()

    field().assertField("012abcd345", TextRange(7))
    assertEquals(listOf("012abcd345"), changes)
  }

  @Test
  fun `two pastes in one frame add only what fits`() {
    show("012345")
    field().performTextInputSelection(TextRange(3))
    val insert =
      checkNotNull(field().fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor].action)

    compose.runOnUiThread { repeat(2) { check(insert(AnnotatedString("abc"))) } }
    compose.waitForIdle()

    field().assertField("012abca345", TextRange(7))
  }

  @Test
  fun `deleting at the limit frees room for as many characters`() {
    show("0123456789")

    field().performTextInputSelection(TextRange(2, 4))
    field().performTextInput("")
    compose.waitForIdle()
    field().assertField("01456789", TextRange(2))

    field().performTextInput("abc")
    compose.waitForIdle()
    field().assertField("01ab456789", TextRange(4))
  }

  @Test
  fun `a text from the state replaces the shown one and typing goes on`() {
    show("0123")

    compose.runOnIdle { text = "0123 45" }
    compose.waitForIdle()
    field().performTextInputSelection(TextRange(7))
    field().performTextInput("6")
    compose.waitForIdle()

    field().assertField("0123 456", TextRange(8))
    assertEquals(listOf("0123 456"), changes)
  }

  private fun show(initial: String) {
    text = initial
    compose.setContent {
      AppTheme {
        Surface {
          val input =
            rememberLimitedInput(text, maxLength = 10) {
              changes += it
              text = it
            }
          OutlinedTextField(value = input.value, onValueChange = input.onValueChange)
        }
      }
    }
    compose.waitForIdle()
  }

  private fun field(): SemanticsNodeInteraction = compose.onNode(hasSetTextAction())
}
