package com.nullnumber1.aifit.features.workout.acceptance

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.workout.run.ui.REST_SKIP_BUTTON_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RUN_TOOLBAR_TAG
import com.nullnumber1.aifit.features.workout.run.ui.RestBar
import com.nullnumber1.aifit.features.workout.run.ui.sampleRestState
import com.nullnumber1.aifit.features.workout.run.vm.RunVmFixtures
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val REST_RU_PHONE = "ru-w411dp-h891dp-xxhdpi"

/** Longer than the entrance or the exit of the bar. */
private const val BAR_SETTLED_MS = 1_600L

/** Acceptance tests of #726: the bar of a paused rest between sets says that it is paused. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class PausedRestBarAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val bar by lazy { RestBarReader(compose) }

  @Test
  fun `a paused rest says Paused and then Rest`() {
    val stage = resting()
    assertLabel("Rest")

    stage.emit(rest.copy(paused = true))
    assertLabel("Paused")

    stage.emit(rest)
    assertLabel("Rest")
  }

  @Test
  @Config(qualifiers = REST_RU_PHONE)
  fun `a Russian paused rest says Paused and then Rest`() {
    val stage = resting()
    assertLabel("Отдых", RU_SKIP)

    stage.emit(rest.copy(paused = true))
    assertLabel("Пауза", RU_SKIP)

    stage.emit(rest)
    assertLabel("Отдых", RU_SKIP)
  }

  @Test
  fun `a screen reader hears the pause and the time`() =
    assertSpokenPause("Paused", "12 seconds remaining")

  @Test
  @Config(qualifiers = REST_RU_PHONE)
  fun `a Russian screen reader hears the pause and the time`() =
    assertSpokenPause("Пауза", "осталось 12 секунд")

  @Test
  fun `the pause leaves the clock and Skip as they are`() {
    val stage = resting()
    val running = bar.rest(EN_SKIP)
    assertTrue(running.any { it.text == "0:12" }, "setup: no 0:12 in $running")
    assertTrue(running.any { it.text.startsWith("Skip") }, "setup: no Skip in $running")

    stage.emit(rest.copy(paused = true))

    assertEquals(running, bar.rest(EN_SKIP), "text, place and color")
  }

  @Test
  fun `a label without room is dropped and the pause is still spoken`() =
    assertDroppedLabel(EN_SKIP, "Paused", "1 minute 15 seconds remaining")

  @Test
  @Config(qualifiers = REST_RU_PHONE)
  fun `a Russian label without room is dropped and the pause is still spoken`() =
    assertDroppedLabel(RU_SKIP, "Пауза", "осталось 1 минута 15 секунд")

  @Test
  fun `the label is Paused after leaving the screen`() {
    val stage = resting()
    stage.emit(rest.copy(paused = true))

    stage.leave()
    stage.openAgain(RUN_TOOLBAR_TAG)
    stage.pass(BAR_SETTLED_MS)

    assertLabel("Paused")
  }

  @Test
  fun `a paused rest restored after process death says Paused`() {
    val stage = RunControlsStage(compose, setsRecord(), initial = rest.copy(paused = true))
    stage.open()

    assertLabel("Paused")
  }

  @Test
  fun `the label matches the timer after quick pauses and resumes`() {
    val stage = resting()

    compose.runOnUiThread {
      stage.timer.pause()
      stage.timer.resume()
    }
    stage.pass(80)
    assertLabel("Rest")

    compose.runOnUiThread {
      stage.timer.pause()
      stage.timer.resume()
      stage.timer.pause()
    }
    stage.pass(80)
    assertLabel("Paused")
  }

  @Test
  fun `a pause and a resume from outside change the label on the open screen`() {
    val stage = resting()

    compose.runOnUiThread { stage.timer.pause() }
    stage.pass(80)
    assertLabel("Paused")

    compose.runOnUiThread { stage.timer.resume() }
    stage.pass(80)
    assertLabel("Rest")
  }

  @Test
  fun `Skip in a paused rest ends it once and the leaving bar stays Paused`() {
    val stage = resting()
    stage.emit(rest.copy(paused = true))

    val skip = compose.onNodeWithTag(REST_SKIP_BUTTON_TAG)
    skip.performClick()
    skip.performClick()

    assertLeavesPaused(stage)
    assertEquals(1, stage.timer.calls.count { it == "skipPhase" }, "calls: ${stage.timer.calls}")
  }

  @Test
  fun `the leaving bar stays Paused when the ended timer is not paused`() {
    val stage = resting()
    stage.emit(rest.copy(paused = true))

    val ended = rest.state.copy(phase = TimerPhase.Finished, phaseRemaining = Duration.ZERO)
    compose.runOnUiThread { stage.timer.emit(rest.copy(state = ended)) }

    assertLeavesPaused(stage)
  }

  @Test
  fun `the next rest after a skipped paused one says Rest`() {
    val stage = resting()
    stage.emit(rest.copy(paused = true))
    compose.onNodeWithTag(REST_SKIP_BUTTON_TAG).performClick()
    stage.pass(BAR_SETTLED_MS)
    assertFalse(bar.exists(), "setup: the bar did not leave")

    stage.emit(rest.copy(startedAtNanos = 2L))
    stage.pass(BAR_SETTLED_MS)

    assertLabel("Rest")
  }

  private fun assertSpokenPause(paused: String, time: String) {
    val stage = resting()
    val running = bar.spoken()
    assertTrue(running.contains(time), "setup: no '$time' in '$running'")
    assertFalse(running.contains(paused, ignoreCase = true), "a running rest: '$running'")

    stage.emit(rest.copy(paused = true))
    assertSpoken(paused, time)

    stage.emit(rest)
    assertEquals(running, bar.spoken(), "after the resume")
  }

  private fun assertDroppedLabel(skip: String, paused: String, time: String) {
    val timer = checkNotNull(sampleRestState().timer).copy(paused = true)
    compose.setContent {
      AppTheme {
        Surface { Box(Modifier.width(NO_ROOM_DP.dp)) { RestBar(timer, visible = true) } }
      }
    }
    compose.waitForIdle()

    assertEquals(emptyList(), bar.labels(skip), "labels beside the clock")
    assertSpoken(paused, time)
  }

  private fun assertSpoken(paused: String, time: String) {
    val spoken = bar.spoken()
    assertTrue(spoken.contains(paused, ignoreCase = true), "no '$paused' in '$spoken'")
    assertTrue(spoken.contains(time), "no '$time' in '$spoken'")
  }

  private fun assertLabel(expected: String, skip: String = EN_SKIP) =
    assertEquals(listOf(expected), bar.labels(skip), "the label of the rest bar")

  /** The shrinking bar may cut its label off, but it never shows another one. */
  private fun assertLeavesPaused(stage: RunControlsStage) {
    val seen = mutableListOf<List<String>>()
    var left = BAR_SETTLED_MS
    while (left > 0 && bar.exists()) {
      seen += bar.texts().map { it.text }.filter { it in LABELS }
      stage.pass(FRAME)
      left -= FRAME
    }
    assertFalse(bar.exists(), "the bar did not leave")
    assertTrue(seen.size > 2, "setup: the exit was not seen: $seen")
    assertEquals(setOf("Paused"), seen.flatten().toSet(), "labels of the leaving bar: $seen")
  }

  /** The run stands at the Sets block, and the bar of its rest has come in. */
  private fun resting(): RunControlsStage {
    val stage = RunControlsStage(compose, setsRecord())
    stage.open()
    stage.emit(rest)
    stage.pass(BAR_SETTLED_MS)
    assertTrue(bar.exists(), "setup: no rest bar")
    return stage
  }

  private fun setsRecord(): WorkoutRecord =
    RunVmFixtures.record(completedBlocks = setOf(RunVmFixtures.WARMUP))

  private companion object {
    const val EN_SKIP = "Skip rest"
    const val RU_SKIP = "Пропустить отдых"
    const val NO_ROOM_DP = 100
    const val FRAME = 16L

    /** Every caption the clock of a run can have. */
    val LABELS = setOf("Paused", "Rest", "Ready", "Done", "Work", "Get ready")

    val rest: TimerStatus =
      RunVmFixtures.status(
        RunVmFixtures.STRENGTH,
        TimerPhase.Rest,
        elapsed = 78.seconds,
        remaining = 12.seconds,
        restOnly = true,
        startedAtNanos = 1L,
      )
  }
}
