package com.nullnumber1.aifit.features.summary.vm

import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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

/** The summary shares the speech model dialog with check-in, onboarding and settings (F11). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SummaryRouteDialogTest {

  @get:Rule val compose = createComposeRule()

  private val appScope = CoroutineScope(Dispatchers.Unconfined)

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `download button starts the model download`() {
    val dictation = FakeDictation()
    val models = FakeSpeechModels()
    val vm = render(dictation, models)
    showDialog(vm, dictation)

    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsDisplayed()
    compose.onNodeWithTag(SpeechModelDownloadTags.CONFIRM).performClick()
    compose.waitForIdle()

    compose.runOnIdle { assertEquals(1, models.downloads) }
    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsNotDisplayed()
  }

  @Test
  fun `cancel only dismisses the dialog without downloading`() {
    val dictation = FakeDictation()
    val models = FakeSpeechModels()
    val vm = render(dictation, models)
    showDialog(vm, dictation)

    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsDisplayed()
    compose.onNodeWithTag(SpeechModelDownloadTags.DISMISS).performClick()
    compose.waitForIdle()

    compose.runOnIdle { assertEquals(0, models.downloads) }
    compose.onNodeWithTag(SpeechModelDownloadTags.DIALOG).assertIsNotDisplayed()
  }

  private fun render(
    dictation: FakeDictation,
    models: FakeSpeechModels,
  ): SummaryViewModel {
    val vm =
      SummaryViewModel(
        workoutId = SummaryPreviewFixtures.record.id,
        workouts = SummaryPreviewFixtures.workouts,
        journal = SummaryPreviewFixtures.journal,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        savedStateHandle = SavedStateHandle(),
        appScope = appScope,
        dictation = dictation,
        speechModels = models,
      )
    compose.setContent { AppTheme { Surface { SummaryRoute(vm, onDone = {}) } } }
    compose.waitForIdle()
    return vm
  }

  private fun showDialog(vm: SummaryViewModel, dictation: FakeDictation) {
    compose.runOnIdle {
      vm.onDictate()
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
    }
    compose.waitForIdle()
  }
}
