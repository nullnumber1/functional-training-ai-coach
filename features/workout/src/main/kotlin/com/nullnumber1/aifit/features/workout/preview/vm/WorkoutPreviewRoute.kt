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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.label.doseText
import com.nullnumber1.aifit.core.ui.permission.DictationMessagesEffect
import com.nullnumber1.aifit.core.ui.permission.dictationSnackbar
import com.nullnumber1.aifit.core.ui.permission.dispatchDictationPermission
import com.nullnumber1.aifit.core.ui.permission.openAppSettings
import com.nullnumber1.aifit.core.ui.permission.rememberDictationPermissionRequest
import com.nullnumber1.aifit.core.ui.permission.rememberNotificationPermissionThen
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
  blockIndex: Int? = null,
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
  val requestDownloadModel = rememberNotificationPermissionThen {
    viewModel.onSheetEvent(PreviewSheetEvent.Dictation.Download)
  }

  // Two quick taps on Start send two events; the run opens once until this screen is shown again.
  var runOpened by remember { mutableStateOf(false) }
  LifecycleResumeEffect(viewModel) {
    runOpened = false
    onPauseOrDispose {}
  }
  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is PreviewEvent.OpenRun ->
          if (!runOpened) {
            runOpened = true
            currentOnOpenRun(event.id)
          }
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
      feedbackField = viewModel.feedbackField,
      onRework = viewModel::rework,
      onDismissConfirmError = viewModel::dismissConfirmError,
      onCancelRework = { viewModel.onSheetEvent(PreviewSheetEvent.CancelRework) },
      workoutId = workoutId,
      blockIndex = blockIndex,
      onDictate = requestDictation,
      modifier = Modifier.weight(1f).fillMaxWidth().consumeSnackbarInsets(snackbarHostState),
    )
    PreviewSnackbarHost(snackbarHostState)
  }

  PreviewSheets(
    sheet = sheet,
    state = state,
    onEvent = viewModel::onSheetEvent,
    onSave = viewModel::saveItem,
    onDelete = viewModel::deleteItem,
    onSaveTimer = viewModel::saveTimer,
  )

  if ((state as? PreviewUiState.Content)?.modelDownloadDialog == true) {
    SpeechModelDownloadDialog(
      totalBytes = SpeechModel.GigaAmV4.totalBytes,
      onDownload = requestDownloadModel,
      onCancel = { viewModel.onSheetEvent(PreviewSheetEvent.Dictation.DismissDownload) },
    )
  }
}

/** All sheets of the preview; drafts stay in the ViewModel and this host only forwards events. */
@Composable
private fun PreviewSheets(
  sheet: PreviewSheet?,
  state: PreviewUiState,
  onEvent: (PreviewSheetEvent) -> Unit,
  onSave: (Int, Int, Item) -> Unit,
  onDelete: (Int, Int) -> Unit,
  onSaveTimer: (Int, TimerSpec) -> Unit,
) {
  when (sheet) {
    is PreviewSheet.Technique -> TechniqueSheetForPreview(sheet, state, onEvent)
    is PreviewSheet.ItemEdit ->
      ItemEditSheet(
        state = sheet.draft,
        onEvent = { onEvent(PreviewSheetEvent.ItemEdit(it)) },
        onPickExercise = { onEvent(PreviewSheetEvent.OpenPickerFromItem) },
        onSave = { onSave(sheet.block, sheet.item, it) },
        onDelete = { onDelete(sheet.block, sheet.item) },
        onDismiss = { onEvent(PreviewSheetEvent.Dismiss) },
        onTechnique = { onEvent(PreviewSheetEvent.OpenTechniqueFromItem) },
      )
    is PreviewSheet.TimerEdit ->
      TimerEditSheet(
        state = sheet.draft,
        onEvent = { onEvent(PreviewSheetEvent.TimerEdit(it)) },
        onSave = { onSaveTimer(sheet.block, it) },
        onDismiss = { onEvent(PreviewSheetEvent.Dismiss) },
      )
    is PreviewSheet.ExercisePicker ->
      ExercisePickerSheet(
        options = filterOptions(sheet.options, sheet.query),
        query = sheet.query,
        onQueryChange = { onEvent(PreviewSheetEvent.Query(it)) },
        onPick = { onEvent(PreviewSheetEvent.PickExercise(it)) },
        onDismiss = { onEvent(PreviewSheetEvent.Dismiss) },
        onTechnique = { onEvent(PreviewSheetEvent.OpenTechniqueFromOption(it)) },
      )
    null -> Unit
  }
}

/** Technique of a plan row, a draft or a picker row; the source decides dose, note and Edit. */
@Composable
private fun TechniqueSheetForPreview(
  open: PreviewSheet.Technique,
  state: PreviewUiState,
  onEvent: (PreviewSheetEvent) -> Unit,
) {
  val block = (state as? PreviewUiState.Content)?.blocks?.getOrNull(open.block)
  val item = block?.items?.getOrNull(open.item)?.item
  // A technique opened from the draft or a picker row shows that source, not the plan item.
  val draftItem = open.draft?.toItem()
  val fromPicker = open.returnTo is PreviewSheet.ExercisePicker
  TechniqueSheet(
    name = open.content.name,
    images = open.content.images,
    instructions = open.content.instructions,
    nameEnglish = open.content.nameEnglish,
    source = open.content.source,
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
      // A locked block or a started workout opens technique only: the editor would refuse the item.
      if (
        open.returnTo == null &&
          block?.locked != true &&
          (state as? PreviewUiState.Content)?.inProgress != true
      ) {
        { onEvent(PreviewSheetEvent.OpenItem(open.block, open.item)) }
      } else {
        null
      },
    onDismiss = { onEvent(PreviewSheetEvent.Dismiss) },
  )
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
