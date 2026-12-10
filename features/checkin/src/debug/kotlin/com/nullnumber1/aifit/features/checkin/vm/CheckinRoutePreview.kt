package com.nullnumber1.aifit.features.checkin.vm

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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Synthetic dictation collaborators for the Route preview: no microphone and no downloads. */
internal class PreviewDictation : Dictation {
  private val mutable = MutableStateFlow<DictationState>(DictationState.Idle)
  override val state: StateFlow<DictationState> = mutable.asStateFlow()

  override fun start() = Unit

  override fun stop() = Unit

  override fun cancel() = Unit

  override fun reset() = Unit
}

internal class PreviewSpeechModels : SpeechModelManager {
  private val mutable =
    MutableStateFlow<SpeechModelState>(
      SpeechModelState.NotInstalled(SpeechModel.GigaAmV4.totalBytes),
    )
  override val state: StateFlow<SpeechModelState> = mutable.asStateFlow()

  override suspend fun download() = Unit

  override suspend fun delete() = Unit
}

@Preview
@Composable
private fun CheckinRoutePreview() {
  val viewModel = remember {
    CheckinViewModel(PreviewGenerator, PreviewDictation(), PreviewSpeechModels())
  }
  AppTheme {
    Surface {
      CheckinRoute(
        viewModel = viewModel,
        onOpenPreview = {},
        onOpenSettings = {},
        onBack = {},
      )
    }
  }
}
