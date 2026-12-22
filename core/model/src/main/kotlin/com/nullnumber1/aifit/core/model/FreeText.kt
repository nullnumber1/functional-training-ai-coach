package com.nullnumber1.aifit.core.model

import java.text.BreakIterator
import java.util.Locale

/** Shared cap on every free-text field kept in SavedStateHandle (issue #14). */
const val FREE_TEXT_MAX_LENGTH = 2_000

/** Cap of the free-text note about a place's equipment and limits (F2). */
const val INVENTORY_NOTE_MAX_LENGTH = 300

/**
 * Cuts text at the shared cap before it reaches state, storage or an AI prompt. A character that
 * the user sees as one, such as a flag, stays whole or goes away. This is for restored, dictated
 * and stored text; a field limits what is typed with [limitEdit].
 */
fun String.limitFreeText(): String = limitTo(FREE_TEXT_MAX_LENGTH)

/** Cuts an inventory note at its own cap with the same rule as [limitFreeText]. */
fun String.limitInventoryNote(): String = limitTo(INVENTORY_NOTE_MAX_LENGTH)

/** The text of a field with its selection; an empty selection is the cursor. */
data class EditedText(
  val text: String,
  val selectionStart: Int,
  val selectionEnd: Int = selectionStart,
)

/** What a field at its limit does with an edit. */
sealed interface LimitedEdit {
  /** The edit fits or adds nothing. */
  data object Accepted : LimitedEdit

  /** Nothing of the inserted text fits: the text and the selection stay as they were. */
  data object Rejected : LimitedEdit

  /** The new text loses the end of the insertion, from [start] to [end]; the cursor is at start. */
  data class Cut(val start: Int, val end: Int) : LimitedEdit
}

/**
 * Limits typed and pasted text to the room that is left in the field (#702). The text around the
 * insertion never changes, and a replaced selection frees its room first.
 */
fun limitEdit(before: EditedText, after: String, maxLength: Int): LimitedEdit {
  // A moved selection is not an edit, also in a text that is already over the limit.
  if (after.length <= maxLength || after == before.text) return LimitedEdit.Accepted
  val replaced = replacedRange(before, after)
  val tail = before.text.length - replaced.last
  val insertedEnd = after.length - tail
  // Only the inserted text is split into characters; joining with the text around does not count.
  val room = maxLength - replaced.first - tail
  val kept =
    replaced.first +
      after.substring(replaced.first, maxOf(insertedEnd, replaced.first)).characterStart(room)
  return when {
    insertedEnd <= replaced.first -> LimitedEdit.Accepted
    kept <= replaced.first -> LimitedEdit.Rejected
    else -> LimitedEdit.Cut(kept, insertedEnd)
  }
}

/** The offsets around the old text that the edit replaced, on the borders of visible characters. */
private fun replacedRange(before: EditedText, after: String): IntRange {
  val old = before.text
  val start = before.selectionStart
  val end = before.selectionEnd
  val atSelection =
    after.length >= start + old.length - end &&
      after.startsWith(old.take(start)) &&
      after.endsWith(old.drop(end))
  if (atSelection) return start..end
  // A keyboard may also replace a word around the cursor: only the difference is new then.
  val same = old.commonPrefixWith(after).length
  val rest = old.drop(same).commonSuffixWith(after.drop(same)).length
  return old.characterStart(same)..old.characterEnd(old.length - rest)
}

private fun String.limitTo(maxLength: Int): String = take(characterStart(maxLength))

/** The nearest border between visible characters at [index] or before it. */
private fun String.characterStart(index: Int): Int = border(index) { preceding(it) }

/** The nearest border between visible characters at [index] or after it. */
private fun String.characterEnd(index: Int): Int = border(index) { following(it) }

private inline fun String.border(index: Int, step: BreakIterator.(Int) -> Int): Int {
  val characters = BreakIterator.getCharacterInstance(Locale.ROOT).also { it.setText(this) }
  var border = index.coerceIn(0, length)
  while (border in 1..<length && (!characters.isBoundary(border) || joinsLetters(border))) {
    border = characters.step(border)
  }
  return border
}

/**
 * A virama joins two Indic letters into one character. Android knows this rule and the JDK of the
 * unit tests does not, so it is applied here to get the same result on both.
 */
private fun String.joinsLetters(index: Int): Boolean =
  this[index].isLetter() &&
    take(index)
      .takeLastWhile { it == ZERO_WIDTH_JOINER || it.category == CharCategory.NON_SPACING_MARK }
      .any { it in VIRAMAS }

private const val ZERO_WIDTH_JOINER = '\u200D'

/** Devanagari, Bengali, Gujarati, Oriya, Telugu and Malayalam. */
private const val VIRAMAS = "\u094D\u09CD\u0ACD\u0B4D\u0C4D\u0D4D"
