package com.nullnumber1.aifit.features.settings.vm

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
import com.nullnumber1.aifit.core.ui.component.SpeechModelDownloadTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Downloading the speech model asks for the notification permission that shows the job. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SettingsRouteNotificationTest {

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
    val (vm, dictation, speech) = render(registry)
    showDownloadDialog(vm, dictation)

    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)
    compose.runOnIdle { assertEquals(1, speech.downloads) }
  }

  @Test
  fun `a granted permission is not requested and the download starts`() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    val registry = RecordingRegistry(answer = true)
    val (vm, dictation, speech) = render(registry)
    showDownloadDialog(vm, dictation)

    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    assertEquals(emptyList<String>(), registry.requests)
    compose.runOnIdle { assertEquals(1, speech.downloads) }
  }

  @Test
  fun `a second download on the same screen does not ask again`() {
    val registry = RecordingRegistry(answer = false)
    val (vm, dictation, speech) = render(registry)
    showDownloadDialog(vm, dictation)
    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    showDownloadDialog(vm, dictation)
    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)
    compose.runOnIdle { assertEquals(2, speech.downloads) }
  }

  private fun render(
    registry: RecordingRegistry,
  ): Triple<SettingsViewModel, SettingsPreviewDictation, SettingsPreviewSpeechModels> {
    val deps = SettingsPreviewDeps()
    val ai = SettingsPreviewAi()
    val dictation = SettingsPreviewDictation()
    val speech = SettingsPreviewSpeechModels()
    val viewModel =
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
        speechModels = speech,
        appScope = scope,
        speechDownloads = SpeechDownloadController(speech, scope),
        places = FakePlaces(),
        pool = FakePool(),
        carried = FakeCarried(),
      )
    val owner =
      object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = registry
      }
    compose.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        AppTheme { Surface { SettingsRoute(viewModel) } }
      }
    }
    compose.waitForIdle()
    return Triple(viewModel, dictation, speech)
  }

  private fun showDownloadDialog(vm: SettingsViewModel, dictation: SettingsPreviewDictation) {
    compose.runOnIdle { vm.onEvent(SettingsEvent.Open(SettingsSheet.Seed)) }
    compose.waitForIdle()
    compose.runOnIdle { vm.onDictate() }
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
