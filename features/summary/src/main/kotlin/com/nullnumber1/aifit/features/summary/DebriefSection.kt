package com.nullnumber1.aifit.features.summary

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import com.nullnumber1.aifit.core.ai.debrief.DebriefTurn
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.FREE_TEXT_MAX_LENGTH
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.component.ButtonIconLabel
import com.nullnumber1.aifit.core.ui.component.DictationButton
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.NamedTextField
import com.nullnumber1.aifit.core.ui.component.ShapedIcon
import com.nullnumber1.aifit.core.ui.component.SpeechModelWaitingText
import com.nullnumber1.aifit.core.ui.component.breakableAfterHyphens
import com.nullnumber1.aifit.core.ui.component.rememberLimitedInput
import com.nullnumber1.aifit.core.ui.label.formatEditableNumber
import com.nullnumber1.aifit.core.ui.label.formatNumber
import com.nullnumber1.aifit.core.ui.label.formatValueWithUnit
import com.nullnumber1.aifit.core.ui.label.runTimeLabel
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.sign

/** Test hook: locates the exercise title of one review group. */
internal const val SUMMARY_REVIEW_TITLE_TAG = "summary_review_title"

/** Locale of the catalog name shown in a review title. The app supports English and Russian. */
private const val RUSSIAN_LANGUAGE = "ru"

/** Phase-specific body of the voice debrief; no text placeholders while waiting (F19). */
@Composable
internal fun DebriefSection(
  phase: DebriefUiState,
  callbacks: DebriefCallbacks,
  dictationButton: DictationButtonState,
  modelDownloadMb: Pair<Int, Int>?,
  modifier: Modifier = Modifier,
  modelWaiting: Boolean = false,
  /** Catalog text of both languages, so a title follows the locale after a configuration change. */
  reviewNames: Map<String, ExerciseText> = emptyMap(),
  /** Position of what the user has to see first in the current phase. */
  onStartPlaced: (LayoutCoordinates) -> Unit = {},
) {
  // Kept above the phases: a draft restored after a process death meets a phase without its row and
  // is dropped here, instead of waiting in the saved state for the next review (#665).
  var draft by
    rememberSaveable(stateSaver = ReviewEditorDraft.Saver) {
      mutableStateOf<ReviewEditorDraft?>(null)
    }
  val editingRow =
    (phase as? DebriefUiState.Review)?.rows?.firstOrNull { row -> row.key == draft?.key }
  SideEffect { if (editingRow == null) draft = null }
  when (phase) {
    DebriefUiState.Idle -> Unit
    DebriefUiState.Working ->
      Box(
        modifier =
          modifier
            .onPlaced(onStartPlaced)
            .fillMaxWidth()
            .heightIn(min = AppTheme.sizes.touchTarget),
        contentAlignment = Alignment.Center,
      ) {
        LoadingIndicator()
      }
    is DebriefUiState.Question ->
      QuestionBody(
        phase,
        callbacks,
        dictationButton,
        modelDownloadMb,
        modelWaiting,
        modifier,
        onStartPlaced,
      )
    is DebriefUiState.Review -> {
      val locale = LocalConfiguration.current.locales[0]
      ReviewTable(
        rows = phase.rows,
        reviewNames = reviewNames,
        onKgChanged = callbacks.onKgChanged,
        onRowClick = { row -> draft = ReviewEditorDraft.of(row, locale) },
        onTechniqueClick = callbacks.onExerciseClick,
        modifier = modifier.onPlaced(onStartPlaced),
      )
      val openDraft = draft
      if (editingRow != null && openDraft != null) {
        ReviewEditorSheet(
          row = editingRow,
          reviewNames = reviewNames,
          onSave = { values ->
            // A second tap may land before the sheet leaves; the values are already applied.
            if (draft != null) {
              draft = null
              callbacks.onRowEdited(editingRow.key, values)
            }
          },
          onDismiss = { draft = null },
          onTechniqueClick = callbacks.onExerciseClick,
          draft = openDraft,
        )
      }
    }
    is DebriefUiState.Failed -> DebriefError(phase, callbacks, modifier.onPlaced(onStartPlaced))
  }
}

/** The coach's follow-up as one anchored island, like the summary islands above it. */
@Composable
private fun QuestionBody(
  phase: DebriefUiState.Question,
  callbacks: DebriefCallbacks,
  dictationButton: DictationButtonState,
  modelDownloadMb: Pair<Int, Int>?,
  modelWaiting: Boolean,
  modifier: Modifier = Modifier,
  onStartPlaced: (LayoutCoordinates) -> Unit = {},
) {
  // Long earlier turns could push the current question out of the window, so the question itself is
  // the start as soon as there are any.
  val islandIsStart = phase.turns.isEmpty()
  val start = Modifier.onPlaced(onStartPlaced)
  Surface(
    color = MaterialTheme.colorScheme.surfaceContainer,
    contentColor = MaterialTheme.colorScheme.onSurface,
    shape = MaterialTheme.shapes.large,
    modifier =
      modifier
        .then(if (islandIsStart) start else Modifier)
        .fillMaxWidth()
        .testTag(SummaryTags.DEBRIEF_QUESTION_ISLAND),
  ) {
    Column(
      modifier = Modifier.padding(AppTheme.spacing.l),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
    ) {
      // Earlier turns stay inside the island as question and answer rows, not bare lines (F19).
      // The answer keeps its supporting on-role, distinct from the question's onSurface role.
      phase.turns.forEach { turn ->
        Text(
          text = turn.question.breakableAfterHyphens(),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
          modifier = Modifier.testTag(SummaryTags.DEBRIEF_TURN_QUESTION),
        )
        Text(
          text = turn.answer.breakableAfterHyphens(),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.testTag(SummaryTags.DEBRIEF_TURN_ANSWER),
        )
      }
      // The current question sits directly above its field, with the coach anchor as its row lead.
      Row(
        horizontalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
        verticalAlignment = Alignment.CenterVertically,
        modifier = if (islandIsStart) Modifier else start,
      ) {
        ShapedIcon(
          Icons.Default.Person,
          modifier = Modifier.testTag(SummaryTags.DEBRIEF_QUESTION_ANCHOR),
        )
        Text(
          text = phase.text,
          style = MaterialTheme.typography.titleMedium,
          modifier =
            Modifier.weight(1f).semantics { heading() }.testTag(SummaryTags.DEBRIEF_QUESTION_TEXT),
        )
      }
      val input = rememberLimitedInput(phase.answer, FREE_TEXT_MAX_LENGTH, callbacks.onAnswer)
      OutlinedTextField(
        value = input.value,
        onValueChange = input.onValueChange,
        visualTransformation = input.followCursor,
        label = { Text(stringResource(R.string.summary_debrief_answer)) },
        trailingIcon = { DictationButton(state = dictationButton, onClick = callbacks.onDictate) },
        supportingText =
          if (modelWaiting) {
            { SpeechModelWaitingText() }
          } else {
            modelDownloadMb?.let { (downloaded, total) ->
              {
                Text(
                  text =
                    stringResource(
                      R.string.summary_model_download_progress,
                      downloaded,
                      total,
                    ),
                  style = MaterialTheme.typography.bodySmall,
                  color = MaterialTheme.colorScheme.onSurface,
                )
              }
            }
          },
        minLines = 2,
        modifier =
          Modifier.fillMaxWidth()
            .then(input.plainSemantics)
            .testTag(SummaryTags.DEBRIEF_QUESTION_ANSWER),
      )
      EqualOrStackedActions(
        spacing = AppTheme.spacing.s,
        modifier = Modifier.fillMaxWidth().testTag(SummaryTags.DEBRIEF_QUESTION_ACTIONS),
      ) {
        Button(
          onClick = callbacks.onSend,
          enabled = phase.answer.isNotBlank(),
          shape = MaterialTheme.shapes.extraLarge,
          modifier =
            Modifier.heightIn(min = AppTheme.sizes.touchTarget)
              .testTag(SummaryTags.DEBRIEF_QUESTION_SEND),
        ) {
          ButtonIconLabel(
            icon = Icons.AutoMirrored.Filled.Send,
            label = stringResource(R.string.summary_debrief_send),
            iconModifier = Modifier.testTag(SummaryTags.DEBRIEF_QUESTION_SEND_ICON),
            gap = AppTheme.spacing.xs,
          )
        }
        OutlinedButton(
          onClick = callbacks.onEnough,
          shape = MaterialTheme.shapes.extraLarge,
          modifier =
            Modifier.heightIn(min = AppTheme.sizes.touchTarget)
              .testTag(SummaryTags.DEBRIEF_QUESTION_ENOUGH),
        ) {
          Text(stringResource(R.string.summary_debrief_enough))
        }
      }
    }
  }
}

/**
 * Lays out the actions as equal halves of the row, like a weighted row, while every action fits its
 * half unbroken; otherwise they stack at full width. A large font or a narrow screen then never
 * splits a label inside a word, and the common case keeps its equal-width pair.
 */
@Composable
private fun EqualOrStackedActions(
  spacing: Dp,
  modifier: Modifier = Modifier,
  content: @Composable () -> Unit,
) {
  Layout(content = content, modifier = modifier) { measurables, constraints ->
    val gap = spacing.roundToPx()
    val width = constraints.maxWidth
    val available = (width - gap * (measurables.size - 1)).coerceAtLeast(0)
    val share = available / measurables.size.coerceAtLeast(1)
    val sideBySide = measurables.all { it.maxIntrinsicWidth(Constraints.Infinity) <= share }
    if (sideBySide) {
      // Widths are split as a weighted row splits them: each action gets the rounded share and the
      // rounding error is paid back one pixel at a time from the first action on.
      val rounded = (available.toFloat() / measurables.size).roundToInt()
      var remainder = available - rounded * measurables.size
      val placeables = measurables.map { measurable ->
        val correction = remainder.sign
        remainder -= correction
        measurable.measure(Constraints.fixedWidth((rounded + correction).coerceAtLeast(0)))
      }
      layout(width, placeables.maxOfOrNull { it.height } ?: 0) {
        var x = 0
        placeables.forEach {
          it.placeRelative(x, 0)
          x += it.width + gap
        }
      }
    } else {
      val placeables = measurables.map { it.measure(Constraints.fixedWidth(width)) }
      layout(width, placeables.sumOf { it.height } + gap * (placeables.size - 1)) {
        var y = 0
        placeables.forEach {
          it.placeRelative(0, y)
          y += it.height + gap
        }
      }
    }
  }
}

/**
 * Resolves a title against the current configuration. A catalog exercise keeps only its id in the
 * state, so a language change after the review was built still shows the name in the new language.
 */
@Composable
internal fun ReviewTitle.resolve(reviewNames: Map<String, ExerciseText> = emptyMap()): String =
  when (this) {
    is ReviewTitle.Text -> value
    is ReviewTitle.Resource -> stringResource(res)
    is ReviewTitle.Catalog -> {
      val locale = LocalConfiguration.current.locales[0]
      val text = reviewNames[exerciseId]
      val resolved =
        if (locale.language.equals(RUSSIAN_LANGUAGE, ignoreCase = true)) {
          text?.nameLocal?.takeIf { it.isNotBlank() } ?: text?.nameEnglish
        } else {
          text?.nameEnglish
        }
      resolved ?: stringResource(R.string.summary_debrief_exercise_unknown)
    }
  }

/** The single dense plan-versus-actual table; groups share one plan position (DESIGN.md). */
@Composable
private fun ReviewTable(
  rows: List<ReviewRow>,
  reviewNames: Map<String, ExerciseText>,
  onKgChanged: (String, Double?) -> Unit,
  onRowClick: (ReviewRow) -> Unit,
  onTechniqueClick: (TechniqueSheetTarget) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xs)) {
    Row(modifier = Modifier.fillMaxWidth()) {
      Text(
        text = stringResource(R.string.summary_debrief_plan),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.weight(1f),
      )
      Text(
        text = stringResource(R.string.summary_debrief_actual),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.weight(1f),
      )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    val titles = rows.map { it.title.resolve(reviewNames) }
    val places = placesByTitle(rows, titles)
    var previousGroup: String? = null
    rows.forEachIndexed { index, row ->
      val group = reviewGroupKey(row.key)
      val title = titles[index]
      if (group != previousGroup) {
        val technique = row.technique
        // The title is the exercise name row: tapping it opens its technique, while the value cells
        // below keep their own edit action. The whole row is a proper 48 dp touch target.
        Row(
          modifier =
            Modifier.fillMaxWidth()
              .heightIn(min = AppTheme.sizes.touchTarget)
              .then(
                if (technique != null) {
                  Modifier.clickable(
                      onClick = {
                        onTechniqueClick(
                          TechniqueSheetTarget(content = technique, note = row.note),
                        )
                      },
                      onClickLabel = stringResource(CoreR.string.technique_open, title),
                      role = Role.Button,
                    )
                    .testTag("$SUMMARY_REVIEW_TITLE_TAG:${row.key}")
                } else {
                  Modifier
                },
              ),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Text(text = title, style = MaterialTheme.typography.titleMedium)
        }
        previousGroup = group
      }
      val locale = LocalConfiguration.current.locales[0]
      val planLines = row.plan.lines()
      // A fact can exist with every field unknown; its cell still has to say so (F19). An empty
      // plan stays blank: the marker is about the result.
      val kgFieldName =
        if (row.editableKg) actualWeightName(row.key, title, places[title].orEmpty()) else null
      val actualLines = row.actual.lines(kgFieldName).ifEmpty { listOf(ReviewLine.NotRecorded) }
      Column(
        modifier =
          Modifier.fillMaxWidth()
            .clickable(
              onClick = { onRowClick(row) },
              onClickLabel = stringResource(R.string.summary_debrief_edit_row),
            )
            .testTag("summary-review-row-${row.key}")
            .padding(vertical = AppTheme.spacing.xs),
        verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
      ) {
        // The first plan and actual lines align on their first baseline: the value inside the kg
        // field reports the baseline of its text, so the plan line sits on the same line as the
        // entered weight, and two plain lines share it as well.
        Row(modifier = Modifier.fillMaxWidth()) {
          ReviewLineContent(
            planLines.firstOrNull(),
            key = row.key,
            revision = row.revision,
            locale = locale,
            onKgChanged = onKgChanged,
            modifier = Modifier.weight(1f).alignByBaseline(),
          )
          ReviewLineContent(
            actualLines.firstOrNull(),
            key = row.key,
            revision = row.revision,
            locale = locale,
            onKgChanged = onKgChanged,
            modifier = Modifier.weight(1f).alignByBaseline(),
          )
        }
        if (planLines.size > 1 || actualLines.size > 1) {
          Row(modifier = Modifier.fillMaxWidth()) {
            ReviewLines(
              planLines.drop(1),
              key = row.key,
              revision = row.revision,
              locale = locale,
              onKgChanged = onKgChanged,
              modifier = Modifier.weight(1f),
            )
            ReviewLines(
              actualLines.drop(1),
              key = row.key,
              revision = row.revision,
              locale = locale,
              onKgChanged = onKgChanged,
              modifier = Modifier.weight(1f),
            )
          }
        }
      }
      HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
  }
}

/**
 * Name of a weight field for a screen reader; the table shows its parts in other places. The block
 * and the item are parts of the name only when the exercise has several [places] in the plan, so
 * the exercise and the set do not tell the fields apart.
 */
@Composable
private fun actualWeightName(key: String, exercise: String, places: Set<ItemPlace>): String {
  val (blockIndex, itemIndex, setIndex) =
    setRowIndices(key) ?: return stringResource(R.string.summary_debrief_actual_weight, exercise)
  val block = blockIndex + 1
  val item = itemIndex + 1
  val set = setIndex + 1
  val inSeveralBlocks = places.any { it.block != blockIndex }
  val repeatsInBlock = places.count { it.block == blockIndex } > 1
  return when {
    inSeveralBlocks && repeatsInBlock ->
      stringResource(
        R.string.summary_debrief_block_item_set_actual_weight,
        exercise,
        block,
        item,
        set,
      )
    inSeveralBlocks ->
      stringResource(R.string.summary_debrief_block_set_actual_weight, exercise, block, set)
    repeatsInBlock ->
      stringResource(R.string.summary_debrief_item_set_actual_weight, exercise, item, set)
    else -> stringResource(R.string.summary_debrief_set_actual_weight, exercise, set)
  }
}

/**
 * One value line of a review cell, in the order the cell shows its values. The table renders the
 * first plan and actual line together so they can share a baseline, and the rest below.
 */
private sealed interface ReviewLine {
  /** [name] tells a screen reader which weight the field holds. */
  data class KgField(val kg: Double?, val name: String) : ReviewLine

  data class Kg(val kg: Double) : ReviewLine

  data class Reps(val count: Int) : ReviewLine

  data class Time(val seconds: Int) : ReviewLine

  data class Distance(val meters: Double) : ReviewLine

  data class Rounds(val count: Int) : ReviewLine

  data class ExtraReps(val count: Int) : ReviewLine

  data object Capped : ReviewLine

  data object NotRecorded : ReviewLine

  data object Skipped : ReviewLine
}

/**
 * Splits a cell into lines, keeping the order and the "not recorded" / "skipped" markers. A cell
 * with a [kgFieldName] has an editable weight.
 */
private fun ReviewValues?.lines(kgFieldName: String? = null): List<ReviewLine> {
  val values = this ?: return listOf(ReviewLine.NotRecorded)
  return buildList {
    if (!values.done) add(ReviewLine.Skipped)
    // Every done set has a weight cell, even when the debrief did not extract a kg value. A
    // skipped set or a run has no cell and is not reported as missing a weight.
    if (kgFieldName != null && values.done) add(ReviewLine.KgField(values.kg, kgFieldName))
    else values.kg?.let { add(ReviewLine.Kg(it)) }
    values.reps?.let { add(ReviewLine.Reps(it)) }
    values.timeSec?.let { add(ReviewLine.Time(it)) }
    values.distanceM?.let { add(ReviewLine.Distance(it)) }
    values.rounds?.let { add(ReviewLine.Rounds(it)) }
    values.extraReps?.let { add(ReviewLine.ExtraReps(it)) }
    if (values.cappedOut == true) add(ReviewLine.Capped)
  }
}

/** Stacks the remaining lines of one cell under its first line. */
@Composable
private fun ReviewLines(
  lines: List<ReviewLine>,
  key: String,
  revision: Int,
  locale: Locale,
  onKgChanged: (String, Double?) -> Unit,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.xxs),
  ) {
    lines.forEach {
      ReviewLineContent(
        it,
        key = key,
        revision = revision,
        locale = locale,
        onKgChanged = onKgChanged,
      )
    }
  }
}

@Composable
private fun ReviewLineContent(
  line: ReviewLine?,
  key: String,
  revision: Int,
  locale: Locale,
  onKgChanged: (String, Double?) -> Unit,
  modifier: Modifier = Modifier,
) {
  if (line == null) {
    // A cell with no value keeps its column width so the other column stays in place.
    Box(modifier)
    return
  }
  // Dose captions come from the shared label helpers, so a metcon cap reads like the run screen
  // ("12 min" / "1 min 30 s") instead of a bare number of seconds.
  val valuePattern = stringResource(CoreR.string.value_with_unit)
  val hoursUnit = stringResource(CoreR.string.dose_unit_hours)
  val minutesUnit = stringResource(CoreR.string.dose_unit_minutes)
  val secondsUnit = stringResource(CoreR.string.dose_unit_seconds)
  val kgUnit = stringResource(CoreR.string.dose_unit_kg)
  val metersUnit = stringResource(CoreR.string.dose_unit_meters)
  when (line) {
    is ReviewLine.KgField ->
      EditableKg(
        key = key,
        revision = revision,
        kg = line.kg,
        name = line.name,
        locale = locale,
        modifier = modifier,
      ) {
        onKgChanged(key, it)
      }
    is ReviewLine.Kg ->
      ValueText(formatValueWithUnit(valuePattern, formatNumber(line.kg, locale), kgUnit), modifier)
    is ReviewLine.Reps ->
      ValueText(
        formatValueWithUnit(
          valuePattern,
          line.count.toString(),
          pluralStringResource(CoreR.plurals.dose_unit_reps, line.count),
        ),
        modifier,
      )
    is ReviewLine.Time ->
      ValueText(
        runTimeLabel(line.seconds, hoursUnit, minutesUnit, secondsUnit, valuePattern),
        modifier,
      )
    is ReviewLine.Distance ->
      ValueText(
        formatValueWithUnit(valuePattern, formatNumber(line.meters, locale), metersUnit),
        modifier,
      )
    is ReviewLine.Rounds ->
      ValueText(
        formatValueWithUnit(
          valuePattern,
          line.count.toString(),
          pluralStringResource(CoreR.plurals.dose_unit_rounds, line.count),
        ),
        modifier,
      )
    is ReviewLine.ExtraReps ->
      ValueText(
        formatValueWithUnit(
          valuePattern,
          line.count.toString(),
          pluralStringResource(CoreR.plurals.dose_unit_reps, line.count),
        ),
        modifier,
      )
    ReviewLine.Capped -> ValueText(stringResource(R.string.summary_debrief_capped), modifier)
    ReviewLine.NotRecorded ->
      ValueText(stringResource(R.string.summary_debrief_not_recorded), modifier)
    ReviewLine.Skipped -> ValueText(stringResource(R.string.summary_debrief_skipped), modifier)
  }
}

@Composable
private fun ValueText(text: String, modifier: Modifier = Modifier) {
  Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurface,
    modifier = modifier,
  )
}

@Composable
private fun EditableKg(
  key: String,
  revision: Int,
  kg: Double?,
  name: String,
  locale: Locale,
  modifier: Modifier = Modifier,
  onChange: (Double?) -> Unit,
) {
  // A full editor save bumps the revision and refreshes the field; inline typing keeps its text.
  var text by
    remember(key, revision, locale) {
      mutableStateOf(kg?.let { formatEditableNumber(it, locale) }.orEmpty())
    }
  NamedTextField(name) { nameSlot ->
    OutlinedTextField(
      value = text,
      onValueChange = { value ->
        text = value
        onChange(value.replace(',', '.').toDoubleOrNull())
      },
      trailingIcon = nameSlot,
      // The unit is an inline suffix instead of a floating label: without the label the value text
      // is centered in the field, on the same line as the plan value beside it.
      suffix = {
        Text(
          text = stringResource(CoreR.string.dose_unit_kg),
          style = MaterialTheme.typography.bodyMedium,
        )
      },
      textStyle = MaterialTheme.typography.bodyMedium,
      singleLine = true,
      modifier = modifier.fillMaxWidth().testTag("summary-review-kg-$key"),
    )
  }
}

@Composable
private fun DebriefError(
  phase: DebriefUiState.Failed,
  callbacks: DebriefCallbacks,
  modifier: Modifier = Modifier,
) {
  Column(
    modifier = modifier,
    verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s),
  ) {
    Text(
      text = stringResource(R.string.summary_debrief_error_title),
      style = MaterialTheme.typography.titleMedium,
      // The error tone over the tonal summary background drops below 4.5:1 in dark theme; the
      // heading reads as the error by its words, as in the shared ErrorState.
      color = MaterialTheme.colorScheme.onSurface,
      modifier = Modifier.semantics { heading() },
    )
    Text(
      text = stringResource(R.string.summary_debrief_error_body),
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.onSurface,
    )
    EqualOrStackedActions(
      spacing = AppTheme.spacing.s,
      modifier = Modifier.fillMaxWidth().testTag(SummaryTags.DEBRIEF_ERROR_ACTIONS),
    ) {
      Button(
        onClick = callbacks.onRetry,
        shape = MaterialTheme.shapes.extraLarge,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget)
            .testTag(SummaryTags.DEBRIEF_ERROR_RETRY),
      ) {
        Text(stringResource(R.string.summary_retry))
      }
      OutlinedButton(
        onClick = callbacks.onSaveWithoutDetails,
        shape = MaterialTheme.shapes.extraLarge,
        modifier =
          Modifier.heightIn(min = AppTheme.sizes.touchTarget)
            .testTag(SummaryTags.DEBRIEF_ERROR_SAVE_WITHOUT),
      ) {
        Text(stringResource(R.string.summary_debrief_save_without))
      }
    }
  }
}

private val previewCallbacks =
  DebriefCallbacks({}, {}, {}, {}, { _, _ -> }, { _, _ -> }, {}, {}, {}, {})

@Preview
@Composable
private fun QuestionPreview() {
  AppTheme {
    Surface {
      DebriefSection(
        phase =
          DebriefUiState.Question(
            "How many reps did you do on the squats?",
            listOf(DebriefTurn("How was the metcon?", "Five rounds.")),
            "",
            0,
          ),
        callbacks = previewCallbacks,
        dictationButton = DictationButtonState.Idle,
        modelDownloadMb = null,
      )
    }
  }
}

@Preview
@Composable
private fun ReviewPreview() {
  AppTheme {
    Surface {
      DebriefSection(
        phase =
          DebriefUiState.Review(
            listOf(
              ReviewRow(
                "s:0:0:0",
                ReviewTitle.Text("Back squat"),
                ReviewValues(60.0, 8),
                ReviewValues(62.5, 6, done = true),
                editableKg = true,
              ),
              ReviewRow(
                "s:0:0:1",
                ReviewTitle.Text("Back squat"),
                ReviewValues(60.0, 8),
                null,
              ),
            ),
          ),
        callbacks = previewCallbacks,
        dictationButton = DictationButtonState.Idle,
        modelDownloadMb = null,
      )
    }
  }
}

@Preview
@Composable
private fun ErrorPreview() {
  AppTheme {
    Surface {
      DebriefSection(
        phase = DebriefUiState.Failed(AiFailureKind.Offline),
        callbacks = previewCallbacks,
        dictationButton = DictationButtonState.Idle,
        modelDownloadMb = null,
      )
    }
  }
}
