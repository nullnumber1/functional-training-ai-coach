package com.nullnumber1.aifit.features.onboarding.vm

import android.Manifest
import android.app.Application
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadStatusTags
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Downloading the speech model asks for the notification permission that shows the job. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class OnboardingRouteNotificationTest {
  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private val scope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    scope.cancel()
  }

  @Test
  fun `download without the permission asks once and starts even on refusal`() {
    val registry = RecordingRegistry(answer = false)
    val (viewModel, dictation, models) = render(registry)
    showDownloadDialog(viewModel, dictation)

    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)
    compose.runOnIdle { assertEquals(1, models.downloads) }
  }

  @Test
  fun `a granted permission is not requested and the download starts`() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val registry = RecordingRegistry(answer = true)
    val (viewModel, dictation, models) = render(registry)
    showDownloadDialog(viewModel, dictation)

    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    assertEquals(emptyList<String>(), registry.requests)
    compose.runOnIdle { assertEquals(1, models.downloads) }
  }

  @Test
  fun `a second retry on the same screen does not ask again`() {
    val registry = RecordingRegistry(answer = false)
    val (viewModel, _, models) = render(registry)
    compose.runOnIdle { viewModel.downloadModel() }
    compose.waitForIdle()
    compose.runOnIdle {
      models.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 247_000_000L))
    }
    compose.waitForIdle()

    compose.onNodeWithTag(SpeechModelDownloadStatusTags.RETRY).performClick()
    compose.waitForIdle()
    compose.onNodeWithTag(SpeechModelDownloadStatusTags.RETRY).performClick()
    compose.waitForIdle()

    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)
    compose.runOnIdle { assertEquals(3, models.downloads) }
  }

  private fun render(
    registry: RecordingRegistry,
  ): Triple<OnboardingViewModel, FakeDictation, FakeSpeechModels> {
    val deps = PreviewDeps()
    val ai = PreviewAi()
    val dictation = FakeDictation()
    val models = FakeSpeechModels()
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
        dictation = dictation,
        speechModels = models,
        appScope = scope,
      )
    val owner =
      object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = registry
      }
    compose.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        AppTheme { Surface { OnboardingRoute(viewModel, onDone = {}) } }
      }
    }
    compose.waitForIdle()
    return Triple(viewModel, dictation, models)
  }

  private fun showDownloadDialog(viewModel: OnboardingViewModel, dictation: FakeDictation) {
    compose.runOnIdle { viewModel.onDictate() }
    compose.waitForIdle()
    compose.runOnIdle { dictation.publish(DictationState.Failed(DictationFailure.ModelMissing)) }
    compose.waitForIdle()
    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsDisplayed()
  }
}

/** Answers every permission request at once and remembers what was asked. */
private class RecordingRegistry(private val answer: Boolean) : ActivityResultRegistry() {
  val requests = mutableListOf<String>()

  override fun <I, O> onLaunch(
    requestCode: Int,
    contract: ActivityResultContract<I, O>,
    input: I,
    options: ActivityOptionsCompat?,
  ) {
    requests += input as String
    dispatchResult(requestCode, answer)
  }
}
