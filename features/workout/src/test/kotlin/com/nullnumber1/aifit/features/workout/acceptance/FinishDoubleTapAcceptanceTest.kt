package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.features.workout.R
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Acceptance tests of #716, part 1: quick taps on Finish keep the finished clock (F7). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class FinishDoubleTapAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `two taps 80 ms apart keep the finished clock`() = assertDoubleTapKeepsClock(80)

  @Test fun `two taps 150 ms apart keep the finished clock`() = assertDoubleTapKeepsClock(150)

  @Test
  fun `a tap 600 ms after the first one completes the block`() {
    val stage = runningLastBlock()

    stage.tap(R.string.run_finish_workout)
    stage.pass(80)
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)
    stage.assertFinishedClock(WORK_SEC)
    stage.pass(480)
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)

    assertCompleted(stage)
  }

  @Test
  fun `two separate taps finish the timer and then the workout`() {
    val stage = runningLastBlock()

    stage.tap(R.string.run_finish_workout)
    stage.pass(640)
    stage.assertFinishedClock(WORK_SEC)
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)

    assertCompleted(stage)
  }

  @Test
  fun `a tap right after the cap does not complete the block`() {
    val stage = runningLastBlock()

    stage.end(RunVmFixtures.FOR_TIME, workSec = 45)
    stage.pass(80)
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)
    stage.assertFinishedClock(45)

    stage.pass(480)
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)
    assertCompleted(stage)
  }

  @Test
  fun `a pause meant for the clock does not start it again after the cap`() {
    val stage = runningLastBlock()

    stage.end(RunVmFixtures.FOR_TIME, workSec = 45)
    stage.pass(80)
    stage.tapStartPause()
    stage.pass(80)

    assertEquals(emptyList<String>(), stage.timer.calls, "timer commands")
    stage.assertFinishedClock(45)
  }

  @Test
  fun `Start right after Finish does not start the clock again`() {
    val stage = runningLastBlock()

    stage.tap(R.string.run_finish_workout)
    stage.pass(80)
    stage.tapStartPause()
    stage.pass(80)

    assertEquals(listOf("finish"), stage.timer.calls, "timer commands")
    stage.assertFinishedClock(WORK_SEC)
  }

  @Test
  @Config(qualifiers = "en-w700dp-h1000dp-xxhdpi")
  fun `Finish and a second tap do not open the next block`() {
    val stage = runningMiddleBlock()
    assertFalse(stage.hasOverflow(), "setup: Finish is on the bar")

    stage.tap(R.string.run_finish)
    stage.pass(80)
    stage.tap(R.string.run_next_block)
    stage.pass(80)
    stage.assertFinishedClock(WORK_SEC)

    stage.pass(480)
    stage.tap(R.string.run_next_block)
    stage.pass(80)
    assertEquals(listOf(MIDDLE_BLOCK), stage.workouts.completedWrites)
  }

  @Test
  @Config(qualifiers = "en-w320dp-h891dp-xxhdpi", fontScale = 1.5f)
  fun `Finish in the overflow menu and a tap on the bar do not open the next block`() {
    val stage = runningMiddleBlock()
    assertFalse(stage.shows(R.string.run_finish), "setup: Finish is in the menu")

    stage.openOverflow()
    stage.tap(R.string.run_finish)
    stage.pass(80)
    assertEquals(listOf("finish"), stage.timer.calls, "setup: the menu ended the timer")
    if (stage.shows(R.string.run_next_block)) stage.tap(R.string.run_next_block)
    else stage.tapStartPause()
    stage.pass(80)

    assertEquals(listOf("finish"), stage.timer.calls, "timer commands")
    stage.assertFinishedClock(WORK_SEC)
  }

  @Test
  fun `the draft keeps the time of the first tap`() {
    val stage = runningLastBlock()

    stage.tap(R.string.run_finish_workout)
    stage.pass(80)
    stage.tap(R.string.run_finish_workout)
    stage.pass(640)

    val drafts = stage.workouts.timerDrafts.map { it.blockIndex to it.timeSec }
    assertEquals(listOf<Pair<Int, Int?>>(RunVmFixtures.FOR_TIME to WORK_SEC), drafts)
    stage.assertFinishedClock(WORK_SEC)
  }

  @Test
  fun `a block change still blocks the bar for its own window`() {
    val stage = runningMiddleBlock()

    stage.end(MIDDLE_BLOCK, workSec = 45)
    stage.pass(640)
    stage.tap(R.string.run_next_block)
    stage.pass(80)
    val before = stage.timer.calls.toList()
    stage.tapStartPause()
    stage.pass(80)
    assertEquals(before, stage.timer.calls, "a tap inside the window")

    stage.pass(480)
    stage.tapStartPause()
    stage.pass(80)
    assertEquals(before + "startBlock $NEXT_BLOCK Amrap", stage.timer.calls)
  }

  @Test
  fun `a block change inside the window starts the window anew`() {
    val stage = runningMiddleBlock()

    stage.viewModel.finishEarly()
    stage.pass(320)
    stage.viewModel.nextBlock()
    stage.pass(320)
    val before = stage.timer.calls.toList()
    stage.tapStartPause()
    stage.pass(80)
    assertEquals(before, stage.timer.calls, "a tap 320 ms after the block change")

    stage.pass(320)
    stage.tapStartPause()
    stage.pass(80)
    assertEquals(before + "startBlock $NEXT_BLOCK Amrap", stage.timer.calls)
  }

  @Test
  fun `the finished clock is shown after leaving the screen and works at once`() {
    val stage = runningLastBlock()
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)

    stage.leave()
    stage.openAgain()
    stage.assertFinishedClock(WORK_SEC)
    stage.tap(R.string.run_finish_workout)
    stage.pass(80)

    assertCompleted(stage)
  }

  @Test
  fun `a finished timer restored after process death works at once`() {
    val stage = RunControlsStage(compose)
    stage.end(RunVmFixtures.FOR_TIME, WORK_SEC)
    stage.open()
    stage.leave()
    stage.openAgain()
    stage.assertFinishedClock(WORK_SEC)

    stage.tap(R.string.run_finish_workout)
    stage.pass(80)

    assertCompleted(stage)
  }

  private fun assertDoubleTapKeepsClock(gapMs: Long) {
    val stage = runningLastBlock()

    stage.tap(R.string.run_finish_workout)
    stage.pass(gapMs)
    stage.tap(R.string.run_finish_workout)
    stage.pass(640)

    assertEquals(listOf("finish"), stage.timer.calls, "timer commands")
    stage.assertFinishedClock(WORK_SEC)
  }

  private fun assertCompleted(stage: RunControlsStage) {
    assertEquals(listOf(RunVmFixtures.FOR_TIME), stage.workouts.completedWrites)
    assertEquals(listOf(RunVmFixtures.ID), stage.summaries)
  }

  private fun runningLastBlock(): RunControlsStage {
    val stage = RunControlsStage(compose)
    stage.open()
    stage.emit(RunControlsStage.running(RunVmFixtures.FOR_TIME, WORK_SEC))
    assertTrue(stage.shows(R.string.run_finish_workout), "setup: the last block is shown")
    return stage
  }

  private fun runningMiddleBlock(): RunControlsStage {
    val stage = RunControlsStage(compose, middleBlockRecord())
    stage.open()
    stage.emit(RunControlsStage.running(MIDDLE_BLOCK, WORK_SEC))
    return stage
  }

  /** The For Time block comes before the AMRAP. */
  private fun middleBlockRecord(): WorkoutRecord {
    val record =
      RunVmFixtures.record(completedBlocks = setOf(RunVmFixtures.WARMUP, RunVmFixtures.STRENGTH))
    val blocks = record.plan.blocks
    val swapped =
      listOf(
        blocks[RunVmFixtures.WARMUP],
        blocks[RunVmFixtures.STRENGTH],
        blocks[RunVmFixtures.FOR_TIME],
        blocks[RunVmFixtures.AMRAP],
      )
    return record.copy(plan = record.plan.copy(blocks = swapped))
  }

  private companion object {
    const val WORK_SEC = 21
    const val MIDDLE_BLOCK = 2
    const val NEXT_BLOCK = 3
  }
}
