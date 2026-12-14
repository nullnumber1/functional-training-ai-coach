package com.nullnumber1.aifit.features.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.label.formatEditableNumber
import com.nullnumber1.aifit.core.ui.theme.AppTheme

/** Stable hooks for the Compose test that edits a review row. */
internal object ReviewEditors {
  const val KG = "summary-editor-kg"
  const val REPS = "summary-editor-reps"
  const val TIME = "summary-editor-time"
  const val ROUNDS = "summary-editor-rounds"
  const val EXTRA_REPS = "summary-editor-extra-reps"
  const val DISTANCE = "summary-editor-distance"
  const val CAPPED = "summary-editor-capped"
  const val SAVE = "summary-editor-save"
}

/** Opens fully expanded so the fields and Save stay above the keyboard (DESIGN.md). */
@Composable
internal fun rememberReviewEditorSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Sheet opened from a review row; its result is applied to the review, not to storage. */
@Composable
fun ReviewEditorSheet(
  row: ReviewRow,
  onSave: (ReviewValues) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val sheetState = rememberReviewEditorSheetState()
  ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, modifier = modifier) {
    ReviewEditorBody(row, onSave)
  }
}

private data class EditorField(val tag: String, val label: String, val decimal: Boolean = false)

@Composable
internal fun ReviewEditorBody(
  row: ReviewRow,
  onSave: (ReviewValues) -> Unit,
) {
  val initial = row.actual ?: ReviewValues()
  val locale = LocalConfiguration.current.locales[0]
  var inputs by
    remember(row.key) {
      mutableStateOf(
        buildMap {
          initial.kg?.let { put(ReviewEditors.KG, formatEditableNumber(it, locale)) }
          initial.reps?.let { put(ReviewEditors.REPS, it.toString()) }
          initial.timeSec?.let { put(ReviewEditors.TIME, it.toString()) }
          initial.distanceM?.let {
            put(ReviewEditors.DISTANCE, formatEditableNumber(it, locale))
          }
          initial.rounds?.let { put(ReviewEditors.ROUNDS, it.toString()) }
          initial.extraReps?.let { put(ReviewEditors.EXTRA_REPS, it.toString()) }
        },
      )
    }
  var capped by remember(row.key) { mutableStateOf(initial.cappedOut ?: false) }
  val fields = editorFields(row, capped)
  val valid = inputsValid(row, fields, inputs, capped)

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    Text(text = row.title.resolve(), style = MaterialTheme.typography.titleLarge)
    fields.forEach { field ->
      NumberField(field, inputs[field.tag].orEmpty()) { value ->
        inputs = inputs + (field.tag to value)
      }
    }
    if (row.editor == ReviewEditorKind.Metcon) CappedToggle(capped) { capped = it }
    Button(
      onClick = { onSave(editorValues(row, inputs, capped)) },
      enabled = valid,
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.touchTarget)
          .testTag(
            ReviewEditors.SAVE,
          ),
    ) {
      Text(stringResource(R.string.summary_save))
    }
  }
}

@Composable
private fun editorFields(row: ReviewRow, capped: Boolean): List<EditorField> {
  val time = EditorField(ReviewEditors.TIME, stringResource(R.string.summary_debrief_time_label))
  return when (row.editor) {
    ReviewEditorKind.Set ->
      listOf(
        EditorField(ReviewEditors.KG, stringResource(R.string.summary_debrief_kg_label), true),
        EditorField(ReviewEditors.REPS, stringResource(R.string.summary_debrief_reps_label)),
        time,
      )
    ReviewEditorKind.Metcon ->
      listOf(
          EditorField(
            ReviewEditors.ROUNDS,
            stringResource(R.string.summary_debrief_rounds_label),
          ),
          EditorField(
            ReviewEditors.EXTRA_REPS,
            stringResource(R.string.summary_debrief_extra_reps_label),
          ),
          // A capped-out result keeps the work done; the clock is not part of it any more.
          if (capped) null else time,
        )
        .filterNotNull()
    ReviewEditorKind.Run ->
      listOf(
        EditorField(
          ReviewEditors.DISTANCE,
          stringResource(R.string.summary_debrief_distance_label),
          true,
        ),
        time,
      )
  }
}

/** Empty fields are allowed, garbage is not, and a result needs at least one visible value. */
private fun inputsValid(
  row: ReviewRow,
  fields: List<EditorField>,
  inputs: Map<String, String>,
  capped: Boolean,
): Boolean {
  val entered = fields.map { inputs[it.tag].orEmpty() }
  return entered.all { it.isBlank() || it.replace(',', '.').toDoubleOrNull() != null } &&
    (entered.any { it.isNotBlank() } || (row.editor == ReviewEditorKind.Metcon && capped))
}

private fun editorValues(
  row: ReviewRow,
  inputs: Map<String, String>,
  capped: Boolean,
): ReviewValues {
  val number = { tag: String -> inputs[tag]?.replace(',', '.')?.toDoubleOrNull() }
  val count = { tag: String -> number(tag)?.toInt() }
  return when (row.editor) {
    ReviewEditorKind.Set ->
      ReviewValues(
        kg = number(ReviewEditors.KG),
        reps = count(ReviewEditors.REPS),
        timeSec = count(ReviewEditors.TIME),
        done = true,
      )
    ReviewEditorKind.Metcon ->
      ReviewValues(
        rounds = count(ReviewEditors.ROUNDS),
        extraReps = count(ReviewEditors.EXTRA_REPS),
        timeSec = if (capped) null else count(ReviewEditors.TIME),
        cappedOut = capped,
        done = true,
      )
    ReviewEditorKind.Run ->
      ReviewValues(
        distanceM = number(ReviewEditors.DISTANCE),
        timeSec = count(ReviewEditors.TIME),
        done = true,
      )
  }
}

@Composable
private fun NumberField(
  field: EditorField,
  value: String,
  onChange: (String) -> Unit,
) {
  OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(field.label) },
    keyboardOptions =
      KeyboardOptions(
        keyboardType = if (field.decimal) KeyboardType.Decimal else KeyboardType.Number,
      ),
    singleLine = true,
    modifier = Modifier.fillMaxWidth().testTag(field.tag),
  )
}

@Composable
private fun CappedToggle(checked: Boolean, onChange: (Boolean) -> Unit) {
  Row(
    modifier =
      Modifier.fillMaxWidth()
        .heightIn(min = AppTheme.sizes.touchTarget)
        .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
        .testTag(ReviewEditors.CAPPED),
    horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    verticalAlignment = Alignment.CenterVertically,
  ) {
    Checkbox(checked = checked, onCheckedChange = null)
    Text(
      stringResource(R.string.summary_debrief_capped),
      style = MaterialTheme.typography.bodyLarge,
    )
  }
}

@Preview
@Composable
private fun ReviewEditorSheetPreview() {
  AppTheme {
    Surface {
      ReviewEditorSheet(
        ReviewRow(
          "s:0:0:0",
          ReviewTitle.Text("Back squat"),
          ReviewValues(),
          ReviewValues(kg = 62.5, reps = 6),
        ),
        {},
        {},
      )
    }
  }
}
