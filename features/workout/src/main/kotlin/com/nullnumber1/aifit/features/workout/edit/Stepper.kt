package com.nullnumber1.aifit.features.workout.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.RollingText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

/** Widest value a timer or item stepper shows, including its decimal part. */
private const val WIDEST_VALUE = "888.8"

/** A labeled value row; the value column fits the longest timer caption. */
@Composable
internal fun StepperRow(
  label: String,
  value: String,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  placeholder: Boolean = false,
) {
  Row(
    modifier = Modifier.fillMaxWidth(),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    Stepper(label, value, onDecrease, onIncrease, placeholder = placeholder)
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
      val (number, unit) = splitValue(value)
      FlowRow(
        modifier = Modifier.width(slotWidth).semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
      ) {
        if (number.isNotEmpty()) {
          RollingText(
            number,
            style = AppTheme.numerals.metric.copy(color = LocalContentColor.current),
          )
        }
        // Full slot width: the unit drops to its own line instead of being squeezed next to the
        // number, so a long localized word wraps without overflowing the control.
        Text(
          unit,
          style = MaterialTheme.typography.labelLarge,
          modifier = Modifier.width(slotWidth),
        )
      }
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
