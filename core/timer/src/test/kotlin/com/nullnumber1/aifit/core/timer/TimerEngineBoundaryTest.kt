package com.nullnumber1.aifit.core.timer

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.TimerSignal.CountdownBeep
import com.nullnumber1.aifit.core.timer.TimerSignal.Finished
import com.nullnumber1.aifit.core.timer.TimerSignal.PhaseChanged
import com.nullnumber1.aifit.core.timer.TimerSignal.ThreeSecondWarning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

/** Boundaries of the run end, the signal window and the schedule itself. */
class TimerEngineBoundaryTest {

  private val clock = TestTimeSource()

  private fun spec(
    durationSec: Int? = null,
    timeCapSec: Int? = null,
    intervalSec: Int? = null,
    rounds: Int? = null,
  ) = TimerSpec(durationSec, timeCapSec, intervalSec, null, null, rounds)

  private fun engine(format: BlockFormat, spec: TimerSpec) = TimerEngine(format, spec, clock)

  private fun advance(seconds: Int) {
    clock += seconds.seconds
  }

  @Test
  fun `finish exactly at the end reports the scheduled end without a manual finish`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    advance(70)

    val signals = engine.finish()

    assertTrue(signals.isNotEmpty())
    assertEquals(Finished(FinishReason.Completed), signals.last())
    assertFalse(Finished(FinishReason.Manual) in signals)
    assertEquals(emptyList(), engine.finish())
  }

  @Test
  fun `finish one nanosecond before the end reports pending events and the manual finish`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    clock += 70.seconds - 1.nanoseconds

    val signals = engine.finish()

    assertEquals(Finished(FinishReason.Manual), signals.last())
    // The events pending just before the end are reported by the same call, not lost.
    assertTrue(ThreeSecondWarning(TimerPhase.Work, 1) in signals)
    assertEquals(emptyList(), engine.signals())
    assertEquals(emptyList(), engine.finish())
  }

  @Test
  fun `signals returns the scheduled event of its window`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    advance(5)

    assertEquals(listOf(CountdownBeep(TimerPhase.Countdown, 0)), engine.signals())
  }

  @Test
  fun `signals at one instant reports events once and then nothing`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    advance(5)
    val mark = clock.markNow()

    assertEquals(listOf(CountdownBeep(TimerPhase.Countdown, 0)), engine.signals(mark))
    assertEquals(emptyList(), engine.signals(mark))
  }

  @Test
  fun `signals with a mark behind the cursor neither reports nor rewinds`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    advance(5)
    val atFive = clock.markNow()
    assertEquals(listOf(CountdownBeep(TimerPhase.Countdown, 0)), engine.signals(atFive))
    advance(1)
    assertEquals(listOf(CountdownBeep(TimerPhase.Countdown, 0)), engine.signals())

    // The old mark is behind the cursor: nothing is reported and the cursor stays at 6 s.
    assertEquals(emptyList(), engine.signals(atFive))
    advance(1)
    assertEquals(listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)), engine.signals())
  }

  @Test
  fun `signals between keeps the start out and the end in`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))

    // A beep at 6 s is the start of the window, a warning at 7 s is its end.
    assertEquals(
      listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)),
      engine.signalsBetween(6.seconds, 7.seconds),
    )
    // A beep at 7.5 s is the end of the next window; the warning at 7 s is its start.
    assertEquals(
      listOf(CountdownBeep(TimerPhase.Countdown, 0)),
      engine.signalsBetween(7.seconds, 7500.milliseconds),
    )
  }

  @Test
  fun `a manual finish is reported only inside its window`() {
    val engine = engine(BlockFormat.ForTime, spec(timeCapSec = 60))
    advance(15)
    engine.finish()

    assertEquals(
      listOf(Finished(FinishReason.Manual)),
      engine.signalsBetween(14.seconds, 15.seconds),
    )
    assertEquals(emptyList(), engine.signalsBetween(15.seconds, 16.seconds))
  }

  @Test
  fun `a manual finish hides the scheduled event at the same position`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    advance(10)
    engine.finish()

    // PhaseChanged(Work, 1) is scheduled exactly where the manual finish happened.
    assertEquals(
      listOf(Finished(FinishReason.Manual)),
      engine.signalsBetween(9500.milliseconds, 10.seconds),
    )
  }

  @Test
  fun `total rounds is the highest round of the schedule`() {
    val emom = engine(BlockFormat.Emom, spec(intervalSec = 30, rounds = 3))
    assertEquals(3, emom.state().totalRounds)

    advance(100)
    val finished = emom.state()
    assertEquals(TimerPhase.Finished, finished.phase)
    assertEquals(100.seconds, finished.totalElapsed)
    assertEquals(3, finished.round)
    assertEquals(3, finished.totalRounds)

    assertEquals(1, TimerEngine.forRest(45, clock).state().totalRounds)
  }

  @Test
  fun `nothing is scheduled before the run and the first phase change is reported once`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))

    assertEquals(emptyList(), engine.signalsBetween((-1).nanoseconds, Duration.ZERO))
    assertEquals(
      listOf(PhaseChanged(TimerPhase.Work, 1)),
      engine.signalsBetween(9500.milliseconds, 10.seconds),
    )
  }
}
