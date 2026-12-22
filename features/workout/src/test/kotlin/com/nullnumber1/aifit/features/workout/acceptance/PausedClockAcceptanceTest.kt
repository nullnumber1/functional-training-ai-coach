package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val RU_PHONE = "ru-w411dp-h891dp-xxhdpi"

/** Acceptance tests of #716, part 3: the clock of a paused timer says so (F7). */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PausedClockAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `the countdown says Paused and then Get ready`() =
    assertPauseAndResume(countdown, "Paused", "Get ready", "7 seconds remaining")

  @Test
  fun `work says Paused and then Work`() =
    assertPauseAndResume(work, "Paused", "Work", "21 seconds elapsed")

  @Test
  fun `rest says Paused and then Rest`() =
    assertPauseAndResume(rest, "Paused", "Rest", "12 seconds remaining", intervals())

  @Test
  @Config(qualifiers = RU_PHONE)
  fun `the Russian countdown says Paused and then the phase`() =
    assertPauseAndResume(countdown, "Пауза", "Приготовиться", "осталось 7 секунд")

  @Test
  @Config(qualifiers = RU_PHONE)
  fun `Russian work says Paused and then the phase`() =
    assertPauseAndResume(work, "Пауза", "Работа", "прошло 21 секунда")

  @Test
  @Config(qualifiers = RU_PHONE)
  fun `Russian rest says Paused and then the phase`() =
    assertPauseAndResume(rest, "Пауза", "Отдых", "осталось 12 секунд", intervals())

  @Test
  fun `a paused interval keeps its round`() {
    val stage = opened(intervals())
    stage.emit(rest)
    val round = stage.clockTexts().filter { it.startsWith("Round") }
    assertEquals(1, round.size, "setup: the round is shown")

    stage.emit(rest.copy(paused = true))

    assertEquals(round, stage.clockTexts().filter { it.startsWith("Round") })
    assertCaption(stage, "Paused", "Rest")
  }

  @Test
  fun `Ready and Done keep their captions`() {
    val stage = opened()
    assertCaption(stage, "Ready", "Paused")

    stage.end(RunVmFixtures.FOR_TIME, workSec = 21)
    stage.pass(80)

    assertCaption(stage, "Done", "Paused")
  }

  @Test
  fun `the caption is Paused after leaving the screen`() {
    val stage = opened()
    stage.emit(work.copy(paused = true))

    stage.leave()
    stage.openAgain()

    assertCaption(stage, "Paused", "Work")
  }

  @Test
  fun `a paused timer restored after process death says Paused`() {
    val stage = RunControlsStage(compose, initial = work.copy(paused = true))
    stage.open()

    assertCaption(stage, "Paused", "Work")
  }

  @Test
  fun `the caption matches the timer after two taps on Pause`() {
    val stage = opened()
    stage.emit(work)

    stage.tapStartPause()
    stage.pass(80)
    stage.tapStartPause()
    stage.pass(640)

    assertEquals(true, stage.timer.status.value?.paused, "the timer is paused")
    assertCaption(stage, "Paused", "Work")
  }

  @Test
  fun `a pause and a resume from the notification change the caption`() {
    val stage = opened()
    stage.emit(work)

    compose.runOnUiThread { stage.timer.pause() }
    stage.pass(80)
    assertCaption(stage, "Paused", "Work")

    compose.runOnUiThread { stage.timer.resume() }
    stage.pass(80)
    assertCaption(stage, "Work", "Paused")
  }

  private fun assertPauseAndResume(
    status: TimerStatus,
    paused: String,
    phase: String,
    time: String,
    record: WorkoutRecord = RunControlsStage.lastBlockRecord(),
  ) {
    val stage = opened(record)
    stage.emit(status)
    assertCaption(stage, phase, paused)

    stage.emit(status.copy(paused = true))
    assertCaption(stage, paused, phase)
    val spoken = stage.spokenClock()
    assertTrue(spoken.contains(paused, ignoreCase = true), "no pause in \"$spoken\"")
    assertTrue(spoken.contains(time), "no '$time' in '$spoken'")

    stage.emit(status)
    assertCaption(stage, phase, paused)
    assertFalse(stage.spokenClock().contains(paused, ignoreCase = true), "the pause is still said")
  }

  private fun assertCaption(stage: RunControlsStage, shown: String, hidden: String) {
    val texts = stage.clockTexts()
    assertTrue(shown in texts, "no \"$shown\" in the clock: $texts")
    assertFalse(hidden in texts, "\"$hidden\" in the clock: $texts")
  }

  private fun opened(
    record: WorkoutRecord = RunControlsStage.lastBlockRecord(),
  ): RunControlsStage = RunControlsStage(compose, record).also { it.open() }

  /** The last block is Intervals: the only kind of block with a rest inside the ring. */
  private fun intervals(): WorkoutRecord {
    val record = RunControlsStage.lastBlockRecord()
    val last =
      record.plan.blocks
        .last()
        .copy(
          format = BlockFormat.Intervals,
          timer =
            TimerSpec(
              durationSec = null,
              timeCapSec = null,
              intervalSec = null,
              workSec = 40,
              restSec = 20,
              rounds = 8,
            ),
        )
    return record.copy(plan = record.plan.copy(blocks = record.plan.blocks.dropLast(1) + last))
  }

  private companion object {
    val countdown: TimerStatus =
      RunVmFixtures.status(
        RunVmFixtures.FOR_TIME,
        TimerPhase.Countdown,
        elapsed = 3.seconds,
        remaining = 7.seconds,
        startedAtNanos = 1L,
      )
    val work: TimerStatus = RunControlsStage.running(RunVmFixtures.FOR_TIME, 21)
    val rest: TimerStatus =
      RunVmFixtures.status(
        RunVmFixtures.FOR_TIME,
        TimerPhase.Rest,
        elapsed = 8.seconds,
        remaining = 12.seconds,
        round = 2,
        totalRounds = 8,
        startedAtNanos = 1L,
      )
  }
}
