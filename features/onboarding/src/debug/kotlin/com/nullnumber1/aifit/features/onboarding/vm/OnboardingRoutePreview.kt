package com.nullnumber1.aifit.features.onboarding.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Preview
@Composable
private fun OnboardingRoutePreview() {
  val context = LocalContext.current
  val viewModel = remember {
    val deps = PreviewDeps()
    val ai = PreviewAi()
    OnboardingViewModel(
      defaultSeed = defaultSeed(context),
      profile = deps,
      places = PreviewPlaces(),
      settings = deps,
      checker = ai,
      clients = ai,
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      dictation = FakeDictation(),
      speechModels = FakeSpeechModels(),
    )
  }
  AppTheme { Surface { OnboardingRoute(viewModel, onDone = {}) } }
}

/** Synthetic dictation shared by the Route preview and the VM tests; no real microphone. */
internal class FakeDictation : Dictation {
  private val mutable = MutableStateFlow<DictationState>(DictationState.Idle)
  override val state: StateFlow<DictationState> = mutable.asStateFlow()
  val commands = mutableListOf<String>()

  fun publish(value: DictationState) {
    mutable.value = value
  }

  private fun emit(command: String, value: DictationState) {
    commands += command
    publish(value)
  }

  override fun start() = emit("start", DictationState.Recording(0L))

  override fun stop() = emit("stop", DictationState.Recognizing)

  override fun cancel() = emit("cancel", DictationState.Idle)

  override fun reset() = emit("reset", DictationState.Idle)
}

/** Synthetic model manager: previews and tests never download a real model. */
internal class FakeSpeechModels : SpeechModelManager {
  private val mutable =
    MutableStateFlow<SpeechModelState>(
      SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes),
    )
  override val state: StateFlow<SpeechModelState> = mutable.asStateFlow()
  var downloads = 0
    private set

  var cancellations = 0
    private set

  /** Tests hold the download open to prove that leaving a step does not cancel it. */
  var gate: CompletableDeferred<Unit>? = null

  fun publish(value: SpeechModelState) {
    mutable.value = value
  }

  override suspend fun download() {
    downloads++
    try {
      gate?.await()
    } catch (cancelled: CancellationException) {
      cancellations++
      throw cancelled
    }
  }

  override suspend fun delete() =
    publish(SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes))
}
