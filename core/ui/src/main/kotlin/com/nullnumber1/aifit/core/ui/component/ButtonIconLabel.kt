package com.nullnumber1.aifit.core.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.HorizontalAlignmentLine
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Marks the icon and the label of a [ButtonIconLabel], so that a layout check can measure the gap
 * between them: an icon without a description has no semantics node of its own. A screen reader
 * does not announce the key.
 */
val ButtonIconLabelPartKey = SemanticsPropertyKey<ButtonIconLabelPart>("ButtonIconLabelPart")

enum class ButtonIconLabelPart {
  Icon,
  Label,
}

/**
 * The icon and the label of a button as one centered group; every button with both uses it.
 *
 * A wrapped text is as wide as the space it was offered, which would leave the icon at the far edge
 * of the button. Here a wrapped label takes the width of its longest line, its lines are centered
 * and the icon stays on the first of them. A label of one line is laid out as a plain row, with the
 * alignment of [style].
 *
 * [loading] shows a progress indicator in place of the icon.
 */
@Composable
fun ButtonIconLabel(
  icon: ImageVector,
  label: String,
  modifier: Modifier = Modifier,
  iconModifier: Modifier = Modifier,
  style: TextStyle = LocalTextStyle.current,
  gap: Dp = AppTheme.spacing.s,
  loading: Boolean = false,
) {
  var wrapped by remember { mutableStateOf(false) }
  // Written by the text while it is measured and read right after, in the same measure pass.
  val lines = remember { LabelLines() }
  Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    val iconPart =
      Modifier.semantics { this[ButtonIconLabelPartKey] = ButtonIconLabelPart.Icon }
        .then(if (wrapped) Modifier.alignBy { it.measuredHeight / 2 } else Modifier)
        .then(iconModifier)
    if (loading) LoadingIndicator(iconPart)
    else Icon(icon, contentDescription = null, modifier = iconPart)
    Spacer(Modifier.width(gap))
    Text(
      text = label,
      style = style,
      textAlign = if (wrapped) TextAlign.Center else null,
      onTextLayout = { layout ->
        lines.layout = layout
        wrapped = layout.lineCount > 1
      },
      modifier =
        Modifier.then(if (wrapped) Modifier.alignBy(FirstLineCenter) else Modifier)
          .fitLongestLine(lines)
          .semantics { this[ButtonIconLabelPartKey] = ButtonIconLabelPart.Label },
    )
  }
}

private val FirstLineCenter = HorizontalAlignmentLine(::min)

/** Cuts the empty sides of a wrapped text off its layout size and reports its first line. */
private fun Modifier.fitLongestLine(lines: LabelLines): Modifier =
  layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    val text = lines.layout?.takeIf { it.lineCount > 1 }
    if (text == null) {
      layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    } else {
      val all = 0 until text.lineCount
      val start = floor(all.minOf(text::getLineLeft)).toInt()
      val end = ceil(all.maxOf(text::getLineRight)).toInt()
      val firstLine = ((text.getLineTop(0) + text.getLineBottom(0)) / 2f).roundToInt()
      layout(end - start, placeable.height, mapOf(FirstLineCenter to firstLine)) {
        placeable.place(-start, 0)
      }
    }
  }

private class LabelLines {
  var layout: TextLayoutResult? = null
}

@Preview(name = "Button icon and label")
@Composable
private fun ButtonIconLabelPreview() {
  AppTheme { Surface { Button(onClick = {}) { ButtonIconLabel(Icons.Default.Check, "Save") } } }
}

@Preview(name = "Button icon and label, wrapped", widthDp = 200, fontScale = 2f)
@Composable
private fun ButtonIconLabelWrappedPreview() {
  AppTheme {
    Surface { Button(onClick = {}) { ButtonIconLabel(Icons.Default.Check, "Set the location") } }
  }
}
