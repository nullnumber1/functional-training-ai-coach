package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val STARTED = "startBlock 3 ForTime"

/** Acceptance tests of #716, part 2: quick taps on Start, Pause and Resume count once (F7). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class StartDoubleTapAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `two taps on Start 80 ms apart leave the timer running`() {
    val stage = opened()
    doubleTap(stage, 80)

    assertTimer(stage, paused = false, STARTED)
  }

  @Test
  fun `two taps on Start 150 ms apart leave the timer running`() {
    val stage = opened()
    doubleTap(stage, 150)

    assertTimer(stage, paused = false, STARTED)
  }

  @Test
  fun `separate taps start, pause and resume the timer`() {
    val stage = opened()

    stage.tapStartPause()
    stage.pass(608)
    assertTimer(stage, paused = false, STARTED)
    stage.tapStartPause()
    stage.pass(608)
    assertTimer(stage, paused = true, STARTED, "pause")
    stage.tapStartPause()
    stage.pass(608)
    assertTimer(stage, paused = false, STARTED, "pause", "resume")
  }

  @Test
  fun `two taps on Pause leave the timer paused`() {
    val stage = running(paused = false)
    doubleTap(stage, 80)

    assertTimer(stage, paused = true, "pause")
  }

  @Test
  fun `two taps on Resume leave the timer running`() {
    val stage = running(paused = true)
    doubleTap(stage, 80)

    assertTimer(stage, paused = false, "resume")
  }

  @Test
  fun `a round is counted right after Resume`() {
    val stage = running(paused = true)

    stage.tapStartPause()
    stage.pass(80)
    stage.tap(R.string.run_add_round)
    stage.pass(80)

    assertEquals(1, stage.rounds())
  }

  @Test
  fun `quick taps on the round button are all counted`() {
    val stage = running(paused = false)

    repeat(3) {
      stage.tap(R.string.run_add_round)
      stage.pass(80)
    }

    assertEquals(3, stage.rounds())
  }

  @Test
  fun `Finish works right after Start`() {
    val stage = opened()

    stage.tapStartPause()
    stage.pass(80)
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)

    assertEquals(listOf(STARTED, "finish"), stage.timer.calls)
  }

  @Test
  fun `the timer started by a double tap runs after leaving the screen`() {
    val stage = opened()
    doubleTap(stage, 80)

    stage.leave()
    stage.openAgain()

    assertTimer(stage, paused = false, STARTED)
  }

  @Test
  fun `a paused timer restored after process death resumes with the first tap`() {
    val stage =
      RunControlsStage(
        compose,
        initial = RunControlsStage.running(RunVmFixtures.FOR_TIME, 21, paused = true),
      )
    stage.open()
    stage.leave()
    stage.openAgain()

    stage.tapStartPause()
    stage.pass(80)

    assertTimer(stage, paused = false, "resume")
  }

  @Test
  fun `a call right after Start keeps the timer paused until it ends`() {
    val stage = opened()
    stage.tapStartPause()
    stage.pass(48)
    compose.runOnUiThread { stage.timer.pause() }
    stage.pass(48)

    stage.tapStartPause()
    stage.pass(80)
    assertTimer(stage, paused = true, STARTED, "pause")

    compose.runOnUiThread { stage.timer.resume() }
    stage.pass(80)
    assertTimer(stage, paused = false, STARTED, "pause", "resume")
  }

  private fun doubleTap(stage: RunControlsStage, gapMs: Long) {
    stage.tapStartPause()
    stage.pass(gapMs)
    stage.tapStartPause()
    stage.pass(640)
  }

  private fun assertTimer(stage: RunControlsStage, paused: Boolean, vararg calls: String) {
    assertEquals(calls.toList(), stage.timer.calls, "timer commands")
    assertEquals(paused, stage.timer.status.value?.paused, "the timer is paused")
  }

  private fun opened(): RunControlsStage = RunControlsStage(compose).also { it.open() }

  private fun running(paused: Boolean): RunControlsStage {
    val stage = opened()
    stage.emit(RunControlsStage.running(RunVmFixtures.FOR_TIME, 21, paused))
    return stage
  }
}
