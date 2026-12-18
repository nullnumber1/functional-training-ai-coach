package com.nullnumber1.aifit.features.workout.preview.vm

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.label.doseText
import com.nullnumber1.aifit.core.ui.permission.DictationMessagesEffect
import com.nullnumber1.aifit.core.ui.permission.dictationSnackbar
import com.nullnumber1.aifit.core.ui.permission.dispatchDictationPermission
import com.nullnumber1.aifit.core.ui.permission.openAppSettings
import com.nullnumber1.aifit.core.ui.permission.rememberDictationPermissionRequest
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheet
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.edit.ExercisePickerSheet
import com.nullnumber1.aifit.features.workout.edit.ItemEditSheet
import com.nullnumber1.aifit.features.workout.edit.TimerEditSheet
import com.nullnumber1.aifit.features.workout.edit.filterOptions
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import com.nullnumber1.aifit.features.workout.preview.PreviewUiState
import com.nullnumber1.aifit.features.workout.preview.WorkoutPreviewScreen

/** Connected preview: the screens and their sheets stay stateless, all events go to the VM. */
@Composable
fun WorkoutPreviewRoute(
  viewModel: WorkoutPreviewViewModel,
  onBack: () -> Unit,
  onOpenRun: (String) -> Unit,
  modifier: Modifier = Modifier,
  workoutId: String = "",
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val sheet by viewModel.sheet.collectAsStateWithLifecycle()
  val currentOnBack by rememberUpdatedState(onBack)
  val currentOnOpenRun by rememberUpdatedState(onOpenRun)
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val microphoneText = stringResource(R.string.preview_no_microphone)
  val noSpeechText = stringResource(R.string.preview_no_speech)
  val recognitionText = stringResource(R.string.preview_recognition_failed)
  val downloadFailedText = stringResource(R.string.preview_model_download_failed)
  val editRejectedText = stringResource(R.string.preview_edit_rejected)
  val retryText = stringResource(R.string.preview_retry)
  val openSettingsText = stringResource(CoreUiR.string.dictation_open_settings)
  val messageTexts =
    mapOf(
      PreviewMessage.Microphone to microphoneText,
      PreviewMessage.MicrophonePermanentlyDenied to microphoneText,
      PreviewMessage.NoSpeech to noSpeechText,
      PreviewMessage.RecognitionFailed to recognitionText,
      PreviewMessage.ModelDownloadFailed to downloadFailedText,
      PreviewMessage.EditRejected to editRejectedText,
    )
  val requestDictation = rememberDictationPermissionRequest { result ->
    dispatchDictationPermission(
      result,
      onGranted = { viewModel.onSheetEvent(PreviewSheetEvent.Dictation.Toggle) },
      onDenied = {
        viewModel.onSheetEvent(PreviewSheetEvent.Dictation.PermissionDenied)
      },
      onDeniedPermanently = {
        viewModel.onSheetEvent(PreviewSheetEvent.Dictation.PermissionDeniedPermanently)
      },
    )
  }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is PreviewEvent.OpenRun -> currentOnOpenRun(event.id)
      }
    }
  }
  DictationMessagesEffect(viewModel.messageEvents, snackbarHostState) { message ->
    dictationSnackbar(
      message = messageTexts.getValue(message),
      isPermanent = message == PreviewMessage.MicrophonePermanentlyDenied,
      isDownloadFailed = message == PreviewMessage.ModelDownloadFailed,
      retryText = retryText,
      openSettingsText = openSettingsText,
      onRetry = { viewModel.onSheetEvent(PreviewSheetEvent.Dictation.Download) },
      onOpenSettings = context::openAppSettings,
    )
  }

  // The host is a sibling below the screen: a snackbar takes its own height and lifts the
  // Start workout button instead of covering it. Empty hosts measure to zero.
  Column(modifier = modifier.fillMaxSize()) {
    WorkoutPreviewScreen(
      state = state,
      onBack = currentOnBack,
      onStart = viewModel::start,
      onItemClick = { block, item ->
        viewModel.onSheetEvent(PreviewSheetEvent.OpenTechnique(block, item))
      },
      onTimerClick = { block -> viewModel.onSheetEvent(PreviewSheetEvent.OpenTimer(block)) },
      onAddItem = { block -> viewModel.onSheetEvent(PreviewSheetEvent.OpenPicker(block)) },
      onConfirmSuggestion = viewModel::confirmSuggestion,
      onFeedbackChange = viewModel::onFeedbackChange,
      onRework = viewModel::rework,
      onDismissConfirmError = viewModel::dismissConfirmError,
      onCancelRework = { viewModel.onSheetEvent(PreviewSheetEvent.CancelRework) },
      workoutId = workoutId,
      onDictate = requestDictation,
      modifier = Modifier.weight(1f).fillMaxWidth().consumeSnackbarInsets(snackbarHostState),
    )
    PreviewSnackbarHost(snackbarHostState)
  }

  when (val current = sheet) {
    is PreviewSheet.Technique -> {
      val item =
        (state as? PreviewUiState.Content)
          ?.blocks
          ?.getOrNull(current.block)
          ?.items
          ?.getOrNull(current.item)
          ?.item
      // A technique opened from the draft or a picker row shows that source, not the plan item.
      val draftItem = current.draft?.toItem()
      val fromPicker = current.returnTo is PreviewSheet.ExercisePicker
      TechniqueSheet(
        name = current.content.name,
        images = current.content.images,
        instructions = current.content.instructions,
        nameEnglish = current.content.nameEnglish,
        source = current.content.source,
        doseText =
          when {
            draftItem != null -> doseText(draftItem)
            fromPicker -> null
            else -> item?.let { doseText(it) }
          },
        note =
          when {
            draftItem != null -> draftItem.note ?: draftItem.newExercise?.description
            fromPicker -> null
            else -> item?.let { it.note ?: it.newExercise?.description }
          },
        onEdit =
          if (current.returnTo == null) {
            { viewModel.onSheetEvent(PreviewSheetEvent.OpenItem(current.block, current.item)) }
          } else {
            null
          },
        onDismiss = { viewModel.onSheetEvent(PreviewSheetEvent.Dismiss) },
      )
    }
    is PreviewSheet.ItemEdit ->
      ItemEditSheet(
        state = current.draft,
        onEvent = { viewModel.onSheetEvent(PreviewSheetEvent.ItemEdit(it)) },
        onPickExercise = { viewModel.onSheetEvent(PreviewSheetEvent.OpenPickerFromItem) },
        onSave = { viewModel.saveItem(current.block, current.item, it) },
        onDelete = { viewModel.deleteItem(current.block, current.item) },
        onDismiss = { viewModel.onSheetEvent(PreviewSheetEvent.Dismiss) },
        onTechnique = { viewModel.onSheetEvent(PreviewSheetEvent.OpenTechniqueFromItem) },
      )
    is PreviewSheet.TimerEdit ->
      TimerEditSheet(
        state = current.draft,
        onEvent = { viewModel.onSheetEvent(PreviewSheetEvent.TimerEdit(it)) },
        onSave = { viewModel.saveTimer(current.block, it) },
        onDismiss = { viewModel.onSheetEvent(PreviewSheetEvent.Dismiss) },
      )
    is PreviewSheet.ExercisePicker ->
      ExercisePickerSheet(
        options = filterOptions(current.options, current.query),
        query = current.query,
        onQueryChange = { viewModel.onSheetEvent(PreviewSheetEvent.Query(it)) },
        onPick = { viewModel.onSheetEvent(PreviewSheetEvent.PickExercise(it)) },
        onDismiss = { viewModel.onSheetEvent(PreviewSheetEvent.Dismiss) },
        onTechnique = { viewModel.onSheetEvent(PreviewSheetEvent.OpenTechniqueFromOption(it)) },
      )
    null -> Unit
  }

  if ((state as? PreviewUiState.Content)?.modelDownloadDialog == true) {
    SpeechModelDownloadDialog(
      totalBytes = SpeechModel.GigaAmV4.totalBytes,
      onDownload = { viewModel.onSheetEvent(PreviewSheetEvent.Dictation.Download) },
      onCancel = { viewModel.onSheetEvent(PreviewSheetEvent.Dictation.DismissDownload) },
    )
  }
}

/** While a snackbar is visible the screen consumes the bottom insets its sibling host pads. */
@Composable
private fun Modifier.consumeSnackbarInsets(snackbarHostState: SnackbarHostState): Modifier =
  then(
    if (snackbarHostState.currentSnackbarData != null) {
      Modifier.consumeWindowInsets(WindowInsets.navigationBars.union(WindowInsets.ime))
    } else {
      Modifier
    },
  )

/** Hosts the route's snackbar below the screen; only a visible one reserves layout space. */
@Composable
private fun PreviewSnackbarHost(hostState: SnackbarHostState) {
  SnackbarHost(
    hostState = hostState,
    modifier =
      Modifier.fillMaxWidth()
        .then(
          if (hostState.currentSnackbarData != null) {
            Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
              .padding(top = AppTheme.spacing.xs)
          } else {
            Modifier
          },
        ),
  )
}
