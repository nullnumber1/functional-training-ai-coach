package com.nullnumber1.aifit.features.workout.preview.vm

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ui.R as CoreUiR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import java.time.ZoneId
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** A permanent microphone denial offers settings; a first denial keeps the old snackbar (F11). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PreviewDictationPermissionTest {
  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val appScope = CoroutineScope(Dispatchers.Main.immediate + Job())
  private val started = mutableListOf<Intent>()

  @Before
  fun setUp() {
    started.clear()
    shadowOf(ApplicationProvider.getApplicationContext<Application>())
      .grantPermissions(Manifest.permission.RECORD_AUDIO)
  }

  @After fun tearDown() = appScope.cancel()

  @Test
  fun `permanent denial shows the settings action and opens the app details screen`() {
    val vm = render()
    compose.runOnIdle {
      vm.onSheetEvent(PreviewSheetEvent.Dictation.PermissionDeniedPermanently)
    }
    compose.waitForIdle()

    compose.onNodeWithText(label(R.string.preview_no_microphone)).assertIsDisplayed()
    compose.onNodeWithText(label(CoreUiR.string.dictation_open_settings)).performClick()
    compose.waitForIdle()

    val intent = started.single()
    assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, intent.action)
    assertEquals(app().packageName, intent.data?.schemeSpecificPart)
  }

  @Test
  fun `first denial has no settings action`() {
    val vm = render()
    compose.runOnIdle { vm.onSheetEvent(PreviewSheetEvent.Dictation.PermissionDenied) }
    compose.waitForIdle()

    compose.onNodeWithText(label(R.string.preview_no_microphone)).assertIsDisplayed()
    compose.onNodeWithText(label(CoreUiR.string.dictation_open_settings)).assertDoesNotExist()
    assertEquals(emptyList<Intent>(), started)
  }

  @Test
  fun `a tap after returning with the grant starts dictation without a restart`() {
    val dictation = FakeDictation()
    render(dictation)

    compose
      .onNodeWithContentDescription(label(CoreUiR.string.dictation_button_start))
      .performClick()
    compose.waitForIdle()

    assertEquals(listOf("start"), dictation.commands)
  }

  private fun render(dictation: FakeDictation = FakeDictation()): WorkoutPreviewViewModel {
    val vm =
      WorkoutPreviewViewModel(
        workoutId = PreviewVmFixtures.record.id,
        workouts = PreviewVmFixtures.workouts,
        catalog = PreviewVmFixtures.catalog,
        reworker = PreviewVmFixtures.reworker,
        confirmer = PreviewVmFixtures.confirmer,
        clock = Clock.System,
        zone = ZoneId.of("UTC"),
        appScope = appScope,
        dictation = dictation,
        speechModels = FakeSpeechModels(),
      )
    compose.setContent {
      CompositionLocalProvider(LocalContext provides IntentCapturingContext(compose.activity)) {
        AppTheme { Surface { WorkoutPreviewRoute(vm, {}, {}) } }
      }
    }
    compose.waitForIdle()
    return vm
  }

  /** Captures the settings intent without leaving the test process. */
  private inner class IntentCapturingContext(base: Context) : ContextWrapper(base) {
    override fun startActivity(intent: Intent) {
      started += intent
    }

    override fun startActivity(intent: Intent, options: android.os.Bundle?) {
      started += intent
    }
  }

  private fun label(id: Int): String = app().getString(id)

  private fun app(): Application = ApplicationProvider.getApplicationContext()
}
