package com.nullnumber1.aifit.features.workout.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.formatClock
import com.nullnumber1.aifit.core.ui.label.timerParts
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.ui.SheetSnackbarHost
import kotlin.time.Duration.Companion.seconds

/** Result sheet offered as soon as a metcon timer ends (F8). */
@Composable
fun MetconResultSheet(
  state: MetconResultState,
  onEvent: (MetconResultEvent) -> Unit,
  onSave: (MetconResult) -> Unit,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState? = null,
) {
  AppModalBottomSheet(onDismissRequest = onDismiss) {
    SheetSnackbarHost(snackbarHostState) { MetconResultSheetContent(state, onEvent, onSave) }
  }
}

@Composable
internal fun MetconResultSheetContent(
  state: MetconResultState,
  onEvent: (MetconResultEvent) -> Unit,
  onSave: (MetconResult) -> Unit,
) {
  Column(
    Modifier.fillMaxWidth()
      .verticalScroll(rememberScrollState())
      .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
      .sheetBottomInset(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(stringResource(R.string.log_metcon_result), style = MaterialTheme.typography.titleLarge)
    state.timeCapSec?.let { cap ->
      DoseChipRow(timerParts(BlockFormat.ForTime, TimerSpec(null, cap, null, null, null, null)))
    }
    when (state.mode) {
      MetconInputMode.RoundsAndReps -> RoundsAndRepsSteps(state, onEvent)
      MetconInputMode.Time -> TimeSteps(state, onEvent)
      MetconInputMode.Rounds -> RoundsStep(state, onEvent)
    }
    Button(
      onClick = { onSave(state.toResult()) },
      modifier = Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget),
    ) {
      Text(stringResource(R.string.log_save))
    }
  }
}

@Composable
private fun RoundsAndRepsSteps(state: MetconResultState, onEvent: (MetconResultEvent) -> Unit) {
  RoundsStep(state, onEvent)
  StepperRow(
    label = stringResource(R.string.log_extra_reps),
    value = state.extraReps.toString(),
    onDecrease = {
      onEvent(MetconResultEvent.ExtraRepsChanged(state.extraReps - 1))
    },
    onIncrease = {
      onEvent(MetconResultEvent.ExtraRepsChanged(state.extraReps + 1))
    },
  )
}

@Composable
private fun RoundsStep(state: MetconResultState, onEvent: (MetconResultEvent) -> Unit) {
  StepperRow(
    label = stringResource(R.string.log_rounds),
    value = state.rounds.toString(),
    onDecrease = { onEvent(MetconResultEvent.RoundsChanged(state.rounds - 1)) },
    onIncrease = { onEvent(MetconResultEvent.RoundsChanged(state.rounds + 1)) },
  )
}

@Composable
private fun TimeSteps(state: MetconResultState, onEvent: (MetconResultEvent) -> Unit) {
  if (!state.cappedOut) {
    val clock = formatClock(state.timeSec.seconds)
    StepperRow(
      label = stringResource(R.string.log_minutes),
      value = clock.substringBefore(":"),
      onDecrease = { onEvent(MetconResultEvent.MinutesAdjusted(-1)) },
      onIncrease = { onEvent(MetconResultEvent.MinutesAdjusted(1)) },
    )
    StepperRow(
      label = stringResource(R.string.log_seconds),
      value = clock.substringAfter(":"),
      onDecrease = { onEvent(MetconResultEvent.SecondsAdjusted(-1)) },
      onIncrease = { onEvent(MetconResultEvent.SecondsAdjusted(1)) },
    )
  }
  Row(
    Modifier.fillMaxWidth()
      .heightIn(min = AppTheme.sizes.touchTarget)
      .toggleable(
        value = state.cappedOut,
        role = Role.Checkbox,
        onValueChange = { onEvent(MetconResultEvent.CappedOutChanged(it)) },
      ),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(checked = state.cappedOut, onCheckedChange = null)
    Text(stringResource(R.string.log_hit_time_cap), style = MaterialTheme.typography.bodyLarge)
  }
  // A capped-out result keeps the work done, so the clock is not part of it any more.
  if (state.cappedOut) RoundsAndRepsSteps(state, onEvent)
}

@Preview
@Composable
private fun MetconResultSheetPreview() {
  AppTheme {
    Surface {
      MetconResultSheet(
        state =
          MetconResultState(
            blockIndex = 1,
            mode = MetconInputMode.RoundsAndReps,
            timeCapSec = 600,
            rounds = 5,
            extraReps = 7,
            timeSec = 0,
            cappedOut = false,
          ),
        onEvent = {},
        onSave = {},
        onDismiss = {},
      )
    }
  }
}

@Preview
@Composable
private fun MetconTimeContentPreview() {
  AppTheme {
    Surface {
      MetconResultSheetContent(
        state =
          MetconResultState(
            blockIndex = 2,
            mode = MetconInputMode.Time,
            timeCapSec = 600,
            rounds = 0,
            extraReps = 0,
            timeSec = 485,
            cappedOut = true,
          ),
        onEvent = {},
        onSave = {},
      )
    }
  }
}
