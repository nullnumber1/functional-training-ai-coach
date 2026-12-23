package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.nullnumber1.aifit.core.model.EditedText
import com.nullnumber1.aifit.core.model.LimitedEdit
import com.nullnumber1.aifit.core.model.limitEdit

/** The value and the change callback of a text field that has a limit. */
class LimitedInput
internal constructor(val value: TextFieldValue, val onValueChange: (TextFieldValue) -> Unit)

/**
 * Connects [text] of the screen state to a field that takes at most [maxLength] characters (#702).
 * What does not fit is not accepted, and the text around the cursor stays. The field needs the
 * cursor for this, so it gets a [TextFieldValue] instead of the plain text.
 */
@Composable
fun rememberLimitedInput(
  text: String,
  maxLength: Int,
  onTextChange: (String) -> Unit,
): LimitedInput {
  var held by remember { mutableStateOf(TextFieldValue(text)) }
  val shown = if (held.text == text) held else held.copy(text = text)
  SideEffect { held = shown }
  return LimitedInput(shown) { changed ->
    val before = held
    val accepted = before.limited(changed, maxLength)
    held = accepted
    if (accepted.text != before.text) onTextChange(accepted.text)
  }
}

/** The same limit for a field with its own state, inside its input transformation. */
fun TextFieldBuffer.limitInput(maxLength: Int) {
  val before = EditedText(originalText.toString(), originalSelection.min, originalSelection.max)
  when (val edit = limitEdit(before, toString(), maxLength)) {
    LimitedEdit.Accepted -> Unit
    LimitedEdit.Rejected -> revertAllChanges()
    is LimitedEdit.Cut -> {
      delete(edit.start, edit.end)
      selection = TextRange(edit.start)
    }
  }
}

private fun TextFieldValue.limited(changed: TextFieldValue, maxLength: Int): TextFieldValue {
  val before = EditedText(text, selection.min, selection.max)
  return when (val edit = limitEdit(before, changed.text, maxLength)) {
    LimitedEdit.Accepted -> changed
    LimitedEdit.Rejected -> this
    is LimitedEdit.Cut ->
      TextFieldValue(changed.text.removeRange(edit.start, edit.end), TextRange(edit.start))
  }
}
