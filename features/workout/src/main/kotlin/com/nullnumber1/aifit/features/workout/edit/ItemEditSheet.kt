package com.nullnumber1.aifit.features.workout.edit

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.SheetSnackbarHost
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.technique.TechniqueInfoButton
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R

/**
 * The sheet skips the partially expanded state: a long form must open fully so the keyboard cannot
 * hide the weight field and the Save button.
 */
@Composable
internal fun rememberItemEditSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Manual edit of one item: secondary choice, so it opens as a bottom sheet. */
@Composable
fun ItemEditSheet(
  state: ItemEditState,
  onEvent: (ItemEditEvent) -> Unit,
  onPickExercise: () -> Unit,
  onSave: (Item) -> Unit,
  onDelete: (() -> Unit)?,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState? = null,
  onTechnique: () -> Unit = {},
) {
  val sheetState = rememberItemEditSheetState()
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    SheetSnackbarHost(snackbarHostState) {
      ItemEditSheetContent(state, onEvent, onPickExercise, onSave, onDelete, onTechnique)
    }
  }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun ItemEditSheetContent(
  state: ItemEditState,
  onEvent: (ItemEditEvent) -> Unit,
  onPickExercise: () -> Unit,
  onSave: (Item) -> Unit,
  onDelete: (() -> Unit)?,
  onTechnique: () -> Unit = {},
) {
  val fields = editableFields(state)
  val showKg = EditField.Kg in fields
  // Raw input is transient: commas and a trailing separator must stay editable while the numeric
  // value lives in the reducer. A different original item or a hidden weight field starts fresh.
  val locale = LocalConfiguration.current.locales[0]
  var kgInput by
    remember(state.original, showKg) {
      mutableStateOf(state.kg?.let { formatNumber(it, locale) }.orEmpty())
    }
  // A hidden field must never block saving with an error the owner cannot see or correct.
  val kgInvalid = showKg && ItemEditReducer.isKgTextInvalid(kgInput)
  val unset = stringResource(R.string.workout_edit_unset)
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .sheetBottomInset(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(
      text = stringResource(R.string.workout_edit_item_title),
      style = MaterialTheme.typography.headlineSmall,
    )
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
      verticalAlignment = Alignment.CenterVertically,
    ) {
      // The row keeps its tap for the picker; the technique button is a separate sibling target.
      Row(
        modifier =
          Modifier.weight(1f)
            .heightIn(min = AppTheme.sizes.touchTarget)
            .clickable(onClick = onPickExercise),
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column(Modifier.weight(1f)) {
          Text(
            text = stringResource(R.string.workout_edit_exercise),
            style = MaterialTheme.typography.bodySmall,
          )
          Text(
            text = state.exerciseName,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.testTag("item_exercise_name"),
          )
        }
        Icon(
          Icons.Filled.ArrowDropDown,
          contentDescription = stringResource(R.string.workout_edit_pick_exercise),
          modifier = Modifier.testTag("item_exercise_icon"),
        )
      }
      TechniqueInfoButton(exerciseName = state.exerciseName, onClick = onTechnique)
    }
    if (EditField.Sets in fields) {
      StepperRow(
        label = stringResource(R.string.workout_edit_sets),
        value = state.sets?.toString() ?: unset,
        placeholder = state.sets == null,
        onDecrease = { onEvent(ItemEditEvent.SetsDelta(-1)) },
        onIncrease = { onEvent(ItemEditEvent.SetsDelta(1)) },
      )
    }
    if (EditField.Reps in fields) {
      StepperRow(
        label = stringResource(R.string.workout_edit_reps),
        value = state.reps?.toString() ?: unset,
        placeholder = state.reps == null,
        onDecrease = { onEvent(ItemEditEvent.RepsDelta(-1)) },
        onIncrease = { onEvent(ItemEditEvent.RepsDelta(1)) },
      )
    }
    if (EditField.Calories in fields) {
      StepperRow(
        label = stringResource(R.string.workout_edit_calories),
        value = caloriesText(state.calories, unset),
        placeholder = state.calories == null,
        onDecrease = { onEvent(ItemEditEvent.CaloriesDelta(-1)) },
        onIncrease = { onEvent(ItemEditEvent.CaloriesDelta(1)) },
      )
    }
    if (EditField.Distance in fields) {
      StepperRow(
        label = stringResource(R.string.workout_edit_distance),
        value = distanceText(state.distanceM, unset),
        placeholder = state.distanceM == null,
        onDecrease = { onEvent(ItemEditEvent.DistanceDelta(-DISTANCE_STEP_M)) },
        onIncrease = { onEvent(ItemEditEvent.DistanceDelta(DISTANCE_STEP_M)) },
      )
    }
    if (EditField.Time in fields) {
      StepperRow(
        label = stringResource(R.string.workout_edit_time),
        value = secondsText(state.timeSec, unset),
        placeholder = state.timeSec == null,
        onDecrease = { onEvent(ItemEditEvent.TimeDelta(-15)) },
        onIncrease = { onEvent(ItemEditEvent.TimeDelta(15)) },
      )
    }
    if (EditField.Rest in fields) {
      StepperRow(
        label = stringResource(R.string.workout_edit_rest),
        value = secondsText(state.restSec, unset),
        placeholder = state.restSec == null,
        onDecrease = { onEvent(ItemEditEvent.RestDelta(-15)) },
        onIncrease = { onEvent(ItemEditEvent.RestDelta(15)) },
      )
    }
    if (showKg) {
      OutlinedTextField(
        value = kgInput,
        onValueChange = {
          kgInput = it
          onEvent(ItemEditEvent.KgText(it))
        },
        label = { Text(stringResource(R.string.workout_edit_kg)) },
        isError = kgInvalid,
        supportingText =
          if (kgInvalid) {
            {
              Text(
                stringResource(
                  R.string.workout_edit_kg_error,
                  formatNumber(editLimits.maxKg, LocalConfiguration.current.locales[0]),
                ),
              )
            }
          } else {
            null
          },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
      )
    }
    Row(horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
      if (onDelete != null) {
        OutlinedButton(
          onClick = onDelete,
          modifier = Modifier.weight(1f).heightIn(min = AppTheme.sizes.primaryAction),
        ) {
          Text(stringResource(R.string.workout_edit_delete))
        }
      }
      Button(
        onClick = { onSave(state.toItem()) },
        enabled = !kgInvalid,
        modifier = Modifier.weight(1f).heightIn(min = AppTheme.sizes.primaryAction),
      ) {
        Text(stringResource(R.string.workout_edit_save))
      }
    }
  }
}

@Composable
private fun caloriesText(calories: Int?, unset: String): String =
  if (calories == null) unset
  else pluralStringResource(R.plurals.workout_edit_calories_value, calories, calories)

@Composable
private fun distanceText(distanceM: Int?, unset: String): String =
  if (distanceM == null) unset else stringResource(R.string.workout_edit_distance_value, distanceM)

@Composable
private fun secondsText(seconds: Int?, unset: String): String =
  if (seconds == null) unset
  else pluralStringResource(R.plurals.workout_edit_seconds, seconds, seconds)

private fun previewState(): ItemEditState {
  val original =
    Item(
      exerciseId = "back-squat",
      newExercise = null,
      sets = 4,
      reps = 8,
      timeSec = null,
      distanceM = null,
      calories = null,
      load = Load(kg = 60.0, rpe = null, percent1rm = null),
      restSec = 90,
      note = null,
    )
  return ItemEditState(
    exerciseId = "back-squat",
    exerciseName = "Back squat",
    pattern = MovementPattern.Squat,
    sets = 4,
    reps = 8,
    kg = 60.0,
    calories = null,
    distanceM = null,
    timeSec = null,
    restSec = 90,
    original = original,
  )
}

@Preview
@Composable
private fun ItemEditSheetContentPreview() {
  AppTheme { Surface { ItemEditSheetContent(previewState(), {}, {}, {}, {}) } }
}

@Preview
@Composable
private fun ItemEditSheetPreview() {
  AppTheme { ItemEditSheet(previewState(), {}, {}, {}, {}, {}) }
}
