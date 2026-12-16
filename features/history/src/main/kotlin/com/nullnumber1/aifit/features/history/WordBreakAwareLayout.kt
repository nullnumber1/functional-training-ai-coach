package com.nullnumber1.aifit.features.history

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import com.nullnumber1.aifit.core.ui.component.breaksWord

/**
 * A text column with a side element that gives up its width when a word would otherwise break.
 * [inline] is measured first with the side element beside the text. When any of its texts wraps
 * inside a word, [stacked] replaces it so the text gets the whole row width. No hyphen is inserted
 * and no name is cut. The callback passed to [inline] must be attached to every text sharing the
 * narrow column. The decision resets when the width, the font scale or [inputs] change, so a wider
 * row restores the inline layout.
 */
@Composable
internal fun WordBreakAwareLayout(
  inline: @Composable (onTextLayout: (TextLayoutResult) -> Unit) -> Unit,
  stacked: @Composable () -> Unit,
  modifier: Modifier = Modifier,
  inputs: Array<out Any?> = emptyArray(),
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
