package com.nullnumber1.aifit.features.workout.edit

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.ui.SheetSnackbarHost

/** Case-insensitive substring search over exercise names; an empty query keeps every option. */
internal fun filterOptions(options: List<ExerciseOption>, query: String): List<ExerciseOption> {
  val needle = query.trim()
  return if (needle.isEmpty()) options
  else options.filter { it.name.contains(needle, ignoreCase = true) }
}

/**
 * The sheet skips the partially expanded state: search results must stay visible above the keyboard
 * instead of being covered by it.
 */
@Composable
internal fun rememberExercisePickerSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Exercise choice from the catalog: secondary choice, so it opens as a bottom sheet. */
@Composable
fun ExercisePickerSheet(
  options: List<ExerciseOption>,
  query: String,
  onQueryChange: (String) -> Unit,
  onPick: (ExerciseOption) -> Unit,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState? = null,
) {
  val sheetState = rememberExercisePickerSheetState()
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    SheetSnackbarHost(snackbarHostState) {
      ExercisePickerSheetContent(options, query, onQueryChange, onPick)
    }
  }
}

/** Sheet body without the modal window, so it can be previewed and captured in screenshots. */
@Composable
internal fun ExercisePickerSheetContent(
  options: List<ExerciseOption>,
  query: String,
  onQueryChange: (String) -> Unit,
  onPick: (ExerciseOption) -> Unit,
) {
  val visible = filterOptions(options, query)
  Column(
    modifier =
      Modifier.fillMaxWidth()
        .imePadding()
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(
      text = stringResource(R.string.workout_edit_picker_title),
      style = MaterialTheme.typography.headlineSmall,
    )
    OutlinedTextField(
      value = query,
      onValueChange = onQueryChange,
      label = { Text(stringResource(R.string.workout_edit_search)) },
      singleLine = true,
      modifier = Modifier.fillMaxWidth(),
    )
    if (visible.isEmpty()) {
      Text(
        text = stringResource(R.string.workout_edit_no_results),
        style = MaterialTheme.typography.bodyLarge,
      )
    } else {
      LazyColumn(
        modifier = Modifier.weight(1f, fill = false),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs),
      ) {
        items(visible, key = { it.id }) { option ->
          Row(
            modifier =
              Modifier.fillMaxWidth().heightIn(min = AppTheme.sizes.touchTarget).clickable {
                onPick(option)
              },
            verticalAlignment = Alignment.CenterVertically,
          ) {
            Column {
              Text(text = option.name, style = MaterialTheme.typography.titleMedium)
              Text(
                text = stringResource(option.pattern.labelRes()),
                style = MaterialTheme.typography.bodySmall,
              )
            }
          }
        }
      }
    }
  }
}

private val previewOptions =
  listOf(
    ExerciseOption("back-squat", "Back squat", MovementPattern.Squat),
    ExerciseOption("romanian-deadlift", "Romanian deadlift", MovementPattern.Hinge),
    ExerciseOption("bench-press", "Bench press", MovementPattern.PushHorizontal),
    ExerciseOption("pull-up", "Pull-up", MovementPattern.PullVertical),
  )

@Preview
@Composable
private fun ExercisePickerSheetContentPreview() {
  AppTheme { Surface { ExercisePickerSheetContent(previewOptions, "", {}, {}) } }
}

@Preview
@Composable
private fun ExercisePickerSheetPreview() {
  AppTheme { ExercisePickerSheet(previewOptions, "squat", {}, {}, {}) }
}
