package com.nullnumber1.aifit.features.workout.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.RollingText
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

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
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    Stepper(label, value, onDecrease, onIncrease, placeholder = placeholder)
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
  Row(
    modifier = modifier.height(AppTheme.sizes.touchTarget),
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
        modifier = Modifier.widthIn(min = AppTheme.sizes.touchTarget * 2),
      )
    } else {
      Box(
        modifier = Modifier.widthIn(min = AppTheme.sizes.touchTarget * 2),
        contentAlignment = Alignment.Center,
      ) {
        RollingText(
          value,
          style = AppTheme.numerals.metric.copy(color = LocalContentColor.current),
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
