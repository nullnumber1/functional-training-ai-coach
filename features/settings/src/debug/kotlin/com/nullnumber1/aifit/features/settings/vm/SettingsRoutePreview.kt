package com.nullnumber1.aifit.features.settings.vm

import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.tooling.preview.Preview
import com.nullnumber1.aifit.core.speech.Dictation
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModel
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

@Preview(name = "Settings route")
@Composable
private fun SettingsRoutePreview() {
  val deps = SettingsPreviewDeps()
  val ai = SettingsPreviewAi()
  val dictation = SettingsPreviewDictation()
  val speechModels = SettingsPreviewSpeechModels()
  val viewModel = remember {
    SettingsViewModel(
      settings = deps,
      profile = deps.profile,
      equipment = deps,
      backup = deps.backup,
      checker = ai,
      clients = ai,
      documents = SettingsPreviewDocumentIo(),
      clock = Clock.System,
      zone = ZoneId.of("UTC"),
      dictation = dictation,
      speechModels = speechModels,
      places = FakePlaces(),
      pool = FakePool(),
      carried = FakeCarried(),
    )
  }
  AppTheme { Surface { SettingsRoute(viewModel) } }
}

/** Synthetic dictation shared by the Route preview and the ViewModel tests. */
internal class SettingsPreviewDictation : Dictation {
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

/** Synthetic model manager shared by the Route preview and the ViewModel tests. */
internal class SettingsPreviewSpeechModels : SpeechModelManager {
  private val mutable =
    MutableStateFlow<SpeechModelState>(
      SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes),
    )
  override val state: StateFlow<SpeechModelState> = mutable.asStateFlow()
  var downloads = 0
    private set

  fun publish(value: SpeechModelState) {
    mutable.value = value
  }

  override suspend fun download() {
    downloads++
  }

  override suspend fun delete() =
    publish(SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes))
}
