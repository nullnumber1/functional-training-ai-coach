package com.nullnumber1.aifit.features.summary.vm

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.label.labelRes
import com.nullnumber1.aifit.core.ui.permission.DictationMessagesEffect
import com.nullnumber1.aifit.core.ui.permission.dictationSnackbar
import com.nullnumber1.aifit.core.ui.permission.dispatchDictationPermission
import com.nullnumber1.aifit.core.ui.permission.openAppSettings
import com.nullnumber1.aifit.core.ui.permission.rememberDictationPermissionRequest
import com.nullnumber1.aifit.core.ui.permission.rememberNotificationPermissionThen
import com.nullnumber1.aifit.core.ui.technique.BlockSheetHost
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetHost
import com.nullnumber1.aifit.core.ui.technique.TechniqueSheetTarget
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.DebriefCallbacks
import com.nullnumber1.aifit.features.summary.R
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.SummaryScreen

/** Connected summary screen: events go to [viewModel], leaving the screen reports [onDone]. */
@Composable
fun SummaryRoute(
  viewModel: SummaryViewModel,
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val currentOnDone by rememberUpdatedState(onDone)
  val snackbarHostState = remember { SnackbarHostState() }
  var technique by remember { mutableStateOf<TechniqueSheetTarget?>(null) }
  var openBlock by remember { mutableStateOf<Int?>(null) }
  val context = LocalContext.current
  val saveErrorText = stringResource(R.string.summary_save_error)
  val microphoneText = stringResource(R.string.summary_no_microphone)
  val noSpeechText = stringResource(R.string.summary_no_speech)
  val recognitionText = stringResource(R.string.summary_recognition_failed)
  val downloadFailedText = stringResource(R.string.summary_model_download_failed)
  val retryText = stringResource(R.string.summary_retry)
  val openSettingsText = stringResource(CoreUiR.string.dictation_open_settings)
  val messageTexts =
    mapOf(
      SummaryMessage.Microphone to microphoneText,
      SummaryMessage.MicrophonePermanentlyDenied to microphoneText,
      SummaryMessage.NoSpeech to noSpeechText,
      SummaryMessage.RecognitionFailed to recognitionText,
      SummaryMessage.ModelDownloadFailed to downloadFailedText,
    )
  val requestDictation = rememberDictationPermissionRequest { result ->
    dispatchDictationPermission(
      result,
      onGranted = viewModel::onDictate,
      onDenied = { viewModel.onDictationPermissionDenied() },
      onDeniedPermanently = { viewModel.onDictationPermissionDenied(permanent = true) },
    )
  }
  val requestDownloadModel = rememberNotificationPermissionThen(viewModel::downloadModel)
  val debriefCallbacks =
    DebriefCallbacks(
      onContinue = { viewModel.onEvent(Event.Continue) },
      onAnswer = { viewModel.onEvent(Event.DebriefAnswerChanged(it)) },
      onSend = { viewModel.onEvent(Event.SendAnswer) },
      onEnough = { viewModel.onEvent(Event.Enough) },
      onKgChanged = { key, kg -> viewModel.onEvent(Event.ReviewKgChanged(key, kg)) },
      onRowEdited = { key, values -> viewModel.onEvent(Event.ReviewRowEdited(key, values)) },
      onRetry = { viewModel.onEvent(Event.Retry) },
      onSaveWithoutDetails = { viewModel.onEvent(Event.SaveWithoutDetails) },
      onSave = { viewModel.onEvent(Event.Save) },
      onDictate = requestDictation,
      onExerciseClick = { technique = it },
    )

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        SummaryNavigation.Done -> currentOnDone()
      }
    }
  }
  DictationMessagesEffect(viewModel.messageEvents, snackbarHostState) { message ->
    dictationSnackbar(
      message = messageTexts.getValue(message),
      isPermanent = message == SummaryMessage.MicrophonePermanentlyDenied,
      isDownloadFailed = message == SummaryMessage.ModelDownloadFailed,
      retryText = retryText,
      openSettingsText = openSettingsText,
      onRetry = viewModel::downloadModel,
      onOpenSettings = context::openAppSettings,
    )
  }

  when (state) {
    SummaryVmUiState.Loading ->
      TonalBackground(modifier = modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          LoadingIndicator()
        }
      }
    SummaryVmUiState.Error ->
      TonalBackground(modifier = modifier.fillMaxSize()) {
        LoadFailedBody(
          onRetry = viewModel::retryLoad,
          modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
        )
      }
    is SummaryVmUiState.Ready -> {
      val ready = state as SummaryVmUiState.Ready
      if (ready.saveError) {
        LaunchedEffect(Unit) { snackbarHostState.showSnackbar(message = saveErrorText) }
      }
      // The host is a sibling below the screen: a snackbar takes its own height and lifts the
      // Save button instead of covering it. Empty hosts measure to zero and keep the old layout.
      Column(modifier = modifier.fillMaxSize()) {
        SummaryScreen(
          state =
            ready.summary.copy(
              blocks =
                ready.blockKinds.zip(ready.summary.blocks).map { (kind, block) ->
                  block.copy(title = stringResource(kind.labelRes()), kind = kind)
                },
            ),
          onEffort = { viewModel.onEvent(Event.EffortChanged(it)) },
          onBlockRating = { index, rating ->
            viewModel.onEvent(Event.BlockRatingChanged(index, rating))
          },
          onBlockClick = { openBlock = it },
          onHowItWent = { viewModel.onEvent(Event.HowItWentChanged(it)) },
          onDictate = requestDictation,
          onSave = { viewModel.onEvent(Event.Save) },
          dictationButton = ready.dictationButton,
          modelDownloadMb = ready.modelDownloadMb,
          modelWaiting = ready.modelWaiting,
          debrief = ready.summary.debrief,
          debriefCallbacks = debriefCallbacks,
          reviewNames = ready.reviewNames,
          modifier =
            Modifier.weight(1f)
              .fillMaxWidth()
              .then(
                if (snackbarHostState.currentSnackbarData != null) {
                  Modifier.consumeWindowInsets(WindowInsets.navigationBars.union(WindowInsets.ime))
                } else {
                  Modifier
                },
              ),
        )
        SnackbarHost(
          hostState = snackbarHostState,
          modifier =
            Modifier.fillMaxWidth()
              .then(
                if (snackbarHostState.currentSnackbarData != null) {
                  Modifier.windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                    .padding(top = AppTheme.spacing.xs)
                } else {
                  Modifier
                },
              ),
        )
      }
      if (ready.modelDownloadDialog) {
        SpeechModelDownloadDialog(
          totalBytes = SpeechModel.GigaAmV4.totalBytes,
          onDownload = requestDownloadModel,
          onCancel = viewModel::dismissModelDownload,
        )
      }
    }
  }
  BlockSheetHost(
    target = openBlock?.let { (state as? SummaryVmUiState.Ready)?.blockSheets?.getOrNull(it) },
    onDismiss = { openBlock = null },
  )
  TechniqueSheetHost(target = technique, onDismiss = { technique = null })
}

@Composable
private fun LoadFailedBody(onRetry: () -> Unit, modifier: Modifier = Modifier) {
  ErrorState(
    title = stringResource(R.string.summary_load_error_title),
    body = stringResource(R.string.summary_load_error_body),
    onRetry = onRetry,
    modifier = modifier,
  )
}
