package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult

/**
 * A text column with a side element that gives up its width when a word would otherwise break.
 * [inline] is measured first with the side element beside the text. When any of its texts wraps
 * inside a word, [stacked] replaces it so the text gets the whole row width. No hyphen is inserted
 * and no name is cut. The callback passed to [inline] must be attached to every text sharing the
 * narrow column. The decision resets when the width, the font scale or [inputs] change, so a wider
 * row restores the inline layout.
 */
@Composable
fun WordBreakAwareLayout(
  inline: @Composable (onTextLayout: (TextLayoutResult) -> Unit) -> Unit,
  stacked: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  vararg inputs: Any?,
) {
  BoxWithConstraints(modifier) {
    var stack by
      remember(maxWidth, LocalDensity.current.fontScale, *inputs) { mutableStateOf(false) }
    if (stack) {
      stacked()
    } else {
      inline { layout ->
        if (layout.breaksWord()) stack = true
      }
    }
  }
}

/** A line ending in a letter while the next one starts in a letter is a break inside a word. */
fun TextLayoutResult.breaksWord(): Boolean {
  val text = layoutInput.text.text
  return (0 until lineCount).any { line ->
    val end = getLineEnd(line, visibleEnd = true)
    end > 0 && end < text.length && text[end - 1].isLetter() && text[end].isLetter()
  }
}
