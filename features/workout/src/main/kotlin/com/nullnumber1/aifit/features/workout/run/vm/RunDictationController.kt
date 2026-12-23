package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationOwner
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.DictationView
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.workout.preview.PreviewMessage
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Presentation of F11 in the Adjust sheet; a null button means no dictation engine was supplied.
 */
internal data class RunDictationState(
  val button: DictationButtonState? = null,
  val modelDownloadMb: Pair<Int, Int>? = null,
  val modelWaiting: Boolean = false,
  val modelDownloadDialog: Boolean = false,
)

/**
 * Reusable F11 flow of the run screen: owns the microphone state, the model download dialog and the
 * one-shot messages. The Adjust draft receives recognized text through [recognizedText], so this
 * controller never writes the workout itself. One instance per run ViewModel, like the preview's
 * inline flow.
 */
internal class RunDictationController(
  private val scope: CoroutineScope,
  private val appScope: CoroutineScope,
  private val dictation: Dictation?,
  private val speechModels: SpeechModelManager?,
) {
  private val owner = dictation?.let(::DictationOwner)
  private val mutableState = MutableStateFlow(RunDictationState())
  val state: StateFlow<RunDictationState> = mutableState.asStateFlow()

  private val messages = Channel<PreviewMessage>(Channel.BUFFERED)
  val messageEvents: Flow<PreviewMessage> = messages.receiveAsFlow()

  private val recognized = Channel<String>(Channel.BUFFERED)
  val recognizedText: Flow<String> = recognized.receiveAsFlow()

  private var dictationView: DictationView = DictationView.Free
  private var modelBusy = false
  private var reworking = false
  private var downloadRequested = false

  init {
    if (owner != null) scope.launch { owner.state.collect(::onDictationState) }
    if (speechModels != null) scope.launch { speechModels.state.collect(::onModelState) }
    // A cleared ViewModel must not leave our recording running, but must not touch a foreign one.
    scope.coroutineContext[Job]?.invokeOnCompletion { owner?.release() }
  }

  fun onEvent(event: RunAdjustEvent.Dictation) {
    when (event) {
      RunAdjustEvent.Dictation.Toggle -> onDictate()
      RunAdjustEvent.Dictation.PermissionDenied -> messages.trySend(PreviewMessage.Microphone)
      RunAdjustEvent.Dictation.PermissionDeniedPermanently ->
        messages.trySend(PreviewMessage.MicrophonePermanentlyDenied)
      RunAdjustEvent.Dictation.Download -> downloadModel()
      RunAdjustEvent.Dictation.DismissDownload ->
        mutableState.update { it.copy(modelDownloadDialog = false) }
    }
  }

  /** A rework replaces the feedback text, so our recording must stop and the button stays inert. */
  fun onReworkingChanged(value: Boolean) {
    reworking = value
    if (value) owner?.release()
    updateButton()
  }

  /** Screen teardown: drop only the recording this screen started. */
  fun cancel() {
    owner?.release()
  }

  private fun onDictate() {
    val currentOwner = owner ?: return
    when (mutableState.value.button) {
      DictationButtonState.Idle -> currentOwner.start()
      DictationButtonState.Recording -> currentOwner.stop()
      DictationButtonState.Busy -> Unit
      null -> Unit
    }
  }

  private fun downloadModel() {
    mutableState.update { it.copy(modelDownloadDialog = false) }
    downloadRequested = true
    // Closing the Adjust sheet or leaving the run screen must not cancel a download under way.
    speechModels?.let { SpeechDownloads.start(it, appScope) }
  }

  private fun onDictationState(view: DictationView) {
    dictationView = view
    if (view is DictationView.Own) {
      when (val state = view.state) {
        is DictationState.Recognized -> {
          recognized.trySend(state.text)
          owner?.consume()
        }
        is DictationState.Failed -> {
          reportFailure(state.reason)
          owner?.consume()
        }
        else -> Unit
      }
    }
    updateButton()
  }

  private fun reportFailure(reason: DictationFailure) {
    when (reason) {
      DictationFailure.ModelMissing -> mutableState.update { it.copy(modelDownloadDialog = true) }
      DictationFailure.Microphone -> messages.trySend(PreviewMessage.Microphone)
      DictationFailure.NoSpeech -> messages.trySend(PreviewMessage.NoSpeech)
      DictationFailure.Recognition -> messages.trySend(PreviewMessage.RecognitionFailed)
    }
  }

  private fun onModelState(value: SpeechModelState) {
    modelBusy = value is SpeechModelState.Downloading || value is SpeechModelState.Installing
    mutableState.update {
      it.copy(
        modelDownloadMb =
          if (value is SpeechModelState.Downloading) {
            value.downloadedBytes.toMb() to value.totalBytes.toMb()
          } else {
            null
          },
        modelWaiting = value is SpeechModelState.WaitingForConnection,
      )
    }
    updateButton()
    // A StateFlow replays its last failure; only a failure of our own download is worth reporting.
    if (value is SpeechModelState.Failed && downloadRequested) {
      downloadRequested = false
      messages.trySend(PreviewMessage.ModelDownloadFailed)
    }
  }

  private fun updateButton() {
    if (owner == null) return
    val button =
      when {
        reworking || modelBusy -> DictationButtonState.Busy
        else ->
          when (val view = dictationView) {
            DictationView.Free -> DictationButtonState.Idle
            // A recording started elsewhere must never be stopped from this sheet.
            DictationView.Foreign -> DictationButtonState.Busy
            is DictationView.Own ->
              when (view.state) {
                is DictationState.Recording -> DictationButtonState.Recording
                is DictationState.Recognizing -> DictationButtonState.Busy
                else -> DictationButtonState.Idle
              }
          }
      }
    mutableState.update { it.copy(button = button) }
  }

  private fun Long.toMb(): Int = (this / BYTES_PER_MB).roundToInt()

  private companion object {
    const val BYTES_PER_MB = 1_000_000.0
  }
}
