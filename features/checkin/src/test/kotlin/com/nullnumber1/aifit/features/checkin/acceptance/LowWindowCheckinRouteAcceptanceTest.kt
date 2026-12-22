package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.WindowSize
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.vm.CheckinRoute
import com.nullnumber1.aifit.features.checkin.vm.CheckinViewModel
import com.nullnumber1.aifit.features.checkin.vm.FakeGenerator
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val ROUTE_NOTE = "Rack is busy"
private const val ROUTE_KEYBOARD = 200

private val portraitWindow = DpSize(411.dp, 891.dp)
private val landscapeWindow = DpSize(891.dp, 411.dp)

/** Acceptance tests of #693: the connected check-in in landscape. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w891dp-h411dp-land-xxhdpi")
class LowWindowCheckinRouteAcceptanceTest {
  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val dispatcher = StandardTestDispatcher()
  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)
  private val form by lazy { LowWindowForm(compose) }
  private var backs = 0

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    // The progress dots must not schedule frames while the test runs the dispatcher by hand.
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `a form restored in landscape shows the note after a tap`() {
    val saved = SavedStateHandle()
    fill(CheckinViewModel(FakeGenerator(), savedState = saved))
    val restored = CheckinViewModel(FakeGenerator(), savedState = saved)
    form.setContent { AppTheme { Surface { CheckinRoute(restored, {}, {}, {}) } } }
    drain()

    form.tapNote(ROUTE_KEYBOARD)

    assertEquals(ROUTE_NOTE, form.noteText)
    form.assertNoteFullyVisible()
    form.assertGenerateScrolls()
  }

  @Test
  @Config(qualifiers = "en-w891dp-h891dp-xxhdpi")
  fun `the note survives two rotations and Back leaves the form once`() {
    val viewModel = CheckinViewModel(FakeGenerator())
    fill(viewModel)
    var window by mutableStateOf(portraitWindow)
    val restoration = StateRestorationTester(compose)
    restoration.setContent {
      DeviceConfigurationOverride(DeviceConfigurationOverride.WindowSize(window)) {
        AppTheme { Surface { CheckinRoute(viewModel, {}, {}, { backs++ }) } }
      }
    }
    drain()
    form.note.performScrollTo()

    compose.runOnIdle { window = landscapeWindow }
    restoration.emulateSavedInstanceStateRestore()
    drain()
    assertEquals(ROUTE_NOTE, form.noteText)
    form.assertGenerateScrolls()

    compose.runOnIdle { window = portraitWindow }
    restoration.emulateSavedInstanceStateRestore()
    drain()
    assertEquals(ROUTE_NOTE, form.noteText)
    form.assertGeneratePinned()

    compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
    drain()
    assertEquals(1, backs)
  }

  @Test
  fun `a failed generation shows its error and both actions in landscape`() = assertErrorVisible()

  @Test
  @Config(qualifiers = "ru-w891dp-h411dp-land-xxhdpi")
  fun `a failed generation shows its error and both actions in Russian landscape`() =
    assertErrorVisible()

  @Test
  fun `two taps on the scrolled Generate send one request`() {
    val generator = FakeGenerator(GenerationOutcome.Generated("w1"))
    generator.gate = CompletableDeferred()
    show(generator)
    form.assertGenerateScrolls()
    val node = form.generate.fetchSemanticsNode()
    val tap = checkNotNull(node.config[SemanticsActions.OnClick].action)

    compose.runOnUiThread { listOf(tap(), tap()) }
    drain()

    assertEquals(1, generator.calls.size)
  }

  private fun assertErrorVisible() {
    val offline = GenerationOutcome.Failed(AiFailureKind.Offline, emptyList())
    val viewModel = show(FakeGenerator(offline))

    compose.runOnIdle { viewModel.generate() }
    drain()

    val texts =
      listOf(
        R.string.today_error_title,
        R.string.today_error_offline,
        R.string.today_retry,
        R.string.checkin_edit_form,
      )
    texts.forEach { id ->
      val node = compose.onNodeWithText(form.text(id)).assertIsDisplayed().fetchSemanticsNode()
      form.assertWhole(node, form.text(id))
    }
    compose.onNodeWithText(form.text(R.string.checkin_edit_form)).performClick()
    drain()
    assertEquals(ROUTE_NOTE, form.noteText)
  }

  private fun show(generator: FakeGenerator): CheckinViewModel {
    val viewModel = CheckinViewModel(generator)
    fill(viewModel)
    compose.setContent { AppTheme { Surface { CheckinRoute(viewModel, {}, {}, {}) } } }
    drain()
    return viewModel
  }

  private fun fill(viewModel: CheckinViewModel) {
    viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
    viewModel.onEvent(CheckinReducer.Event.NoteChanged(ROUTE_NOTE))
  }

  private fun drain() {
    repeat(2) {
      dispatcher.scheduler.runCurrent()
      compose.waitForIdle()
    }
  }
}
