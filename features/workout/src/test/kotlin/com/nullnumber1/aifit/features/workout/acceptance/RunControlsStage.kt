package com.nullnumber1.aifit.features.workout.acceptance

import android.Manifest
import android.app.Application
import android.os.Looper
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.test.core.app.ApplicationProvider
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.preview.vm.PreviewVmFixtures
import com.nullnumber1.aifit.features.workout.run.ui.RUN_START_PAUSE_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TIMER_RING_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TOOLBAR_OVERFLOW_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.vm.FakeRunWorkouts
import com.nullnumber1.aifit.features.workout.run.vm.FakeTimer
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunRoute
import com.nullnumber1.aifit.features.workout.run.vm.WorkoutRunViewModel
import com.nullnumber1.aifit.features.workout.run.vm.noOpAppScope
import java.time.Duration as JavaDuration
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.cancel
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowSystemClock

private const val FRAME_MS = 16L
private const val OPEN_FRAMES = 60
private const val AWAY = "Synthetic Today"

/** Length of the initial countdown, which is part of the elapsed time of a run (F7). */
private const val COUNTDOWN_SEC = 10

/**
 * The run route with its real ViewModel over a timer that the test drives. After [open] the time
 * stands still: only [pass] moves it, so a tap falls exactly where the test puts it.
 */
internal class RunControlsStage(
  private val compose: ComposeContentTestRule,
  record: WorkoutRecord = lastBlockRecord(),
  initial: TimerStatus? = null,
) {
  private val app = ApplicationProvider.getApplicationContext<Application>()
  private var shown by mutableStateOf<WorkoutRunViewModel?>(null)
  val workouts = FakeRunWorkouts(record)
  val timer = FakeTimer(initial)
  val summaries = mutableListOf<String>()

  val viewModel: WorkoutRunViewModel
    get() = assertNotNull(shown, "setup: the run screen is closed")

  fun open() {
    shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
    shown = newViewModel()
    compose.setContent {
      AppTheme {
        Surface {
          val current = shown
          if (current == null) Text(AWAY)
          else WorkoutRunRoute(current, onOpenSummary = { summaries += it }, onBack = {})
        }
      }
    }
    compose.waitForIdle()
    compose.mainClock.autoAdvance = false
  }

  fun leave() {
    compose.runOnUiThread {
      viewModel.viewModelScope.cancel()
      shown = null
      Snapshot.sendApplyNotifications()
    }
    pass(FRAME_MS * 2)
    compose.onNodeWithText(AWAY).assertExists()
  }

  /**
   * As the navigation does it: every opening gets a new ViewModel. Returns at the first content,
   * which is the node with [firstTag].
   */
  fun openAgain(firstTag: String = RUN_START_PAUSE_TAG) {
    compose.runOnUiThread { shown = newViewModel() }
    repeat(OPEN_FRAMES) {
      pass(FRAME_MS)
      val controls = compose.onAllNodesWithTag(firstTag).fetchSemanticsNodes()
      if (controls.isNotEmpty()) return
    }
    error("setup: the run screen did not open")
  }

  /** Moves the frames, the delays of effects and the system clock together. */
  fun pass(millis: Long) {
    repeat((millis / FRAME_MS).toInt()) {
      ShadowSystemClock.advanceBy(JavaDuration.ofMillis(FRAME_MS))
      shadowOf(Looper.getMainLooper()).idle()
      compose.mainClock.advanceTimeByFrame()
    }
    shadowOf(Looper.getMainLooper()).idle()
  }

  fun emit(status: TimerStatus) {
    compose.runOnUiThread { timer.emit(status) }
    pass(FRAME_MS * 2)
  }

  /** The timer ends by itself. The next [pass] shows it, so a test counts from this moment. */
  fun end(block: Int, workSec: Int) {
    val finished = running(block, workSec)
    compose.runOnUiThread {
      timer.emit(
        finished.copy(
          state =
            finished.state.copy(
              phase = TimerPhase.Finished,
              phaseElapsed = 0.seconds,
              phaseRemaining = 0.seconds,
              finishReason = FinishReason.TimeCap,
            ),
        ),
      )
    }
  }

  fun tapStartPause() {
    compose.onNodeWithTag(RUN_START_PAUSE_TAG).performClick()
  }

  fun tap(label: Int) {
    compose.onNodeWithText(app.getString(label)).performClick()
  }

  fun shows(label: Int): Boolean =
    compose.onAllNodesWithText(app.getString(label)).fetchSemanticsNodes().isNotEmpty()

  fun openOverflow() {
    compose.onNodeWithTag(RUN_TOOLBAR_OVERFLOW_TAG).performClick()
    pass(FRAME_MS * OPEN_FRAMES)
  }

  fun hasOverflow(): Boolean =
    compose.onAllNodesWithTag(RUN_TOOLBAR_OVERFLOW_TAG).fetchSemanticsNodes().isNotEmpty()

  fun rounds(): Int {
    val ready = viewModel.state.value as? RunScreenState.Ready
    return assertNotNull(ready, "setup: the run is not shown").run.roundsCounted
  }

  /** What a screen reader says for the clock. */
  fun spokenClock(): String {
    val ring = compose.onNodeWithTag(RUN_TIMER_RING_TAG).fetchSemanticsNode()
    return ring.config[SemanticsProperties.ContentDescription].joinToString(" ")
  }

  /** Every text drawn inside the ring. */
  fun clockTexts(): List<String> = clockTexts(compose)

  /** The clock is still there with the measured time, and nothing was completed or opened. */
  fun assertFinishedClock(seconds: Int) {
    val spoken = spokenClock()
    val done = app.getString(R.string.run_phase_finished)
    assertEquals("$done, $seconds seconds elapsed", spoken)
    assertEquals(emptyList<Int>(), workouts.completedWrites, "completed blocks")
    assertEquals(emptyList<String>(), summaries, "opened feedback screens")
  }

  private fun newViewModel() =
    WorkoutRunViewModel(
      workoutId = RunVmFixtures.ID,
      workouts = workouts,
      catalog = PreviewVmFixtures.catalog,
      timer = timer,
      savedState = SavedStateHandle(),
      text = app::getString,
      appScope = noOpAppScope,
    )

  companion object {
    /** Everything but the last block, a For Time with a cap of 600 s, is done. */
    fun lastBlockRecord(): WorkoutRecord =
      RunVmFixtures.record(
        completedBlocks = setOf(RunVmFixtures.WARMUP, RunVmFixtures.STRENGTH, RunVmFixtures.AMRAP),
      )

    /** A run of [block] that has worked for [workSec] seconds after the countdown. */
    fun running(block: Int, workSec: Int, paused: Boolean = false): TimerStatus {
      val status =
        RunVmFixtures.status(
          block = block,
          phase = TimerPhase.Work,
          elapsed = workSec.seconds,
          remaining = 600.seconds - workSec.seconds,
          paused = paused,
          startedAtNanos = 1L,
        )
      return status.copy(
        state = status.state.copy(totalElapsed = (workSec + COUNTDOWN_SEC).seconds),
      )
    }

    fun clockTexts(compose: ComposeContentTestRule): List<String> {
      val hasText =
        SemanticsMatcher("has a text") { node ->
          node.config.getOrNull(SemanticsProperties.Text).orEmpty().isNotEmpty()
        }
      return compose
        .onAllNodes(
          hasText and hasAnyAncestor(hasTestTag(RUN_TIMER_RING_TAG)),
          useUnmergedTree = true,
        )
        .fetchSemanticsNodes()
        .map { node -> node.config[SemanticsProperties.Text].joinToString(" ") { it.text } }
    }
  }
}
