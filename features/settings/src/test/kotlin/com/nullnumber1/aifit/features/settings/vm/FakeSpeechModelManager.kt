package com.nullnumber1.aifit.features.settings.vm

import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Deterministic model manager: tests pin every state and observe job cancellation. */
internal class FakeSpeechModelManager(
  initial: SpeechModelState = SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes),
) : SpeechModelManager {
  private val mutable = MutableStateFlow(initial)
  override val state: StateFlow<SpeechModelState> = mutable.asStateFlow()
  var downloadCalls = 0
  var deleteCalls = 0
  var cancellations = 0
  var gate: CompletableDeferred<Unit>? = null

  fun emit(value: SpeechModelState) {
    mutable.value = value
  }

  override suspend fun download() {
    downloadCalls++
    try {
      gate?.await()
    } catch (cancelled: CancellationException) {
      cancellations++
      throw cancelled
    }
  }

  override suspend fun delete() {
    deleteCalls++
    emit(SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes))
  }
}
