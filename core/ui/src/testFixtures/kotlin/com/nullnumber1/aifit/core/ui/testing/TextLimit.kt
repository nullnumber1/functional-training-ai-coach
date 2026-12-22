package com.nullnumber1.aifit.core.ui.testing

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextInputSelection
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals

private const val WORD = "One"
private const val END = "END"

/** Fills a field to its [limit] and types in the middle: the text and the cursor stay (#702). */
fun SemanticsNodeInteraction.assertFullFieldKeepsItsText(limit: Int, settle: () -> Unit) {
  val full = WORD + "x".repeat(limit - WORD.length - END.length) + END
  performTextReplacement(full)
  settle()
  assertField(full, TextRange(limit))

  performTextInputSelection(TextRange(WORD.length))
  performTextInput("MID")
  settle()

  assertField(full, TextRange(WORD.length))
}

/** The text of the field and the cursor or selection in it. */
fun SemanticsNodeInteraction.assertField(text: String, selection: TextRange) {
  val config = fetchSemanticsNode().config
  assertEquals(text, config[SemanticsProperties.EditableText].text)
  assertEquals(selection, config[SemanticsProperties.TextSelectionRange])
}
