package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.text.input.TextFieldBuffer
import androidx.compose.foundation.text.input.delete
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.editableText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import com.nullnumber1.aifit.core.model.EditedText
import com.nullnumber1.aifit.core.model.LimitedEdit
import com.nullnumber1.aifit.core.model.limitEdit

/** The value and the change callback of a text field that has a limit. */
class LimitedInput
internal constructor(
  val value: TextFieldValue,
  cursor: CursorMoves,
  val onValueChange: (TextFieldValue) -> Unit,
) {
  /**
   * For a field that is higher than its viewport: the screen follows the cursor also when it moves
   * without a change of the text (#722). Such a field takes [plainSemantics] too.
   */
  val followCursor = cursor.transformation

  /**
   * Hides the mark of [followCursor] from accessibility services. They would take every move of the
   * cursor for a change of the text, and TalkBack would then skip the move itself.
   */
  val plainSemantics: Modifier = Modifier.semantics { editableText = AnnotatedString(value.text) }
}

/**
 * A field that takes a value shows its cursor only when the text of its layout changes, so a cursor
 * moved by a key, a tap or its handle leaves the screen. An annotation that is not drawn, with the
 * number of [moves], makes the text differ after every move, and the field shows the cursor again.
 */
internal class CursorMoves(moves: Int) {
  val transformation =
    // OutputTransformation needs a TextFieldState; these fields keep their text in the screen
    // state.
    @Suppress("DEPRECATION")
    VisualTransformation { text ->
      val shown =
        if (text.isEmpty()) text
        else
          buildAnnotatedString {
            append(text)
            addStringAnnotation(CURSOR_MOVES, moves.toString(), start = 0, end = text.length)
          }
      TransformedText(shown, OffsetMapping.Identity)
    }
}

private const val CURSOR_MOVES = "cursorMoves"

/**
 * The field follows the start of a selection. While only the end is dragged, the start may be far
 * away, and following it would pull the screen from under the finger. A keyboard that only changes
 * its composition does not move the cursor; a tap on the same place counts as a move.
 */
private fun TextFieldValue.movedCursor(before: TextFieldValue): Boolean =
  if (selection == before.selection) selection.collapsed && composition == before.composition
  else selection.collapsed || selection.start != before.selection.start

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
  var moves by remember { mutableIntStateOf(0) }
  // The same object until the next move, so other recompositions do not lay the text out again.
  val cursor = remember(moves) { CursorMoves(moves) }
  return LimitedInput(shown, cursor) { changed ->
    val before = held
    val accepted = before.limited(changed, maxLength)
    held = accepted
    if (accepted.movedCursor(before)) moves++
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
