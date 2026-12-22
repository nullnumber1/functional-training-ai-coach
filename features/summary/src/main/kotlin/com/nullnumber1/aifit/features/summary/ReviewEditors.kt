package com.nullnumber1.aifit.features.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.history.formatRunClock
import com.nullnumber1.aifit.core.model.history.parseRunClock
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.label.formatEditableNumber
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.technique.TechniqueNameLink
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale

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
  const val SAVE_ICON = "summary-editor-save-icon"
}

/** One editable measure. [reviewFields] picks the ones a row can actually change. */
internal enum class ReviewField {
  Kg,
  Reps,
  Time,
  Distance,
  Rounds,
  ExtraReps,
}

private val ReviewField.tag: String
  get() =
    when (this) {
      ReviewField.Kg -> ReviewEditors.KG
      ReviewField.Reps -> ReviewEditors.REPS
      ReviewField.Time -> ReviewEditors.TIME
      ReviewField.Distance -> ReviewEditors.DISTANCE
      ReviewField.Rounds -> ReviewEditors.ROUNDS
      ReviewField.ExtraReps -> ReviewEditors.EXTRA_REPS
    }

private val ReviewField.keyboardType: KeyboardType
  get() =
    when (this) {
      ReviewField.Kg,
      ReviewField.Distance -> KeyboardType.Decimal
      ReviewField.Time -> KeyboardType.Text
      else -> KeyboardType.Number
    }

/** Opens fully expanded so the fields and Save stay above the keyboard (DESIGN.md). */
@Composable
internal fun rememberReviewEditorSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/**
 * Typed values of the open editor. [inputs] keeps the text of every field by its tag, so a number
 * typed in one language stays as it is after a change of the language (#665).
 */
@Stable
internal class ReviewEditorDraft(
  val key: String,
  inputs: Map<String, String>,
  capped: Boolean,
) {
  var inputs by mutableStateOf(inputs)
  var capped by mutableStateOf(capped)

  companion object {
    /** An untouched draft: every value that [row] already has, written for [locale]. */
    fun of(row: ReviewRow, locale: Locale): ReviewEditorDraft {
      val initial = row.actual ?: ReviewValues()
      val inputs = buildMap {
        initial.kg?.let { put(ReviewEditors.KG, formatEditableNumber(it, locale)) }
        initial.reps?.let { put(ReviewEditors.REPS, it.toString()) }
        initial.timeSec?.let { put(ReviewEditors.TIME, formatRunClock(it)) }
        initial.distanceM?.let { put(ReviewEditors.DISTANCE, formatEditableNumber(it, locale)) }
        initial.rounds?.let { put(ReviewEditors.ROUNDS, it.toString()) }
        initial.extraReps?.let { put(ReviewEditors.EXTRA_REPS, it.toString()) }
      }
      return ReviewEditorDraft(row.key, inputs, initial.cappedOut ?: false)
    }

    /** Row key, time cap, then pairs of a field tag and its text; no draft is an empty list. */
    val Saver: Saver<ReviewEditorDraft?, Any> =
      listSaver<ReviewEditorDraft?, String>(
        save = { draft ->
          if (draft == null) emptyList()
          else
            listOf(draft.key, draft.capped.toString()) +
              draft.inputs.flatMap { (tag, text) -> listOf(tag, text) }
        },
        restore = { saved ->
          val (key, capped) = saved
          val inputs = saved.drop(2).chunked(2).associate { (tag, text) -> tag to text }
          ReviewEditorDraft(key, inputs, capped.toBoolean())
        },
      )
  }
}

/** A draft for an editor that is shown on its own and does not outlive its composition. */
@Composable
internal fun rememberReviewEditorDraft(row: ReviewRow): ReviewEditorDraft {
  val locale = LocalConfiguration.current.locales[0]
  return remember(row.key) { ReviewEditorDraft.of(row, locale) }
}

/**
 * Sheet opened from a review row; its result is applied to the review, not to storage. The caller
 * owns the [draft]: the sheet is a window of its own and cannot tell whether its row still exists
 * after a restore.
 */
@Composable
internal fun ReviewEditorSheet(
  row: ReviewRow,
  onSave: (ReviewValues) -> Unit,
  onDismiss: () -> Unit,
  modifier: Modifier = Modifier,
  reviewNames: Map<String, ExerciseText> = emptyMap(),
  onTechniqueClick: (TechniqueSheetTarget) -> Unit = {},
  draft: ReviewEditorDraft = rememberReviewEditorDraft(row),
) {
  val sheetState = rememberReviewEditorSheetState()
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, modifier = modifier) {
    ReviewEditorBody(row, onSave, reviewNames, onTechniqueClick, draft)
  }
}

@Composable
internal fun ReviewEditorBody(
  row: ReviewRow,
  onSave: (ReviewValues) -> Unit,
  reviewNames: Map<String, ExerciseText> = emptyMap(),
  onTechniqueClick: (TechniqueSheetTarget) -> Unit = {},
  draft: ReviewEditorDraft = rememberReviewEditorDraft(row),
) {
  val inputs = draft.inputs
  val capped = draft.capped
  val fields = reviewFields(row, capped)

  Column(
    modifier =
      Modifier.fillMaxWidth()
        .imePadding()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
        .sheetBottomInset(),
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
  ) {
    val title = row.title.resolve(reviewNames)
    if (row.technique != null) {
      TechniqueNameLink(
        exerciseName = title,
        onClick = { onTechniqueClick(TechniqueSheetTarget(row.technique, note = row.note)) },
        style = MaterialTheme.typography.titleLarge,
        modifier = Modifier.fillMaxWidth(),
      )
    } else {
      Text(text = title, style = MaterialTheme.typography.titleLarge)
    }
    fields.forEach { field ->
      NumberField(row, field, inputs[field.tag].orEmpty()) { value ->
        draft.inputs += field.tag to value
      }
    }
    if (row.hasTimeCapToggle()) CappedToggle(capped) { draft.capped = it }
    Button(
      onClick = { onSave(editorValues(row, fields, inputs, capped)) },
      enabled = inputsValid(row, fields, inputs, capped),
      modifier =
        Modifier.fillMaxWidth()
          .heightIn(min = AppTheme.sizes.primaryAction)
          .testTag(ReviewEditors.SAVE),
    ) {
      Icon(
        Icons.Default.Check,
        contentDescription = null,
        modifier = Modifier.testTag(ReviewEditors.SAVE_ICON),
      )
      Spacer(Modifier.width(AppTheme.spacing.s))
      Text(stringResource(R.string.summary_save))
    }
  }
}

/**
 * Fields of one row, in reading order. The result of a timed block follows the same formats as the
 * workout result sheet: AMRAP counts rounds and extra reps, for time reads the clock (or the work
 * done once the cap is hit), and EMOM, intervals and Tabata count rounds. A run reads distance and
 * time. A set reads only what the exercise measures; a bodyweight-only set falls back to the set
 * editor's weight and reps.
 */
internal fun reviewFields(row: ReviewRow, capped: Boolean): List<ReviewField> =
  when (row.editor) {
    ReviewEditorKind.Set -> setFields(row)
    ReviewEditorKind.Run -> listOf(ReviewField.Distance, ReviewField.Time)
    ReviewEditorKind.Metcon ->
      when (row.format) {
        BlockFormat.Amrap -> listOf(ReviewField.Rounds, ReviewField.ExtraReps)
        BlockFormat.ForTime ->
          if (capped) listOf(ReviewField.Rounds, ReviewField.ExtraReps)
          else listOf(ReviewField.Time)
        BlockFormat.Emom,
        BlockFormat.Intervals,
        BlockFormat.Tabata -> listOf(ReviewField.Rounds)
        else -> emptyList()
      }
  }

private fun setFields(row: ReviewRow): List<ReviewField> {
  val measures = listOfNotNull(row.plan, row.actual)
  val hasKg = row.loadPrescribed || measures.any { it.kg != null }
  val hasReps = measures.any { it.reps != null }
  val hasTime = measures.any { it.timeSec != null }
  return listOfNotNull(
      ReviewField.Kg.takeIf { hasKg },
      ReviewField.Reps.takeIf { hasReps },
      ReviewField.Time.takeIf { hasTime },
    )
    .ifEmpty { listOf(ReviewField.Kg, ReviewField.Reps) }
}

/** Only for time is "over the cap" a result; the other formats have no clock to hit. */
internal fun ReviewRow.hasTimeCapToggle(): Boolean =
  editor == ReviewEditorKind.Metcon && format == BlockFormat.ForTime

/**
 * Empty clears a field, a whole non-negative count is the only valid rep or round, and weight is a
 * non-negative decimal. A clock must be written as m:ss (or h:mm:ss for long runs). A run needs a
 * positive distance and clock, as in the run log; other rows allow a zero clock.
 */
internal fun fieldValid(row: ReviewRow, field: ReviewField, text: String): Boolean {
  if (text.isBlank()) return true
  val positive =
    row.editor == ReviewEditorKind.Run &&
      (field == ReviewField.Distance || field == ReviewField.Time)
  return when (field) {
    ReviewField.Kg,
    ReviewField.Distance -> decimalValid(text, positive)
    ReviewField.Reps,
    ReviewField.Rounds,
    ReviewField.ExtraReps -> countValid(text)
    ReviewField.Time -> clockValid(text, positive)
  }
}

private fun decimalValid(text: String, positive: Boolean): Boolean {
  val value = text.replace(',', '.').toDoubleOrNull() ?: return false
  return value.isFinite() && if (positive) value > 0.0 else value >= 0.0
}

private fun countValid(text: String): Boolean = text.trim().toIntOrNull()?.let { it >= 0 } ?: false

private fun clockValid(text: String, positive: Boolean): Boolean =
  parseRunClock(text)?.let { if (positive) it > 0 else it >= 0 } ?: false

/** Empty fields are allowed, garbage is not, and a result needs at least one visible value. */
internal fun inputsValid(
  row: ReviewRow,
  fields: List<ReviewField>,
  inputs: Map<String, String>,
  capped: Boolean,
): Boolean {
  val entered = fields.map { it to inputs[it.tag].orEmpty() }
  return entered.all { (field, text) -> fieldValid(row, field, text) } &&
    (entered.any { (_, text) -> text.isNotBlank() } || (row.hasTimeCapToggle() && capped))
}

/**
 * Only fields the sheet currently shows contribute to the fact. The input map is prefilled from the
 * whole extracted fact, so a field hidden by a format or by the cap toggle must not leak into the
 * save; the unused ones stay null, as in the workout result editor.
 */
private fun editorValues(
  row: ReviewRow,
  fields: List<ReviewField>,
  inputs: Map<String, String>,
  capped: Boolean,
): ReviewValues {
  fun number(field: ReviewField) =
    if (field in fields) inputs[field.tag]?.replace(',', '.')?.toDoubleOrNull() else null

  fun count(field: ReviewField) =
    if (field in fields) inputs[field.tag]?.trim()?.toIntOrNull() else null

  fun clock(field: ReviewField) =
    if (field in fields) inputs[field.tag]?.let(::parseRunClock) else null

  return when (row.editor) {
    ReviewEditorKind.Set ->
      ReviewValues(
        kg = number(ReviewField.Kg),
        reps = count(ReviewField.Reps),
        timeSec = clock(ReviewField.Time),
        done = true,
      )
    ReviewEditorKind.Metcon ->
      ReviewValues(
        rounds = count(ReviewField.Rounds),
        extraReps = count(ReviewField.ExtraReps),
        timeSec = clock(ReviewField.Time),
        cappedOut = if (row.hasTimeCapToggle()) capped else false,
        done = true,
      )
    ReviewEditorKind.Run ->
      ReviewValues(
        distanceM = number(ReviewField.Distance),
        timeSec = clock(ReviewField.Time),
        done = true,
      )
  }
}

@Composable
private fun ReviewField.label(): String =
  when (this) {
    ReviewField.Kg -> stringResource(R.string.summary_debrief_kg_label)
    ReviewField.Reps -> stringResource(R.string.summary_debrief_reps_label)
    ReviewField.Time -> stringResource(R.string.summary_debrief_time_label)
    ReviewField.Distance -> stringResource(R.string.summary_debrief_distance_label)
    ReviewField.Rounds -> stringResource(R.string.summary_debrief_rounds_label)
    ReviewField.ExtraReps -> stringResource(R.string.summary_debrief_extra_reps_label)
  }

@Composable
private fun NumberField(
  row: ReviewRow,
  field: ReviewField,
  value: String,
  onChange: (String) -> Unit,
) {
  val invalid = !fieldValid(row, field, value)
  val error =
    if (!invalid) null
    else
      when (field) {
        ReviewField.Time -> stringResource(R.string.summary_debrief_time_error)
        ReviewField.Kg,
        ReviewField.Distance -> stringResource(R.string.summary_debrief_decimal_error)
        else -> stringResource(R.string.summary_debrief_whole_number_error)
      }
  OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(field.label()) },
    isError = invalid,
    supportingText = error?.let { { Text(it) } },
    keyboardOptions = KeyboardOptions(keyboardType = field.keyboardType),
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
