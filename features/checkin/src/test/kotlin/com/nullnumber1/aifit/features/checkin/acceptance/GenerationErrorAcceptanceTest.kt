package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.EquipmentRef
import com.nullnumber1.aifit.core.model.EquipmentStatus
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.ui.component.EmptyStateTags
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.core.ui.theme.animatorDurationScale
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.R
import com.nullnumber1.aifit.features.checkin.vm.CheckinRoute
import com.nullnumber1.aifit.features.checkin.vm.CheckinViewModel
import com.nullnumber1.aifit.features.checkin.vm.FakeGenerator
import com.nullnumber1.aifit.features.checkin.vm.FakeSettings
import com.nullnumber1.aifit.features.checkin.vm.FakeWorkouts
import com.nullnumber1.aifit.features.checkin.vm.FixedClock
import com.nullnumber1.aifit.features.checkin.vm.TodayRoute
import com.nullnumber1.aifit.features.checkin.vm.TodayViewModel
import com.nullnumber1.aifit.features.checkin.vm.testAi
import com.nullnumber1.aifit.features.checkin.vm.workout
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** #632: a failed generation without a saved workout never locks the user out of Today. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class GenerationErrorAcceptanceTest {
  @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

  private val dispatcher = StandardTestDispatcher()
  private val context: Context = ApplicationProvider.getApplicationContext()
  private val previousScale = animatorDurationScale(context.contentResolver)

  private val store = FakeWorkouts()
  private val workouts = RunStore(store)
  private val settings = FakeSettings()
  private val openedRuns = mutableListOf<String>()
  private var checkins = 0

  /** False while another screen covers Today; the view model outlives it. */
  private var todayVisible by mutableStateOf(true)

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
    Settings.Global.putFloat(
      context.contentResolver,
      Settings.Global.ANIMATOR_DURATION_SCALE,
      0f,
    )
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
    Settings.Global.putFloat(
      context.contentResolver,
      Settings.Global.ANIMATOR_DURATION_SCALE,
      previousScale,
    )
  }

  @Test
  fun `the secondary action leaves an error that offers Retry`() {
    failOnToday(AiFailureKind.Offline)
    button(R.string.today_retry).assertIsDisplayed()

    secondaryAction().performClick()
    drain()

    assertNormalToday()
  }

  @Test
  fun `the secondary action leaves an error that offers Settings`() {
    failOnToday(AiFailureKind.Unauthorized)
    button(R.string.today_settings).assertIsDisplayed()

    secondaryAction().performClick()
    drain()

    assertNormalToday()
  }

  @Test
  fun `Today shows an icon in the shape and on Retry`() {
    failOnToday(AiFailureKind.Offline)

    assertIcons(R.string.today_retry)
  }

  @Test
  fun `Today shows an icon in the shape and on Settings`() {
    failOnToday(AiFailureKind.Unauthorized)

    assertIcons(R.string.today_settings)
  }

  @Test
  fun `check-in shows an icon in the shape and on Retry`() {
    failOnCheckin(AiFailureKind.Offline)

    assertIcons(R.string.today_retry)
  }

  @Test
  fun `check-in shows an icon in the shape and on Settings`() {
    failOnCheckin(AiFailureKind.Unauthorized)

    assertIcons(R.string.today_settings)
  }

  @Test
  fun `the secondary action of check-in still returns to the form`() {
    failOnCheckin(AiFailureKind.Offline)

    button(R.string.checkin_edit_form).performClick()
    drain()

    compose.onNodeWithText(text(R.string.checkin_title)).assertIsDisplayed()
  }

  @Test
  fun `an error next to a saved workout stays a banner with Retry and Dismiss`() {
    store.nextFlow.value = workout("saved")
    val viewModel = today(failing(AiFailureKind.Offline))

    compose.runOnIdle { viewModel.generateWithoutCheckin() }
    drain()

    compose.onNodeWithText(text(R.string.today_error_with_workout)).assertIsDisplayed()
    button(R.string.today_retry).assertIsDisplayed()
    button(R.string.today_dismiss_error).performClick()
    drain()
    compose.onNodeWithText(text(R.string.today_error_title)).assertDoesNotExist()
    compose.onNodeWithText("Synthetic session").assertExists()
  }

  @Test
  fun `the dismissed error does not return after a visit to check-in`() {
    failOnToday(AiFailureKind.Offline)
    secondaryAction().performClick()
    drain()

    button(R.string.today_checkin_generate).performClick()
    assertEquals(1, checkins)
    compose.runOnIdle { todayVisible = false }
    drain()
    compose.runOnIdle { todayVisible = true }
    drain()

    assertNormalToday()
  }

  @Test
  fun `system Back on the error is not taken by Today`() {
    failOnToday(AiFailureKind.Offline)

    assertFalse(compose.activity.onBackPressedDispatcher.hasEnabledCallbacks())
  }

  @Test
  fun `a new process opens Today without the error and without a request`() {
    val before = failing(AiFailureKind.Offline)
    val dead = viewModel(before)
    dead.generateWithoutCheckin()
    dispatcher.scheduler.runCurrent()
    assertEquals(1, before.calls.size, "setup: the first process must have failed")

    val after = FakeGenerator()
    today(after)

    assertNormalToday()
    assertEquals(0, after.calls.size)
  }

  @Test
  fun `a run starts after an offline error is dismissed`() {
    val generator = failing(AiFailureKind.Offline)
    generator.options = CheckinOptions(places = listOf(park))
    val viewModel = failOnToday(generator)
    secondaryAction().performClick()
    drain()

    button(R.string.today_start_run).performClick()
    drain()
    compose.runOnIdle { viewModel.startRun() }
    drain()

    assertEquals(listOf(park.id), workouts.runPlaces)
    assertEquals(listOf(RUN_ID), openedRuns)
  }

  @Test
  fun `Retry without a connection shows the error again with both actions`() {
    val generator = failing(AiFailureKind.Offline, AiFailureKind.Offline)
    failOnToday(generator)

    button(R.string.today_retry).performClick()
    drain()

    assertEquals(2, generator.calls.size)
    compose.onNodeWithText(text(R.string.today_error_title)).assertIsDisplayed()
    button(R.string.today_retry).assertIsDisplayed()
    secondaryAction().assertIsDisplayed()
  }

  @Test
  fun `two taps on Retry start one generation`() {
    val generator = failing(AiFailureKind.Offline, AiFailureKind.Offline)
    failOnToday(generator)
    val gate = CompletableDeferred<Unit>()
    generator.gate = gate
    val retry = clickOf(button(R.string.today_retry))

    compose.runOnUiThread {
      retry()
      retry()
    }
    drain()

    assertEquals(2, generator.calls.size, "one failed request and one retry")
    compose.onNodeWithText(text(R.string.today_generating)).assertIsDisplayed()
  }

  @Test
  fun `the secondary action right after Retry keeps the running generation`() {
    val generator = failing(AiFailureKind.Offline, AiFailureKind.Offline)
    failOnToday(generator)
    generator.gate = CompletableDeferred()
    val retry = clickOf(button(R.string.today_retry))
    val secondary = clickOf(secondaryAction())

    compose.runOnUiThread {
      retry()
      secondary()
    }
    drain()

    assertFalse(generator.cancelled)
    compose.onNodeWithText(text(R.string.today_generating)).assertIsDisplayed()
  }

  @Test
  fun `a workout that appears during the error is shown under the banner`() {
    failOnToday(AiFailureKind.Offline)

    compose.runOnIdle { store.nextFlow.value = workout("appeared") }
    drain()

    compose.onNodeWithText("Synthetic session").assertExists()
    compose.onNodeWithText(text(R.string.today_error_with_workout)).assertIsDisplayed()
  }

  @Test
  fun `a removed API key replaces the error with the setup state`() {
    failOnToday(AiFailureKind.Offline)

    compose.runOnIdle { settings.aiFlow.value = testAi.copy(hasKey = false) }
    drain()

    compose.onNodeWithText(text(R.string.today_setup_title)).assertIsDisplayed()
    compose.onNodeWithText(text(R.string.today_error_title)).assertDoesNotExist()
  }

  private fun failing(vararg kinds: AiFailureKind): FakeGenerator =
    FakeGenerator(*kinds.map { GenerationOutcome.Failed(it, emptyList()) }.toTypedArray())

  private fun viewModel(generator: FakeGenerator) =
    TodayViewModel(
      workouts = workouts,
      settings = settings,
      generator = generator,
      clock = FixedClock(Instant.parse("2026-12-06T12:00:00Z")),
      zone = ZoneId.of("UTC"),
    )

  private fun today(generator: FakeGenerator): TodayViewModel {
    val viewModel = viewModel(generator)
    compose.setContent {
      AppTheme {
        Surface {
          if (todayVisible) {
            TodayRoute(
              viewModel = viewModel,
              onOpenPreview = { _, _ -> },
              onOpenRun = { openedRuns += it },
              onCheckin = { checkins++ },
              onOpenSettings = {},
            )
          }
        }
      }
    }
    drain()
    return viewModel
  }

  private fun failOnToday(kind: AiFailureKind): TodayViewModel = failOnToday(failing(kind))

  /** Today without a workout, after a failed generation started from its own action. */
  private fun failOnToday(generator: FakeGenerator): TodayViewModel {
    val viewModel = today(generator)
    button(R.string.today_generate_without_checkin).performClick()
    drain()
    compose.onNodeWithText(text(R.string.today_error_title)).assertIsDisplayed()
    return viewModel
  }

  private fun failOnCheckin(kind: AiFailureKind) {
    val viewModel = CheckinViewModel(failing(kind))
    viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
    viewModel.onEvent(CheckinReducer.Event.EnergySelected(4))
    compose.setContent { AppTheme { Surface { CheckinRoute(viewModel, {}, {}, {}) } } }
    drain()
    compose.runOnIdle { viewModel.generate() }
    drain()
    compose.onNodeWithText(text(R.string.today_error_title)).assertIsDisplayed()
  }

  private fun assertNormalToday() {
    compose.onNodeWithText(text(R.string.today_error_title)).assertDoesNotExist()
    button(R.string.today_checkin_generate).assertIsDisplayed()
    button(R.string.today_start_run).assertIsDisplayed()
  }

  /**
   * A decorative icon has no semantics of its own. Next to one the label is no longer in the middle
   * of its button, on whichever side the icon is.
   */
  private fun assertIcons(action: Int) {
    compose.onNodeWithTag(EmptyStateTags.ICON, useUnmergedTree = true).assertIsDisplayed()
    val button = button(action).fetchSemanticsNode().boundsInRoot
    val label =
      compose.onNodeWithText(text(action), useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    val shift = abs(label.center.x - button.center.x)
    val minimum = with(compose.density) { 8.dp.toPx() }
    assertTrue(shift >= minimum, "\"${text(action)}\" is centered alone: no icon beside it")
  }

  private fun button(label: Int): SemanticsNodeInteraction =
    compose.onNode(hasClickAction() and hasText(text(label)))

  /** The action next to Retry or Settings; its label is not fixed by the ticket. */
  private fun secondaryAction(): SemanticsNodeInteraction {
    val primary: SemanticsMatcher =
      hasText(text(R.string.today_retry)) or hasText(text(R.string.today_settings))
    return compose.onNode(hasClickAction() and !primary)
  }

  private fun clickOf(node: SemanticsNodeInteraction): () -> Unit {
    val click = checkNotNull(node.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
    return { assertTrue(click(), "setup: the tap was not handled") }
  }

  /** Current time only, so the timers of a running request do not advance. */
  private fun drain() {
    repeat(3) {
      dispatcher.scheduler.runCurrent()
      compose.waitForIdle()
    }
  }

  private fun text(id: Int): String = context.getString(id)

  private companion object {
    const val RUN_ID = "created-run"

    val park =
      Place(
        id = "park",
        name = "Park",
        type = PlaceType.Outdoors,
        inventory =
          mapOf(EquipmentRef.BuiltIn(Equipment.RunningRoute) to EquipmentStatus.Available),
      )
  }
}

/** Workouts that accept a run session and remember its place. */
private class RunStore(store: FakeWorkouts) : WorkoutRepository by store {
  val runPlaces = mutableListOf<String>()

  override suspend fun createRunSession(plan: WorkoutPlan, placeId: String, at: Instant): String {
    runPlaces += placeId
    return "created-run"
  }
}
