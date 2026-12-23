package com.nullnumber1.aifit.features.workout.run.vm

import android.Manifest
import android.app.Application
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RUN_START_PAUSE_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TIMER_RING_TAG
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Quick taps on the run screen with its ViewModel: Finish, Start, Pause and Resume (#716). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class WorkoutRunQuickTapsTest {
  @get:Rule val compose = createComposeRule()

  private val app: Application = ApplicationProvider.getApplicationContext()
  private val appScope = CoroutineScope(Dispatchers.Unconfined)
  private val timer = FakeTimer()
  private val workouts = FakeRunWorkouts(RunVmFixtures.record(completedBlocks = setOf(0, 1, 2)))
  private val summaries = mutableListOf<String>()
  private var viewModel by mutableStateOf<WorkoutRunViewModel?>(null)

  @Before
  fun setUp() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
  }

  @After
  fun tearDown() {
    appScope.cancel()
  }

  @Test
  fun `quick taps on finish workout keep the measured time on the screen`() {
    open(work())
    tapFinishWorkout()
    pass(80)
    tapFinishWorkout()
    pass(70)
    tapFinishWorkout()
    pass(80)

    assertClock(DONE)
    assertEquals(emptyList(), workouts.completedWrites)
    assertEquals(emptyList(), summaries)
    assertEquals(MEASURED_SEC, workouts.timerDrafts.single().timeSec)

    pass(370)
    tapFinishWorkout()
    pass(80)
    assertCompleted()
    assertEquals(MEASURED_SEC, workouts.timerDrafts.single().timeSec)
  }

  @Test
  fun `a tap right after the time cap does not complete the block`() {
    open(work())
    timer.emit(ended(TimerEngine.COUNTDOWN + 600.seconds, FinishReason.TimeCap))
    pass(80)
    tapFinishWorkout()
    pass(80)
    assertEquals(emptyList(), workouts.completedWrites)

    pass(520)
    tapFinishWorkout()
    pass(80)
    assertCompleted()
  }

  @Test
  fun `quick taps on finish do not open the next block`() {
    workouts.flow.value =
      workouts.flow.value?.let { record ->
        val blocks = record.plan.blocks
        record.copy(plan = record.plan.copy(blocks = blocks + blocks.first()))
      }
    open(work())
    tap(R.string.run_finish)
    pass(80)
    // The next block button moves to the place of Finish; the second tap reaches it.
    tap(R.string.run_next_block)
    pass(80)

    assertEquals(listOf("finish"), timer.calls)
    assertEquals(emptyList(), workouts.completedWrites)
    assertClock(DONE)
  }

  @Test
  fun `a run opened again after quick taps shows its time and finishes at the first tap`() {
    open(work())
    tapFinishWorkout()
    pass(80)
    tapFinishWorkout()
    pass(80)
    viewModel = null
    pass(80)

    // A new ViewModel, as after a return to the screen or a process death.
    viewModel = newViewModel()
    settle()
    assertClock(DONE)
    tapFinishWorkout()
    pass(80)
    assertCompleted()
  }

  @Test
  fun `quick taps on start leave the clock running`() {
    open(null)
    tapStartPause()
    pass(80)
    tapStartPause()
    pass(70)
    tapStartPause()
    pass(80)
    assertEquals(listOf("startBlock 3 ForTime"), timer.calls)
    assertClock("Get ready, 10 seconds remaining")

    viewModel = null
    pass(80)
    viewModel = newViewModel()
    settle()
    assertClock("Get ready, 10 seconds remaining")
    assertEquals(listOf("startBlock 3 ForTime"), timer.calls)
  }

  @Test
  fun `pause and resume react to the first of two quick taps`() {
    open(work())
    tapStartPause()
    pass(80)
    tapStartPause()
    pass(80)
    assertEquals(listOf("pause"), timer.calls)
    assertPaused()

    pass(440)
    tapStartPause()
    pass(80)
    tapStartPause()
    pass(80)
    assertEquals(listOf("pause", "resume"), timer.calls)
    assertClock("Work, 31 seconds elapsed")
  }

  @Test
  fun `a restored paused clock says so and resumes with the first tap`() {
    open(work().copy(paused = true))
    assertPaused()
    tapStartPause()
    pass(80)
    assertEquals(listOf("resume"), timer.calls)
  }

  /** A call or the notification pauses and resumes the clock without the toolbar. */
  @Test
  fun `a pause from outside changes the caption and the clock resumes after it`() {
    open(null)
    tapStartPause()
    pass(80)
    timer.pause()
    pass(80)
    assertPaused()

    timer.resume()
    pass(80)
    assertClock("Get ready, 10 seconds remaining")
  }

  private fun work(): TimerStatus =
    RunVmFixtures.status(
      RunVmFixtures.FOR_TIME,
      TimerPhase.Work,
      elapsed = TimerEngine.COUNTDOWN + MEASURED_SEC.seconds,
      remaining = 500.seconds,
    )

  private fun ended(elapsed: Duration, reason: FinishReason): TimerStatus =
    RunVmFixtures.status(
      RunVmFixtures.FOR_TIME,
      TimerPhase.Finished,
      elapsed = elapsed,
      finishReason = reason,
    )

  private fun open(status: TimerStatus?) {
    timer.emit(status)
    viewModel = newViewModel()
    compose.mainClock.autoAdvance = false
    compose.setContent {
      AppTheme {
        Surface {
          viewModel?.let { WorkoutRunRoute(it, onOpenSummary = summaries::add, onBack = {}) }
        }
      }
    }
    settle()
  }

  /** The state starts only when the screen collects it, so opening takes more than one round. */
  private fun settle() = repeat(3) { pass(80) }

  private fun newViewModel() =
    WorkoutRunViewModel(
      RunVmFixtures.ID,
      workouts,
      PreviewVmFixtures.catalog,
      timer,
      SavedStateHandle(),
      app::getString,
      appScope = appScope,
    )

  /** Lets the ViewModel work first, then moves the screen by exactly [millis]. */
  private fun pass(millis: Long) {
    compose.waitForIdle()
    compose.mainClock.advanceTimeBy(millis)
    compose.waitForIdle()
  }

  private fun tap(label: Int) {
    compose.onNodeWithText(app.getString(label)).performClick()
  }

  private fun tapFinishWorkout() = tap(R.string.run_finish_workout)

  private fun tapStartPause() {
    compose.onNodeWithTag(RUN_START_PAUSE_TAG).performClick()
  }

  private fun assertClock(description: String) {
    compose.onNodeWithTag(RUN_TIMER_RING_TAG).assertContentDescriptionEquals(description)
  }

  private fun assertPaused() {
    compose.onNodeWithTag(RUN_TIMER_RING_TAG).assertContentDescriptionContains("Paused, ", true)
  }

  private fun assertCompleted() {
    assertEquals(listOf(RunVmFixtures.FOR_TIME), workouts.completedWrites)
    assertEquals(listOf(RunVmFixtures.ID), summaries)
  }

  private companion object {
    const val MEASURED_SEC = 21
    const val DONE = "Done, 21 seconds elapsed"
  }
}
