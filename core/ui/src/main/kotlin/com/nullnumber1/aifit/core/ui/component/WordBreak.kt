package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.text.TextLayoutResult

/**
 * Whether the break between [end] - 1 and [end] splits a word. Letters and digits are word
 * characters, as are a decimal separator or a time colon between two digits. Spaces, hyphens and
 * other punctuation keep their line breaks legal.
 */
internal fun breaksWord(text: String, end: Int): Boolean =
  text[end - 1].isWordChar(text, end - 1) && text[end].isWordChar(text, end)

private fun Char.isWordChar(text: String, index: Int): Boolean {
  if (isLetterOrDigit()) return true
  return (this == '.' || this == ',' || this == ':') &&
    index > 0 &&
    index < text.lastIndex &&
    text[index - 1].isDigit() &&
    text[index + 1].isDigit()
}

/** A line ending in a word character while the next one starts in one is a break inside a word. */
fun TextLayoutResult.breaksWord(): Boolean {
  val text = layoutInput.text.text
  return (0 until lineCount).any { line ->
    val end = getLineEnd(line, visibleEnd = true)
    end > 0 && end < text.length && breaksWord(text, end)
  }
}

/**
 * Adds a line-break opportunity after each hyphen inside a word, for display only. Android breaks
 * after a hyphen only when hyphenation is on, so a compound name such as "Физкультурно-
 * оздоровительный" would otherwise split inside its second word on a narrow line. The added
 * zero-width space draws nothing and inserts no hyphen. Keep the original string for stored data,
 * keys and spoken descriptions.
 */
fun String.breakableAfterHyphens(): String = replace(hyphenInsideWord, "-$ZERO_WIDTH_SPACE")

private const val ZERO_WIDTH_SPACE = '​'

private val hyphenInsideWord = Regex("(?<=\\p{L})-(?=\\p{L})")
