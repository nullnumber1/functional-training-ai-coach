package com.nullnumber1.aifit.features.summary.vm

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.label.labelRes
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
  val context = LocalContext.current
  val saveErrorText = stringResource(R.string.summary_save_error)
  val microphoneText = stringResource(R.string.summary_no_microphone)
  val noSpeechText = stringResource(R.string.summary_no_speech)
  val recognitionText = stringResource(R.string.summary_recognition_failed)
  val downloadFailedText = stringResource(R.string.summary_model_download_failed)
  val retryText = stringResource(R.string.summary_retry)
  val messageTexts =
    mapOf(
      SummaryMessage.Microphone to microphoneText,
      SummaryMessage.NoSpeech to noSpeechText,
      SummaryMessage.RecognitionFailed to recognitionText,
      SummaryMessage.ModelDownloadFailed to downloadFailedText,
    )
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) viewModel.onDictate() else viewModel.onDictationPermissionDenied()
    }

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        SummaryNavigation.Done -> currentOnDone()
      }
    }
  }
  LaunchedEffect(viewModel) {
    viewModel.messageEvents.collect { message ->
      val retryable = message == SummaryMessage.ModelDownloadFailed
      val result =
        snackbarHostState.showSnackbar(
          message = messageTexts.getValue(message),
          actionLabel = if (retryable) retryText else null,
          duration = if (retryable) SnackbarDuration.Long else SnackbarDuration.Short,
        )
      if (result == SnackbarResult.ActionPerformed) viewModel.downloadModel()
    }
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
      Box(modifier = modifier.fillMaxSize()) {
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
          onHowItWent = { viewModel.onEvent(Event.HowItWentChanged(it)) },
          onDictate = {
            if (
              context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
            ) {
              viewModel.onDictate()
            } else {
              permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
          },
          onSave = { viewModel.onEvent(Event.Save) },
          dictationButton = ready.dictationButton,
          modelDownloadMb = ready.modelDownloadMb,
          modifier = Modifier.fillMaxSize(),
        )
        SnackbarHost(
          hostState = snackbarHostState,
          modifier =
            Modifier.align(Alignment.BottomCenter)
              .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
        )
      }
      if (ready.modelDownloadDialog) {
        SpeechModelDownloadDialog(
          totalBytes = SpeechModel.GigaAmV4.totalBytes,
          onDownload = viewModel::downloadModel,
          onCancel = viewModel::dismissModelDownload,
        )
      }
    }
  }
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
