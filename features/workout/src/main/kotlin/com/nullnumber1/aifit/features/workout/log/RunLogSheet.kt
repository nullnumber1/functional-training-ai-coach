package com.nullnumber1.aifit.features.workout.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.component.DoseChip
import com.nullnumber1.aifit.core.ui.label.DosePart
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.ui.SheetSnackbarHost

/** The form opens fully expanded so the fields and Save stay above the keyboard (F18). */
@Composable
internal fun rememberRunLogSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Long-press sheet of one run round: distance in m or km, time, and the computed pace. */
@Composable
fun RunLogSheet(
  state: RunLogState,
  onEvent: (RunLogEvent) -> Unit,
  onSave: (SetLog) -> Unit,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState? = null,
) {
  val sheetState = rememberRunLogSheetState()
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    SheetSnackbarHost(snackbarHostState) { RunLogSheetContent(state, onEvent, onSave) }
  }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun RunLogSheetContent(
  state: RunLogState,
  onEvent: (RunLogEvent) -> Unit,
  onSave: (SetLog) -> Unit,
) {
  val distanceInvalid = state.distanceInput.isNotEmpty() && state.distanceM == null
  val timeInvalid = state.timeInput.isNotEmpty() && state.timeSec == null
  val pace =
    state.distanceM?.let { distance ->
      state.timeSec?.let { time -> RunPace.format(distance, time) }
    }
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(stringResource(R.string.log_run_result), style = MaterialTheme.typography.titleLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
      RunDistanceUnit.entries.forEach { unit ->
        FilterChip(
          selected = state.unit == unit,
          onClick = { onEvent(RunLogEvent.UnitChanged(unit)) },
          label = { Text(stringResource(unit.label())) },
        )
      }
    }
    OutlinedTextField(
      value = state.distanceInput,
      onValueChange = { onEvent(RunLogEvent.DistanceChanged(it)) },
      label = { Text(stringResource(state.unit.fieldLabel())) },
      isError = distanceInvalid,
      supportingText =
        if (distanceInvalid) {
          { Text(stringResource(R.string.log_distance_error)) }
        } else {
          null
        },
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
      value = state.timeInput,
      onValueChange = { onEvent(RunLogEvent.TimeChanged(it)) },
      label = { Text(stringResource(R.string.log_time_clock)) },
      isError = timeInvalid,
      supportingText =
        if (timeInvalid) {
          { Text(stringResource(R.string.log_time_error)) }
        } else {
          null
        },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    if (pace != null) {
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Text(stringResource(R.string.log_pace), style = MaterialTheme.typography.bodyLarge)
        DoseChip(DosePart(pace, stringResource(R.string.log_pace_unit)))
      }
    }
    Button(
      onClick = { state.toLog()?.let(onSave) },
      enabled = state.valid,
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.primaryAction),
    ) {
      Text(stringResource(R.string.log_save))
    }
  }
}

private fun RunDistanceUnit.label(): Int =
  if (this == RunDistanceUnit.Meters) R.string.log_unit_m else R.string.log_unit_km

private fun RunDistanceUnit.fieldLabel(): Int =
  if (this == RunDistanceUnit.Meters) R.string.log_distance_m else R.string.log_distance_km

@Preview
@Composable
private fun RunLogSheetPreview() {
  AppTheme {
    Surface {
      RunLogSheet(
        state = RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "2.1", "11:30"),
        onEvent = {},
        onSave = {},
        onDismiss = {},
      )
    }
  }
}

@Preview
@Composable
private fun RunLogSheetContentPreview() {
  AppTheme {
    Surface {
      RunLogSheetContent(
        RunLogState(0, 0, 0, RunDistanceUnit.Kilometers, "2.1", "11:30"),
        {},
        {},
      )
    }
  }
}
