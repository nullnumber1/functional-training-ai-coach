package com.nullnumber1.aifit.features.workout.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.RollingText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

/** Widest value a timer or item stepper shows, including its decimal part. */
private const val WIDEST_VALUE = "888.8"

/**
 * A labeled value row; the value column fits the longest timer caption. When the label and the
 * stepper cannot share a row at a large font scale, the label goes above the control and keeps a
 * whole line, instead of breaking inside a word.
 */
@Composable
internal fun StepperRow(
  label: String,
  value: String,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  placeholder: Boolean = false,
) {
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val labelStyle = MaterialTheme.typography.bodyLarge
  val labelWidth = with(density) { measurer.measure(label, labelStyle).size.width.toDp() }
  val gap = AppTheme.spacing.s
  val stepperWidth = AppTheme.sizes.touchTarget * 2 + rememberValueSlotWidth() + gap * 2
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    if (maxWidth < stepperWidth + labelWidth + gap) {
      Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        Text(label, style = labelStyle, maxLines = 1)
        Stepper(label, value, onDecrease, onIncrease, placeholder = placeholder)
      }
    } else {
      Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(gap),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(label, style = labelStyle, modifier = Modifier.weight(1f))
        Stepper(label, value, onDecrease, onIncrease, placeholder = placeholder)
      }
    }
  }
}

/** The slot follows the font scale, so stacked minus buttons keep the same horizontal position. */
@Composable
internal fun rememberValueSlotWidth(): Dp {
  val density = LocalDensity.current
  val textMeasurer = rememberTextMeasurer()
  return with(density) {
    maxOf(
      textMeasurer.measure(WIDEST_VALUE, AppTheme.numerals.metric).size.width.toDp(),
      AppTheme.sizes.touchTarget * 2,
    )
  }
}

/** The leading number rolls in the numeral font; only its unit word may wrap. */
private fun splitValue(value: String): Pair<String, String> {
  val boundary = value.indexOfFirst { !it.isDigit() && it != '.' && it != ',' }
  return if (boundary <= 0) "" to value else value.take(boundary) to value.drop(boundary)
}

/**
 * A value with a unit: the number rolls in the numeral font and the unit stays on its line while
 * both fit the slot; otherwise the unit goes under the number. Both lines are centred, and the
 * whole value is read as one phrase.
 */
@Composable
private fun UnitValue(value: String, slotWidth: Dp) {
  val (number, rawUnit) = splitValue(value)
  val unit = rawUnit.trim()
  val numberStyle = AppTheme.numerals.metric.copy(color = LocalContentColor.current)
  val unitStyle = MaterialTheme.typography.labelLarge
  val gap = AppTheme.spacing.xs
  val measurer = rememberTextMeasurer()
  val density = LocalDensity.current
  val unitWidth = with(density) { measurer.measure(unit, unitStyle).size.width.toDp() }
  val numberWidth =
    if (number.isEmpty()) 0.dp
    else {
      // RollingText draws tabular digits, so measure the same glyphs.
      val digits = numberStyle.copy(fontFeatureSettings = "tnum")
      with(density) { measurer.measure(number, digits).size.width.toDp() }
    }
  val inline = number.isEmpty() || numberWidth + gap + unitWidth <= slotWidth
  val modifier = Modifier.width(slotWidth).clearAndSetSemantics { text = AnnotatedString(value) }
  if (inline) {
    Row(
      modifier = modifier,
      horizontalArrangement = Arrangement.spacedBy(gap, Alignment.CenterHorizontally),
    ) {
      if (number.isNotEmpty()) {
        RollingText(number, style = numberStyle, modifier = Modifier.alignByBaseline())
      }
      // Measured above to fit, so it keeps that width on one line.
      Text(
        unit,
        style = unitStyle,
        maxLines = 1,
        modifier = Modifier.alignByBaseline().width(unitWidth),
      )
    }
  } else {
    Column(
      modifier = modifier,
      horizontalAlignment = Alignment.CenterHorizontally,
      verticalArrangement = Arrangement.spacedBy(gap),
    ) {
      RollingText(number, style = numberStyle)
      Text(
        unit,
        style = unitStyle,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(minOf(unitWidth, slotWidth)),
      )
    }
  }
}

/** One stepper control. Both buttons are at least the minimum gym touch target. */
@Composable
internal fun Stepper(
  label: String,
  value: String,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  modifier: Modifier = Modifier,
  placeholder: Boolean = false,
) {
  val decrease = stringResource(R.string.workout_edit_decrease, label)
  val increase = stringResource(R.string.workout_edit_increase, label)
  val slotWidth = rememberValueSlotWidth()
  Row(
    modifier = modifier.heightIn(min = AppTheme.sizes.touchTarget),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    IconButton(
      onClick = onDecrease,
      modifier =
        Modifier.size(AppTheme.sizes.touchTarget).semantics {
          contentDescription = decrease
        },
    ) {
      Icon(AppIcons.Remove, contentDescription = null)
    }
    if (placeholder) {
      Text(
        text = value,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(slotWidth),
      )
    } else if (value.all { it.isDigit() || it == '.' || it == ',' }) {
      Box(modifier = Modifier.width(slotWidth), contentAlignment = Alignment.Center) {
        RollingText(
          value,
          style = AppTheme.numerals.metric.copy(color = LocalContentColor.current),
        )
      }
    } else {
      UnitValue(value, slotWidth)
    }
    IconButton(
      onClick = onIncrease,
      modifier =
        Modifier.size(AppTheme.sizes.touchTarget).semantics {
          contentDescription = increase
        },
    ) {
      Icon(Icons.Default.Add, contentDescription = null)
    }
  }
}
