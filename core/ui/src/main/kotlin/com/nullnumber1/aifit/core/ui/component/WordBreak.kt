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
