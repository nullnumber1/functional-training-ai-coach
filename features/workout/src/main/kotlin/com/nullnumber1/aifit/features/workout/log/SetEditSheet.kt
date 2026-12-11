package com.nullnumber1.aifit.features.workout.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.RollingText
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.ui.SheetSnackbarHost

/** Widest load the stepper is expected to show, including the decimal part. */
private const val WIDEST_VALUE = "888.8"

/** Long-press sheet for one set: two steppers and a save action. */
@Composable
fun SetEditSheet(
  state: SetEditState,
  onEvent: (SetEditEvent) -> Unit,
  onSave: () -> Unit,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState? = null,
) {
  ModalBottomSheet(onDismissRequest = onDismiss) {
    SheetSnackbarHost(snackbarHostState) { SetEditSheetContent(state, onEvent, onSave) }
  }
}

@Composable
internal fun SetEditSheetContent(
  state: SetEditState,
  onEvent: (SetEditEvent) -> Unit,
  onSave: () -> Unit,
) {
  val density = LocalDensity.current
  val textMeasurer = rememberTextMeasurer()
  val slotWidth = rememberValueSlotWidth()
  val widestLabel =
    with(density) {
      textMeasurer
        .measure(stringResource(R.string.log_reps), MaterialTheme.typography.bodyLarge)
        .size
        .width
        .toDp()
    }
  BoxWithConstraints(Modifier.fillMaxWidth()) {
    val compact =
      maxWidth - AppTheme.spacing.l * 2 <
        slotWidth + AppTheme.sizes.touchTarget * 2 + widestLabel + AppTheme.spacing.s
    Column(
      Modifier.fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(
          horizontal = if (compact) AppTheme.spacing.xs else AppTheme.spacing.l,
          vertical = AppTheme.spacing.m,
        ),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
    ) {
      Text(stringResource(R.string.log_edit_set), style = MaterialTheme.typography.titleLarge)
      StepperRow(
        label = stringResource(R.string.log_kg),
        value = state.kg?.let(::formatNumber).orEmpty(),
        onDecrease = { onEvent(SetEditEvent.KgDecremented) },
        onIncrease = { onEvent(SetEditEvent.KgIncremented) },
        compact = compact,
      )
      StepperRow(
        label = stringResource(R.string.log_reps),
        value = state.reps?.toString().orEmpty(),
        onDecrease = { onEvent(SetEditEvent.RepsDecremented) },
        onIncrease = { onEvent(SetEditEvent.RepsIncremented) },
        compact = compact,
      )
      Button(
        onClick = onSave,
        modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget),
      ) {
        Text(stringResource(R.string.log_save))
      }
    }
  }
}

/** Slot width follows the font scale, so neither a long value nor a step can move the buttons. */
@Composable
private fun rememberValueSlotWidth(): Dp {
  val density = LocalDensity.current
  val textMeasurer = rememberTextMeasurer()
  return with(density) {
    maxOf(
      textMeasurer.measure(WIDEST_VALUE, AppTheme.numerals.metric).size.width.toDp(),
      AppTheme.sizes.touchTarget * 2,
    )
  }
}

/** Shared stepper; the value slot has a font-scale-aware width so steps never shift buttons. */
@Composable
internal fun StepperRow(
  label: String,
  value: String,
  onDecrease: () -> Unit,
  onIncrease: () -> Unit,
  modifier: Modifier = Modifier,
  compact: Boolean = false,
) {
  val slotWidth = rememberValueSlotWidth()
  Row(
    modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget),
    horizontalArrangement =
      Arrangement.spacedBy(if (compact) AppTheme.spacing.xs else AppTheme.spacing.s),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
    Row(verticalAlignment = Alignment.CenterVertically) {
      StepButton(
        icon = AppIcons.Remove,
        description = stringResource(R.string.log_decrease, label),
        onClick = onDecrease,
      )
      Box(Modifier.width(slotWidth), contentAlignment = Alignment.Center) {
        RollingText(
          value,
          style = AppTheme.numerals.metric.copy(color = LocalContentColor.current),
        )
      }
      StepButton(
        icon = Icons.Default.Add,
        description = stringResource(R.string.log_increase, label),
        onClick = onIncrease,
      )
    }
  }
}

@Composable
private fun StepButton(icon: ImageVector, description: String, onClick: () -> Unit) {
  IconButton(
    onClick = onClick,
    modifier =
      Modifier.size(AppTheme.sizes.touchTarget).semantics { contentDescription = description },
  ) {
    Icon(icon, contentDescription = null)
  }
}

@Preview
@Composable
private fun SetEditSheetPreview() {
  AppTheme {
    Surface {
      SetEditSheet(
        state = SetEditState(60.0, 5),
        onEvent = {},
        onSave = {},
        onDismiss = {},
      )
    }
  }
}

@Preview
@Composable
private fun SetEditContentPreview() {
  AppTheme { Surface { SetEditSheetContent(SetEditState(62.5, 5), {}, {}) } }
}
