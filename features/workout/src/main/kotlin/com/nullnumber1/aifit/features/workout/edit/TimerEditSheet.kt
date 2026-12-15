package com.nullnumber1.aifit.features.workout.edit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.BadgeTone
import com.nullnumber1.aifit.core.ui.component.StatusBadge
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.ui.SheetSnackbarHost

/** Manual edit of a block timer. Sets and flow blocks have no timer and no sheet. */
@Composable
fun TimerEditSheet(
  state: TimerEditState,
  onEvent: (TimerEditEvent) -> Unit,
  onSave: (TimerSpec) -> Unit,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState? = null,
) {
  AppModalBottomSheet(onDismissRequest = onDismiss) {
    SheetSnackbarHost(snackbarHostState) { TimerEditSheetContent(state, onEvent, onSave) }
  }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun TimerEditSheetContent(
  state: TimerEditState,
  onEvent: (TimerEditEvent) -> Unit,
  onSave: (TimerSpec) -> Unit,
) {
  val unset = stringResource(R.string.workout_edit_unset)
  val editable = TimerEditReducer.editableFields(state.format)
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .sheetBottomInset(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(
      text = stringResource(R.string.workout_edit_timer),
      style = MaterialTheme.typography.headlineSmall,
    )
    StatusBadge(stringResource(state.format.labelRes()), BadgeTone.Tertiary)
    TimerField.entries
      .filter { it in editable }
      .forEach { field ->
        StepperRow(
          label = timerFieldLabel(field),
          value = timerFieldValue(field, state.timer, unset),
          placeholder = timerFieldNumber(field, state.timer) == null,
          onDecrease = { onEvent(TimerEditEvent.Field(field, -stepOf(field))) },
          onIncrease = { onEvent(TimerEditEvent.Field(field, stepOf(field))) },
        )
      }
    Button(
      onClick = { onSave(state.timer) },
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.primaryAction),
    ) {
      Text(stringResource(R.string.workout_edit_save))
    }
  }
}

private fun stepOf(field: TimerField): Int =
  if (field == TimerField.Rounds) ROUND_STEP else SECOND_STEP

@Composable
private fun timerFieldLabel(field: TimerField): String =
  when (field) {
    TimerField.DurationSec -> stringResource(R.string.workout_edit_duration)
    TimerField.TimeCapSec -> stringResource(R.string.workout_edit_time_cap)
    TimerField.IntervalSec -> stringResource(R.string.workout_edit_interval)
    TimerField.WorkSec -> stringResource(R.string.workout_edit_work)
    TimerField.RestSec -> stringResource(R.string.workout_edit_rest)
    TimerField.Rounds -> stringResource(R.string.workout_edit_rounds)
  }

@Composable
private fun timerFieldValue(field: TimerField, timer: TimerSpec, unset: String): String {
  val value = timerFieldNumber(field, timer) ?: return unset
  return if (field == TimerField.Rounds) {
    value.toString()
  } else {
    pluralStringResource(R.plurals.workout_edit_seconds, value, value)
  }
}

private fun timerFieldNumber(field: TimerField, timer: TimerSpec): Int? =
  when (field) {
    TimerField.DurationSec -> timer.durationSec
    TimerField.TimeCapSec -> timer.timeCapSec
    TimerField.IntervalSec -> timer.intervalSec
    TimerField.WorkSec -> timer.workSec
    TimerField.RestSec -> timer.restSec
    TimerField.Rounds -> timer.rounds
  }

private fun previewState() =
  TimerEditState(
    BlockFormat.Emom,
    TimerSpec(
      durationSec = null,
      timeCapSec = null,
      intervalSec = 60,
      workSec = null,
      restSec = null,
      rounds = 12,
    ),
  )

@Preview
@Composable
private fun TimerEditSheetContentPreview() {
  AppTheme { Surface { TimerEditSheetContent(previewState(), {}, {}) } }
}

@Preview
@Composable
private fun TimerEditSheetPreview() {
  AppTheme { TimerEditSheet(previewState(), {}, {}, {}) }
}
