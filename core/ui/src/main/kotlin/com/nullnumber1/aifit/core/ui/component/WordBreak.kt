package com.nullnumber1.aifit.core.ui.component

import androidx.compose.ui.text.TextLayoutResult

/** A line ending in a letter while the next one starts in a letter is a break inside a word. */
fun TextLayoutResult.breaksWord(): Boolean {
  val text = layoutInput.text.text
  return (0 until lineCount).any { line ->
    val end = getLineEnd(line, visibleEnd = true)
    end > 0 && end < text.length && text[end - 1].isLetter() && text[end].isLetter()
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
