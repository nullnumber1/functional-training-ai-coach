package com.nullnumber1.aifit.features.onboarding.vm

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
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
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.component.EmptyState
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadDialog
import com.nullnumber1.aifit.core.ui.component.TonalBackground
import com.nullnumber1.aifit.core.ui.permission.DictationMessagesEffect
import com.nullnumber1.aifit.core.ui.permission.dictationSnackbar
import com.nullnumber1.aifit.core.ui.permission.dispatchDictationPermission
import com.nullnumber1.aifit.core.ui.permission.openAppSettings
import com.nullnumber1.aifit.core.ui.permission.rememberDictationPermissionRequest
import com.nullnumber1.aifit.core.ui.permission.rememberNotificationPermissionThen
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.OnboardingContent
import com.nullnumber1.aifit.features.onboarding.R

/**
 * Connected onboarding screen: [viewModel] owns the form, [onDone] leaves the flow after a save.
 */
@Composable
fun OnboardingRoute(
  viewModel: OnboardingViewModel,
  onDone: () -> Unit,
  modifier: Modifier = Modifier,
) {
  val state by viewModel.state.collectAsStateWithLifecycle()
  val currentOnDone by rememberUpdatedState(onDone)
  val snackbarHostState = remember { SnackbarHostState() }
  val context = LocalContext.current
  val saveErrorText = stringResource(R.string.onboarding_save_error)
  val openSettingsText = stringResource(CoreUiR.string.dictation_open_settings)
  val messageTexts =
    mapOf(
      OnboardingMessage.Microphone to stringResource(R.string.onboarding_no_microphone),
      OnboardingMessage.MicrophonePermanentlyDenied to
        stringResource(R.string.onboarding_no_microphone),
      OnboardingMessage.NoSpeech to stringResource(R.string.onboarding_no_speech),
      OnboardingMessage.RecognitionFailed to stringResource(R.string.onboarding_recognition_failed),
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

  LaunchedEffect(viewModel) {
    viewModel.events.collect { event ->
      when (event) {
        OnboardingNavigation.Done -> currentOnDone()
      }
    }
  }
  DictationMessagesEffect(viewModel.messageEvents, snackbarHostState) { message ->
    dictationSnackbar(
      message = messageTexts.getValue(message),
      isPermanent = message == OnboardingMessage.MicrophonePermanentlyDenied,
      isDownloadFailed = false,
      openSettingsText = openSettingsText,
      onOpenSettings = context::openAppSettings,
    )
  }
  if (state.saveError) {
    LaunchedEffect(state.saveError) {
      snackbarHostState.showSnackbar(saveErrorText)
      viewModel.onSaveErrorShown()
    }
  }

  // The host is a sibling below every state: a snackbar takes its own height and lifts the
  // footer or retry action instead of covering it. Empty hosts measure to zero.
  Column(modifier = modifier.fillMaxSize()) {
    when {
      state.loading ->
        TonalBackground(
          Modifier.weight(1f)
            .fillMaxWidth()
            .then(
              if (snackbarHostState.currentSnackbarData != null) {
                Modifier.consumeWindowInsets(WindowInsets.navigationBars.union(WindowInsets.ime))
              } else {
                Modifier
              },
            ),
        ) {
          Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
        }
      state.loadError ->
        TonalBackground(
          Modifier.weight(1f)
            .fillMaxWidth()
            .then(
              if (snackbarHostState.currentSnackbarData != null) {
                Modifier.consumeWindowInsets(WindowInsets.navigationBars.union(WindowInsets.ime))
              } else {
                Modifier
              },
            ),
        ) {
          Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            EmptyState(
              title = stringResource(R.string.onboarding_load_error_title),
              body = stringResource(R.string.onboarding_load_error_body),
              icon = Icons.Default.Warning,
              modifier = Modifier.weight(1f),
            )
            Button(
              onClick = viewModel::retryLoad,
              modifier =
                Modifier.padding(horizontal = AppTheme.spacing.l, vertical = AppTheme.spacing.m)
                  .fillMaxWidth()
                  .heightIn(min = AppTheme.sizes.primaryAction),
            ) {
              Text(
                stringResource(R.string.onboarding_retry),
                style = MaterialTheme.typography.titleMedium,
              )
            }
          }
        }
      else ->
        OnboardingContent(
          state = state.form,
          onEvent = viewModel::onEvent,
          onCheckConnection = viewModel::checkConnection,
          onFinish = viewModel::finish,
          onDictate = requestDictation,
          dictationButton = state.dictationButton,
          speechDownload = state.speechDownload,
          onRetrySpeechDownload = requestDownloadModel,
          pool = state.pool,
          onAddCustom = viewModel::addCustomEquipment,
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
      onDownload = requestDownloadModel,
      onCancel = viewModel::dismissModelDownload,
    )
  }
}
