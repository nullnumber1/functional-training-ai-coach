package com.nullnumber1.aifit.features.workout.run.vm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.ui.component.AppIcons
import com.nullnumber1.aifit.core.ui.component.AppModalBottomSheet
import com.nullnumber1.aifit.core.ui.component.BlockHeader
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.component.DoseChipRow
import com.nullnumber1.aifit.core.ui.component.island.IslandGroup
import com.nullnumber1.aifit.core.ui.component.island.IslandRow
import com.nullnumber1.aifit.core.ui.label.doseParts
import com.nullnumber1.aifit.core.ui.label.timerParts
import com.nullnumber1.aifit.core.ui.modifier.sheetBottomInset
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.ThemeMode
import com.nullnumber1.aifit.core.ui.theme.ThemeSettings
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.preview.FeedbackBar
import kotlin.time.TimeSource

/**
 * The sheet opens fully expanded: with the keyboard shown, the feedback field and Rework must stay
 * reachable. Omitting PartiallyExpanded from the enabled values skips that detent entirely.
 */
@Composable
internal fun rememberRunAdjustSheetState(): SheetState =
  rememberBottomSheetState(
    initialValue = SheetValue.Hidden,
    enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
  )

/** Secondary choice during a run: the preview's feedback field and the remaining blocks (F6). */
@Composable
internal fun RunAdjustSheet(
  draft: RunAdjustments,
  onEvent: (RunAdjustEvent) -> Unit,
  onDismiss: () -> Unit,
  snackbarHostState: SnackbarHostState,
  timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
  val sheetState = rememberRunAdjustSheetState()
  AppModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
    RunAdjustSheetContent(draft, onEvent, snackbarHostState, timeSource)
  }
}

/**
 * Sheet body without the modal window, so it can be previewed and captured in screenshots. The
 * Route collects dictation messages once and shares its [snackbarHostState]: while this sheet is
 * open its host sits above the scrim, so the Retry action stays reachable (F11).
 */
@Composable
internal fun RunAdjustSheetContent(
  draft: RunAdjustments,
  onEvent: (RunAdjustEvent) -> Unit,
  snackbarHostState: SnackbarHostState,
  timeSource: TimeSource.WithComparableMarks = TimeSource.Monotonic,
) {
  // The host is a sibling below the body: a snackbar takes its own height instead of covering the
  // bottom of the sheet. The body keeps its wrap-content size so a compact sheet stays compact.
  Column(Modifier.fillMaxWidth()) {
    Column(
      modifier =
        Modifier.then(
            if (snackbarHostState.currentSnackbarData != null) {
              Modifier.consumeWindowInsets(WindowInsets.ime)
            } else {
              Modifier
            },
          )
          .fillMaxWidth()
          .imePadding()
          .verticalScroll(rememberScrollState())
          .padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
          .sheetBottomInset(),
      verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.m),
    ) {
      Text(
        text = stringResource(R.string.run_adjust),
        style = MaterialTheme.typography.headlineSmall,
      )
      FeedbackBar(
        feedback = draft.feedback,
        reworking = draft.reworking,
        error = draft.error,
        confirmError = false,
        onFeedbackChange = { onEvent(RunAdjustEvent.FeedbackChange(it)) },
        onRework = { onEvent(RunAdjustEvent.Rework) },
        onDismissConfirmError = {},
        onDictate = { onEvent(RunAdjustEvent.Dictation.Toggle) },
        dictationButton = draft.dictationButton ?: DictationButtonState.Idle,
        modelDownloadMb = draft.modelDownloadMb,
        modelWaiting = draft.modelWaiting,
        dictationAvailable = draft.dictationButton != null,
        timeSource = timeSource,
      )
      if (draft.blocks.isEmpty()) {
        Text(
          text = stringResource(R.string.run_adjust_no_blocks),
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      } else {
        draft.blocks.forEach { block -> EditableBlock(block, onEvent) }
      }
    }
    SnackbarHost(
      hostState = snackbarHostState,
      modifier =
        Modifier.fillMaxWidth()
          .then(
            if (snackbarHostState.currentSnackbarData != null) {
              Modifier.imePadding().padding(top = AppTheme.spacing.xs)
            } else {
              Modifier
            },
          ),
    )
  }
}

@Composable
private fun EditableBlock(block: BlockUi, onEvent: (RunAdjustEvent) -> Unit) {
  val timer = timerParts(block.format, block.timer)
  Column(verticalArrangement = Arrangement.spacedBy(AppTheme.spacing.s)) {
    BlockHeader(kind = block.kind, format = block.format, timerParts = timer)
    IslandGroup(title = null) {
      if (timer.isNotEmpty()) {
        row("timer:${block.index}") {
          IslandRow(
            headline = stringResource(R.string.preview_timer),
            leading = AppIcons.Stopwatch,
            onClick = { onEvent(RunAdjustEvent.OpenTimer(block.index)) },
          )
        }
      }
      block.items.forEach { item ->
        row("item:${block.index}:${item.index}") {
          IslandRow(
            headline = item.name,
            headlineStyle = MaterialTheme.typography.titleMedium,
            supportingContent = {
              val dose = doseParts(item.item)
              if (dose.isNotEmpty()) DoseChipRow(dose)
            },
            onClick = { onEvent(RunAdjustEvent.OpenItem(block.index, item.index)) },
          )
        }
      }
      row("add:${block.index}") {
        val addDescription =
          stringResource(R.string.preview_add_exercise_description, block.index + 1)
        IslandRow(
          headline = stringResource(R.string.preview_add_exercise),
          modifier = Modifier.semantics { contentDescription = addDescription },
          leading = Icons.Default.Add,
          onClick = { onEvent(RunAdjustEvent.OpenPicker(block.index)) },
        )
      }
    }
  }
}

@Preview
@Composable
private fun RunAdjustSheetLightPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Light)) {
    Surface {
      RunAdjustSheetContent(
        RunAdjustments(dictationButton = DictationButtonState.Idle),
        {},
        remember { SnackbarHostState() },
      )
    }
  }

@Preview
@Composable
private fun RunAdjustSheetDarkPreview() =
  AppTheme(ThemeSettings(mode = ThemeMode.Dark)) {
    Surface {
      RunAdjustSheetContent(
        RunAdjustments(dictationButton = DictationButtonState.Idle),
        {},
        remember { SnackbarHostState() },
      )
    }
  }
