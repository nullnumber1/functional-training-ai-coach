package com.nullnumber1.aifit.features.summary.vm

import android.Manifest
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
import androidx.lifecycle.SavedStateHandle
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
import org.robolectric.annotation.Config

/** Downloading the speech model asks for the notification permission that shows the job. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class SummaryRouteNotificationTest {

  @get:Rule val compose = createComposeRule()

  private val scope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    scope.cancel()
  }

  @Test
  fun `download without the permission asks and still starts`() {
    val registry = RecordingRegistry(answer = false)
    val dictation = FakeDictation()
    val models = FakeSpeechModels()
    val viewModel =
      SummaryViewModel(
        workoutId = SummaryPreviewFixtures.record.id,
        workouts = SummaryPreviewFixtures.workouts,
        journal = SummaryPreviewFixtures.journal,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = SavedStateHandle(),
        appScope = scope,
        dictation = dictation,
        speechModels = models,
      )
    val owner =
      object : ActivityResultRegistryOwner {
        override val activityResultRegistry: ActivityResultRegistry = registry
      }
    compose.setContent {
      CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {
        AppTheme { Surface { SummaryRoute(viewModel, onDone = {}) } }
      }
    }
    compose.waitForIdle()

    compose.runOnIdle { viewModel.onDictate() }
    compose.waitForIdle()
    compose.runOnIdle { dictation.publish(DictationState.Failed(DictationFailure.ModelMissing)) }
    compose.waitForIdle()
    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsDisplayed()
    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    assertEquals(listOf(Manifest.permission.POST_NOTIFICATIONS), registry.requests)
    compose.runOnIdle { assertEquals(1, models.downloads) }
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
