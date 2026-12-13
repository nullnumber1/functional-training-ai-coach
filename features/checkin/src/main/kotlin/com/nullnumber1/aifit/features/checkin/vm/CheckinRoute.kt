package com.nullnumber1.aifit.features.checkin.vm

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.ui.component.ErrorState
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.CheckinScreen
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.generation.GenerationError
import com.nullnumber1.aifit.features.checkin.generation.GenerationProgress

/** Stateful host of [CheckinScreen] with F4 progress, failure and F11 dictation surfaces. */
@Composable
fun CheckinRoute(
  viewModel: CheckinViewModel,
  onOpenPreview: (String) -> Unit,
  onOpenSettings: () -> Unit,
  onBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val microphoneText = stringResource(R.string.checkin_no_microphone)
  val noSpeechText = stringResource(R.string.checkin_no_speech)
  val recognitionText = stringResource(R.string.checkin_recognition_failed)
  val downloadFailedText = stringResource(R.string.checkin_model_download_failed)
  val retryText = stringResource(R.string.checkin_retry)
  val messageTexts =
    mapOf(
      CheckinMessage.Microphone to microphoneText,
      CheckinMessage.NoSpeech to noSpeechText,
      CheckinMessage.RecognitionFailed to recognitionText,
      CheckinMessage.ModelDownloadFailed to downloadFailedText,
    )
  val permissionLauncher =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
      if (granted) viewModel.onDictate() else viewModel.onDictationPermissionDenied()
    }

  BackHandler { handleBack(state, viewModel, onBack) }
  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        is CheckinEvent.OpenPreview -> onOpenPreview(event.id)
      }
    }
  }
  LaunchedEffect(viewModel) {
    viewModel.messageEvents.collect { message ->
      val action = messageAction(message, retryText)
      val result =
        snackbarHostState.showSnackbar(
          message = messageTexts.getValue(message),
          actionLabel = action,
          duration = if (action == null) SnackbarDuration.Short else SnackbarDuration.Long,
        )
      if (result == SnackbarResult.ActionPerformed) viewModel.downloadModel()
    }
  }

  // The host is a sibling below the screen: a snackbar takes its own height and lifts the
  // Generate button instead of covering it. Empty hosts measure to zero and keep the old layout.
  Column(modifier = modifier.fillMaxSize()) {
    val error = state.error
    when {
      state.generating ->
        TonalBackground(
          modifier = Modifier.weight(1f).fillMaxWidth().consumeSnackbarInsets(snackbarHostState),
        ) {
          GenerationProgress(
            modifier = Modifier.windowInsetsPadding(WindowInsets.safeDrawing),
            late = state.lateGenerating,
            onCancel = viewModel::cancel,
            progress = state.generationProgress,
            elapsedSeconds = state.generationElapsedSeconds,
          )
        }
      error != null ->
        TonalBackground(
          modifier = Modifier.weight(1f).fillMaxWidth().consumeSnackbarInsets(snackbarHostState),
        ) {
          GenerationError(
            kind = error,
            onRetry = viewModel::retry,
            onOpenSettings = onOpenSettings,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            secondaryLabel = stringResource(R.string.checkin_edit_form),
            onSecondaryAction = viewModel::dismissError,
          )
        }
      state.optionsError ->
        TonalBackground(
          modifier = Modifier.weight(1f).fillMaxWidth().consumeSnackbarInsets(snackbarHostState),
        ) {
          ErrorState(
            title = stringResource(R.string.checkin_options_error_title),
            body = stringResource(R.string.checkin_options_error_body),
            onRetry = viewModel::retryOptions,
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
          )
        }
      else ->
        CheckinScreen(
          state = state.form,
          onMinutes = { viewModel.onEvent(CheckinReducer.Event.MinutesSelected(it)) },
          onEnergy = { viewModel.onEvent(CheckinReducer.Event.EnergySelected(it)) },
          onToggleArea = { viewModel.onEvent(CheckinReducer.Event.AreaToggled(it)) },
          onNote = { viewModel.onEvent(CheckinReducer.Event.NoteChanged(it)) },
          onGenerate = viewModel::generate,
          onPlace = { viewModel.onEvent(CheckinReducer.Event.PlaceSelected(it)) },
          onToggleCarried = { viewModel.onEvent(CheckinReducer.Event.CarriedToggled(it)) },
          onTogglePartner = { viewModel.onEvent(CheckinReducer.Event.PartnerToggled) },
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
          dictationButton = state.dictationButton,
          modelDownloadMb = state.modelDownloadMb,
          modifier = Modifier.weight(1f).fillMaxWidth().consumeSnackbarInsets(snackbarHostState),
        )
    }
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
  if (state.modelDownloadDialog) {
    SpeechModelDownloadDialog(
      totalBytes = SpeechModel.GigaAmV4.totalBytes,
      onDownload = viewModel::downloadModel,
      onCancel = viewModel::dismissModelDownload,
    )
  }
}

/** The draft is still on screen: "back" first leaves generation or its error, then the screen. */
private fun handleBack(
  state: CheckinScreenModel,
  viewModel: CheckinViewModel,
  onBack: () -> Unit,
) {
  when {
    state.generating -> viewModel.cancel()
    state.error != null -> viewModel.dismissError()
    else -> onBack()
  }
}

/** Only a failed model download offers a retry in its snackbar. */
private fun messageAction(message: CheckinMessage, retryText: String): String? =
  if (message == CheckinMessage.ModelDownloadFailed) retryText else null

/** While a snackbar is visible the content consumes the bottom insets its sibling host pads. */
@Composable
private fun Modifier.consumeSnackbarInsets(snackbarHostState: SnackbarHostState): Modifier =
  then(
    if (snackbarHostState.currentSnackbarData != null) {
      Modifier.consumeWindowInsets(WindowInsets.navigationBars.union(WindowInsets.ime))
    } else {
      Modifier
    },
  )
