package com.nullnumber1.aifit.features.onboarding

import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadStatusTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.onboarding.vm.FakeSpeechModels
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingRoute
import com.nullnumber1.aifit.features.onboarding.vm.OnboardingViewModel
import com.nullnumber1.aifit.features.onboarding.vm.PreviewAi
import com.nullnumber1.aifit.features.onboarding.vm.PreviewDeps
import com.nullnumber1.aifit.features.onboarding.vm.PreviewPlaces
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingSpeechDownloadTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `downloading shows progress text and ready hides it`() {
    val models = FakeSpeechModels()
    val viewModel = render(models)

    compose.runOnIdle {
      viewModel.downloadModel()
      models.publish(SpeechModelState.Downloading(40_000_000L, 247_000_000L))
    }
    compose.waitForIdle()

    compose.onNodeWithText("40 of 247 MB").assertExists()
    compose.onNodeWithTag(SpeechModelDownloadStatusTags.PROGRESS).assertExists()

    compose.runOnIdle { models.publish(SpeechModelState.Installing) }
    compose.waitForIdle()
    compose.onNodeWithText("Installing").assertExists()
    compose.onNodeWithTag(SpeechModelDownloadStatusTags.PROGRESS).assertExists()

    compose.runOnIdle { models.publish(SpeechModelState.Ready(248_000_000L)) }
    compose.waitForIdle()
    compose.onNodeWithText("40 of 247 MB").assertDoesNotExist()
    compose.onNodeWithText("Installing").assertDoesNotExist()
    compose.onNodeWithTag(SpeechModelDownloadStatusTags.PROGRESS).assertDoesNotExist()
  }

  @Test
  fun `a waiting download shows its text and Cancel stops it`() {
    val models = FakeSpeechModels().apply { gate = CompletableDeferred() }
    val viewModel = render(models)
    compose.runOnIdle {
      viewModel.downloadModel()
      models.publish(SpeechModelState.WaitingForConnection(247_000_000L))
    }
    compose.waitForIdle()

    compose.onNodeWithText("Waiting for a connection").assertExists()
    compose.onNodeWithTag(SpeechModelDownloadStatusTags.CANCEL).assertExists().performClick()
    compose.waitForIdle()

    assertEquals(1, models.cancellations)
  }

  @Test
  fun `failed download shows the reason and retry starts it again`() {
    val models = FakeSpeechModels()
    val viewModel = render(models)

    compose.runOnIdle { viewModel.downloadModel() }
    compose.waitForIdle()
    compose.runOnIdle {
      models.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 247_000_000L))
    }
    compose.waitForIdle()

    compose.onNodeWithText("No connection. Try downloading again").assertExists()
    compose.onNodeWithTag(SpeechModelDownloadStatusTags.RETRY).assertExists().performClick()
    compose.waitForIdle()

    assertEquals(2, models.downloads)
  }

  @Test
  fun `leaving about and coming back keeps the progress`() {
    val models = FakeSpeechModels()
    val viewModel = render(models)

    compose.runOnIdle {
      viewModel.downloadModel()
      models.publish(SpeechModelState.Downloading(40_000_000L, 247_000_000L))
    }
    compose.waitForIdle()
    compose.onNodeWithText("40 of 247 MB").assertExists()

    compose.onNodeWithText("Next").performClick()
    compose.waitForIdle()
    compose.onNodeWithText("40 of 247 MB").assertDoesNotExist()

    compose.onNodeWithText("Back").performClick()
    compose.waitForIdle()
    compose.onNodeWithText("40 of 247 MB").assertExists()
    assertEquals(1, models.downloads)
  }

  private fun render(models: FakeSpeechModels): OnboardingViewModel {
    val deps = PreviewDeps()
    val ai = PreviewAi()
    val viewModel =
      OnboardingViewModel(
        defaultSeed = "Synthetic seed from the onboarding module",
        profile = deps,
        places = PreviewPlaces(),
        settings = deps,
        checker = ai,
        clients = ai,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        speechModels = models,
        appScope = CoroutineScope(Dispatchers.Unconfined),
      )
    compose.setContent { AppTheme { Surface { OnboardingRoute(viewModel, onDone = {}) } } }
    compose.waitForIdle()
    return viewModel
  }
}
