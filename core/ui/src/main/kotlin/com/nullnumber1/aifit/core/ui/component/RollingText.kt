package com.nullnumber1.aifit.core.ui.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.R
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.rememberAnimatorDurationScale

private const val TABULAR_FIGURES = "tnum"

/**
 * One character per slot: when a character changes, the new one slides up into place while the old
 * one leaves upwards. Characters that did not change keep their own composable and never animate.
 * Digits are tabular, so a rolling counter does not change width.
 */
@Composable
fun RollingText(text: String, style: TextStyle, modifier: Modifier = Modifier) =
  RollContent(text, style, modifier, null) {}

/** Internal variant used by a fixed-size clock that inspects characters and shrinks them to fit. */
@Composable
internal fun RollingTextWithLayout(
  text: String,
  style: TextStyle,
  modifier: Modifier = Modifier,
  autoSize: TextAutoSize? = null,
  onLayout: (TextLayoutResult) -> Unit,
) = RollContent(text, style, modifier, autoSize, onLayout)

@Composable
private fun RollContent(
  text: String,
  style: TextStyle,
  modifier: Modifier = Modifier,
  autoSize: TextAutoSize? = null,
  onLayout: (TextLayoutResult) -> Unit,
) {
  val digits = style.copy(fontFeatureSettings = TABULAR_FIGURES)
  val wholeText = AnnotatedString(text)
  // The caller's modifier goes before clearAndSetSemantics: Compose collects semantics outside
  // the cleared node, so a content description set by the caller stays in force.
  val wholeValue = Modifier.clearAndSetSemantics {
    this[SemanticsProperties.Text] = listOf(wholeText)
  }
  if (rememberAnimatorDurationScale() == 0f) {
    Text(
      text,
      style = digits,
      autoSize = autoSize,
      modifier = modifier.then(wholeValue),
      onTextLayout = onLayout,
    )
    return
  }
  Row(modifier.then(wholeValue)) {
    text.forEachIndexed { index, char ->
      AnimatedContent(
        targetState = char,
        label = stringResource(R.string.rolling_character_label, index),
        transitionSpec = {
          (slideInVertically { it } + fadeIn()) togetherWith
            (slideOutVertically { -it } + fadeOut())
        },
      ) { value ->
        Text(value.toString(), style = digits, autoSize = autoSize, onTextLayout = onLayout)
      }
    }
  }
}

@Preview(name = "Rolling text")
@Composable
private fun RollingTextPreview() {
  AppTheme { RollingText("45", AppTheme.numerals.timerRing) }
}
