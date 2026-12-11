package com.nullnumber1.aifit.features.checkin.vm

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.generation.GenerationTags
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The route keeps a filled check-in reachable from both generation progress and failure. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class CheckinRouteTest {

  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val dispatcher = StandardTestDispatcher()
  private val resolver = ApplicationProvider.getApplicationContext<Context>().contentResolver
  private val previousScale = animatorDurationScale(resolver)
  private var backs = 0

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    // LoadingDots must not schedule frames while we pump the virtual dispatcher by hand.
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
  }

  @After
  fun tearDown() {
    Dispatchers.resetMain()
    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, previousScale)
  }

  @Test
  fun `failed options read shows a retry banner and retry restores place chips`() {
    val generator =
      FakeGenerator(GenerationOutcome.Generated("w1")).apply {
        failOptionsOnce = true
        options = CheckinOptions(places = listOf(Place("home", "Home", PlaceType.Home)))
      }
    val viewModel = CheckinViewModel(generator)
    render(viewModel)

    compose.onNodeWithText(label(R.string.checkin_options_error_title)).assertIsDisplayed()
    compose.onNodeWithText(label(CoreR.string.error_state_retry)).performClick()
    drain()

    compose.onNodeWithText("Home").assertIsDisplayed()
  }

  @Test
  fun `switching place and ticking carried items reaches the generated checkin`() {
    val bands = EquipmentRef.BuiltIn(Equipment.Band)
    val kettlebell = EquipmentRef.BuiltIn(Equipment.Kettlebell)
    val generator =
      FakeGenerator(GenerationOutcome.Generated("w1")).apply {
        options =
          CheckinOptions(
            places =
              listOf(
                Place("gym", "Gym", PlaceType.Gym),
                Place("home", "Home", PlaceType.Home),
              ),
            carriedPool = setOf(bands, kettlebell),
            workouts =
              listOf(
                workout("last-home")
                  .copy(
                    checkin = Checkin(60, null, emptyList(), null, "home", setOf(bands)),
                  ),
              ),
          )
      }
    val viewModel = CheckinViewModel(generator)
    render(viewModel)

    compose.onNodeWithText("Gym").performClick()
    drain()
    compose.onNodeWithText("Home").performClick()
    drain()
    compose.onNodeWithText(label(CoreR.string.label_equipment_kettlebell)).performClick()
    compose.runOnIdle {
      viewModel.onEvent(
        CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES),
      )
      viewModel.generate()
    }
    drain()

    assertEquals(
      Checkin(40, null, emptyList(), null, "home", setOf(bands, kettlebell)),
      generator.calls.single(),
    )
  }

  @Test
  fun `late caption replaces the progress caption and cancel returns to the draft`() {
    val gate = CompletableDeferred<Unit>()
    val generator = FakeGenerator(GenerationOutcome.Generated("w1")).apply { this.gate = gate }
    val viewModel = filled(CheckinViewModel(generator))
    render(viewModel)

    compose.runOnIdle { viewModel.generate() }
    drain()
    compose.onNodeWithText(label(R.string.today_generating)).assertIsDisplayed()
    compose.onNodeWithTag(GenerationTags.CANCEL).assertIsDisplayed()

    dispatcher.scheduler.advanceTimeBy(9_999L)
    drain()
    compose.onNodeWithText(label(R.string.today_generating)).assertIsDisplayed()
    dispatcher.scheduler.advanceTimeBy(1L)
    drain()
    compose.onNodeWithText(label(R.string.today_generating_late)).assertIsDisplayed()

    compose.onNodeWithTag(GenerationTags.CANCEL).performClick()
    drain()
    assertTrue(generator.cancelled)
    assertDraftVisible()
    assertEquals(0, backs)
  }

  @Test
  fun `the secondary error action hides the failure and returns to the draft`() {
    val generator = FakeGenerator(GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()))
    val viewModel = filled(CheckinViewModel(generator))
    render(viewModel)

    compose.runOnIdle { viewModel.generate() }
    drain()
    compose.onNodeWithText(label(R.string.today_error_title)).assertIsDisplayed()

    compose.onNodeWithText(label(R.string.checkin_edit_form)).performClick()
    drain()
    assertDraftVisible()
    assertEquals(0, backs)
  }

  @Test
  fun `system back cancels generation and returns to the draft`() {
    val gate = CompletableDeferred<Unit>()
    val generator = FakeGenerator(GenerationOutcome.Generated("w1")).apply { this.gate = gate }
    val viewModel = filled(CheckinViewModel(generator))
    render(viewModel)

    compose.runOnIdle { viewModel.generate() }
    drain()
    pressBack()
    drain()
    assertTrue(generator.cancelled)
    assertDraftVisible()
    assertEquals(0, backs)
  }

  @Test
  fun `system back hides the error and returns to the draft`() {
    val generator = FakeGenerator(GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()))
    val viewModel = filled(CheckinViewModel(generator))
    render(viewModel)

    compose.runOnIdle { viewModel.generate() }
    drain()
    compose.onNodeWithText(label(R.string.today_error_title)).assertIsDisplayed()
    pressBack()
    drain()
    assertDraftVisible()
    assertEquals(0, backs)
  }

  @Test
  fun `system back on the form leaves the screen exactly once`() {
    render(filled(CheckinViewModel(FakeGenerator())))
    pressBack()
    drain()
    assertEquals(1, backs)
  }

  private fun render(viewModel: CheckinViewModel) {
    compose.setContent {
      AppTheme { Surface { CheckinRoute(viewModel, {}, {}, { backs++ }) } }
    }
    drain()
  }

  /** Current time only: advanceUntilIdle would fire the ten-second caption before it is due. */
  private fun drain() {
    repeat(2) {
      dispatcher.scheduler.runCurrent()
      compose.waitForIdle()
    }
  }

  private fun pressBack() {
    compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
  }

  private fun assertDraftVisible() {
    compose.onNodeWithText(label(R.string.checkin_title)).assertIsDisplayed()
    compose.onNodeWithText("Rack is busy").assertExists()
  }

  private fun label(id: Int): String =
    ApplicationProvider.getApplicationContext<Context>().getString(id)

  private fun filled(viewModel: CheckinViewModel): CheckinViewModel {
    viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
    viewModel.onEvent(CheckinReducer.Event.EnergySelected(4))
    viewModel.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.LowerBack))
    viewModel.onEvent(CheckinReducer.Event.NoteChanged("Rack is busy"))
    return viewModel
  }
}
