package com.nullnumber1.aifit.features.workout.acceptance

import android.Manifest
import android.app.Application
import android.provider.Settings
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.service.ServiceTimerController
import com.nullnumber1.aifit.features.workout.run.service.TimerRuntimeHolder
import com.nullnumber1.aifit.features.workout.run.ui.RUN_START_PAUSE_TAG
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.features.workout.run.vm.noOpAppScope
import java.time.Duration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/** #711: the run screen over the real timer of the app, without any tone generator. */
@RunWith(AndroidJUnit4::class)
@Config(
  sdk = [35],
  qualifiers = "en-w411dp-h891dp-xxhdpi",
  shadows = [AudioSystemShadow::class],
)
class RunScreenWithoutSoundAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val app = ApplicationProvider.getApplicationContext<Application>()
  private val workouts =
    FakeRunWorkouts(
      RunVmFixtures.record(
        completedBlocks = setOf(RunVmFixtures.WARMUP, RunVmFixtures.STRENGTH, RunVmFixtures.AMRAP),
      ),
    )
  private var screen by mutableStateOf<WorkoutRunViewModel?>(null)

  @Before
  fun setUp() {
    AudioSystem.reset()
    AudioSystem.canCreate = { false }
    TimerRuntimeHolder.resetForTests()
    Settings.Global.putInt(app.contentResolver, Settings.Global.BOOT_COUNT, 7)
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    compose.setContent {
      AppTheme {
        Surface {
          val shown = screen
          if (shown == null) Text(TODAY)
          else {
            WorkoutRunRoute(
              shown,
              onOpenSummary = {},
              onBack = {},
              workoutId = RunVmFixtures.ID,
            )
          }
        }
      }
    }
  }

  @After
  fun tearDown() {
    screen?.viewModelScope?.cancel()
    TimerRuntimeHolder.resetForTests()
  }

  @Test
  fun `the run goes on after its screen was left and opened again`() {
    val started = startRun()

    leaveScreen()
    ShadowSystemClock.advanceBy(Duration.ofSeconds(30))
    openScreen()

    assertGoesOn(started)
    assertTrue(AudioSystem.requests.isNotEmpty(), "setup: no signal asked for a tone")
  }

  @Test
  fun `the run goes on after its screen was opened again twice`() {
    val started = startRun()

    repeat(2) {
      leaveScreen()
      ShadowSystemClock.advanceBy(Duration.ofSeconds(15))
      openScreen()
    }

    assertGoesOn(started)
  }

  @Test
  fun `the controls work after the screen was opened again`() {
    val started = startRun()
    leaveScreen()
    openScreen()
    awaitControl(R.string.run_pause)

    tapControl()
    awaitControl(R.string.run_resume)
    // The button drops a second tap that comes too soon (#716).
    compose.mainClock.advanceTimeBy(600)
    tapControl()
    awaitControl(R.string.run_pause)

    assertEquals(started.startedAtNanos, status()?.startedAtNanos)
  }

  @Test
  fun `the run goes on when its screen is opened after process death`() {
    val started = startRun()
    leaveScreen()
    // The old process is gone with its timer; the snapshot of the run is left.
    TimerRuntimeHolder.resetForTests()
    ShadowSystemClock.advanceBy(Duration.ofSeconds(30))

    openScreen()

    assertGoesOn(started)
  }

  private fun startRun(): TimerStatus {
    openScreen()
    awaitControl(R.string.run_start)
    tapControl()
    awaitControl(R.string.run_pause)
    return assertNotNull(status(), "setup: the run is started")
  }

  /** As the navigation does it: every opening gets a new ViewModel over the timer of the app. */
  private fun openScreen() {
    val timer = ServiceTimerController(app, TimerRuntimeHolder.get(app))
    val viewModel =
      WorkoutRunViewModel(
        workoutId = RunVmFixtures.ID,
        workouts = workouts,
        catalog = PreviewVmFixtures.catalog,
        timer = timer,
        savedState = SavedStateHandle(),
        text = app::getString,
        appScope = noOpAppScope,
      )
    compose.runOnIdle { screen = viewModel }
    compose.waitForIdle()
  }

  private fun leaveScreen() {
    compose.runOnIdle {
      screen?.viewModelScope?.cancel()
      screen = null
    }
    compose.waitForIdle()
    compose.onNodeWithText(TODAY).assertExists()
  }

  private fun assertGoesOn(started: TimerStatus) {
    awaitControl(R.string.run_pause)
    compose.waitUntil(WAIT_MS) { (status()?.state?.totalElapsed ?: 0.seconds) >= 30.seconds }
    val shown = assertNotNull(status(), "the run is lost")
    assertEquals(started.startedAtNanos, shown.startedAtNanos, "another run is shown")
    assertEquals(RunVmFixtures.FOR_TIME, shown.blockIndex)
    assertEquals(false, shown.paused)
  }

  private fun status(): TimerStatus? = TimerRuntimeHolder.get(app).status.value

  private fun tapControl() {
    compose.onNodeWithTag(RUN_START_PAUSE_TAG).performClick()
    compose.waitForIdle()
  }

  /** The timer works on its own thread, so the screen follows it a moment later. */
  private fun awaitControl(label: Int) {
    compose.waitUntil(WAIT_MS) {
      compose
        .onAllNodesWithContentDescription(app.getString(label))
        .fetchSemanticsNodes()
        .isNotEmpty()
    }
  }

  private companion object {
    const val TODAY = "Synthetic Today"
    const val WAIT_MS = 10_000L
  }
}
