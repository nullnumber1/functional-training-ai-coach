package com.nullnumber1.aifit.core.timer

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.TimerSignal.CountdownBeep
import com.nullnumber1.aifit.core.timer.TimerSignal.Finished
import com.nullnumber1.aifit.core.timer.TimerSignal.PhaseChanged
import com.nullnumber1.aifit.core.timer.TimerSignal.ThreeSecondWarning
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource

class TimerEngineTest {

  private val clock = TestTimeSource()

  private fun spec(
    durationSec: Int? = null,
    timeCapSec: Int? = null,
    intervalSec: Int? = null,
    workSec: Int? = null,
    restSec: Int? = null,
    rounds: Int? = null,
  ) = TimerSpec(durationSec, timeCapSec, intervalSec, workSec, restSec, rounds)

  private fun engine(format: BlockFormat, spec: TimerSpec) = TimerEngine(format, spec, clock)

  private fun advance(seconds: Int) {
    clock += seconds.seconds
  }

  private fun advanceMillis(millis: Int) {
    clock += millis.milliseconds
  }

  /** [count] consecutive beeps of one phase, in schedule order. */
  private fun beeps(phase: TimerPhase, round: Int, count: Int): List<TimerSignal> =
    List(count) { CountdownBeep(phase, round) }

  private fun assertState(
    state: TimerState,
    phase: TimerPhase,
    remaining: Int? = null,
    phaseElapsed: Int? = null,
    totalElapsed: Int? = null,
    round: Int? = null,
    totalRounds: Int? = null,
    warning: Boolean? = null,
    finishReason: FinishReason? = null,
  ) {
    assertEquals(phase, state.phase)
    remaining?.let { assertEquals(it.seconds, state.phaseRemaining) }
    phaseElapsed?.let { assertEquals(it.seconds, state.phaseElapsed) }
    totalElapsed?.let { assertEquals(it.seconds, state.totalElapsed) }
    round?.let { assertEquals(it, state.round) }
    totalRounds?.let { assertEquals(it, state.totalRounds) }
    warning?.let { assertEquals(it, state.threeSecondWarning) }
    if (phase == TimerPhase.Finished) {
      assertNotNull(state.finishReason)
      finishReason?.let { assertEquals(it, state.finishReason) }
    } else {
      assertNull(state.finishReason)
    }
  }

  @Test
  fun `countdown precedes the main phase and warns three seconds before it ends`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))

    assertState(engine.state(), TimerPhase.Countdown, remaining = 10, round = 0, warning = false)
    advance(7)
    assertState(engine.state(), TimerPhase.Countdown, remaining = 3, warning = true)
    advance(3)
    assertState(engine.state(), TimerPhase.Work, remaining = 60, totalElapsed = 10, warning = false)
  }

  @Test
  fun `an uncapped for_time run counts up past an hour and finishes only by hand`() {
    val engine = engine(BlockFormat.ForTime, spec())

    advance(10 + 4_500)

    assertState(engine.state(), TimerPhase.Work, phaseElapsed = 4_500, totalElapsed = 4_510)
    assertTrue(engine.state().phaseRemaining.isInfinite())
    assertFalse(Finished(FinishReason.Manual) in engine.signals())
    assertEquals(Finished(FinishReason.Manual), engine.finish().last())
    assertEquals(TimerPhase.Finished, engine.state().phase)
  }

  @Test
  fun `amrap counts down to zero and then finishes`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))

    advance(40)
    assertState(engine.state(), TimerPhase.Work, remaining = 30, phaseElapsed = 30, round = 1)
    advance(30)
    val finished = engine.state()
    assertState(
      finished,
      TimerPhase.Finished,
      remaining = 0,
      phaseElapsed = 0,
      totalElapsed = 70,
      finishReason = FinishReason.Completed,
    )
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 5) +
        listOf(Finished(FinishReason.Completed)),
      engine.signals(),
    )
  }

  @Test
  fun `emom moves through intervals and reports their number`() {
    val engine = engine(BlockFormat.Emom, spec(intervalSec = 60, rounds = 3))

    advance(67)
    assertState(
      engine.state(),
      TimerPhase.Work,
      remaining = 3,
      round = 1,
      totalRounds = 3,
      warning = true,
    )
    advance(3)
    assertState(engine.state(), TimerPhase.Work, phaseElapsed = 0, round = 2)
    advance(120)
    assertState(
      engine.state(),
      TimerPhase.Finished,
      totalElapsed = 190,
      round = 3,
      finishReason = FinishReason.Completed,
    )
  }

  @Test
  fun `for_time counts up to the cap and emits the time cap signal`() {
    val engine = engine(BlockFormat.ForTime, spec(timeCapSec = 30))

    advance(25)
    assertState(engine.state(), TimerPhase.Work, remaining = 15, phaseElapsed = 15)
    advance(15)
    assertState(
      engine.state(),
      TimerPhase.Finished,
      totalElapsed = 40,
      finishReason = FinishReason.TimeCap,
    )
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 5) +
        listOf(Finished(FinishReason.TimeCap)),
      engine.signals(),
    )
  }

  @Test
  fun `phases of two and three seconds have no warning in state or signals`() {
    for (length in listOf(2, 3)) {
      val engine = engine(BlockFormat.Emom, spec(intervalSec = length, rounds = 1))

      advance(10)
      assertState(
        engine.state(),
        TimerPhase.Work,
        remaining = length,
        phaseElapsed = 0,
        totalElapsed = 10,
        warning = false,
      )
      advance(1)
      assertState(
        engine.state(),
        TimerPhase.Work,
        remaining = length - 1,
        phaseElapsed = 1,
        warning = false,
      )
      advance(length - 1)
      assertState(
        engine.state(),
        TimerPhase.Finished,
        totalElapsed = 10 + length,
        finishReason = FinishReason.Completed,
      )
      assertEquals(
        beeps(TimerPhase.Countdown, 0, 2) +
          listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)) +
          beeps(TimerPhase.Countdown, 0, 5) +
          listOf(PhaseChanged(TimerPhase.Work, 1)) +
          beeps(TimerPhase.Work, 1, if (length == 2) 3 else 5) +
          listOf(Finished(FinishReason.Completed)),
        engine.signals(),
      )
    }
  }

  @Test
  fun `four second phase warns only in its last three seconds`() {
    val engine = engine(BlockFormat.Emom, spec(intervalSec = 4, rounds = 1))

    advance(10)
    assertState(
      engine.state(),
      TimerPhase.Work,
      remaining = 4,
      phaseElapsed = 0,
      totalElapsed = 10,
      warning = false,
    )
    advance(1)
    assertState(
      engine.state(),
      TimerPhase.Work,
      remaining = 3,
      phaseElapsed = 1,
      warning = true,
    )
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 1), ThreeSecondWarning(TimerPhase.Work, 1)),
      engine.signals(),
    )
    advance(3)
    assertState(
      engine.state(),
      TimerPhase.Finished,
      totalElapsed = 14,
      finishReason = FinishReason.Completed,
    )
    assertEquals(
      beeps(TimerPhase.Work, 1, 5) + listOf(Finished(FinishReason.Completed)),
      engine.signals(),
    )
  }

  @Test
  fun `manual finish freezes for_time and survives a restore`() {
    val start = clock.markNow()
    val timer = spec(timeCapSec = 60)
    val engine = TimerEngine(BlockFormat.ForTime, timer, clock, start)

    advance(15)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 1), Finished(FinishReason.Manual)),
      engine.finish(),
    )
    advance(100)
    assertState(
      engine.state(),
      TimerPhase.Finished,
      totalElapsed = 15,
      finishReason = FinishReason.Manual,
    )
    assertEquals(emptyList(), engine.signals())
    assertEquals(emptyList(), engine.finish())

    val restored = TimerEngine(BlockFormat.ForTime, timer, clock, start, engine.progress)
    advance(100)
    assertState(
      restored.state(),
      TimerPhase.Finished,
      totalElapsed = 15,
      finishReason = FinishReason.Manual,
    )
    assertEquals(emptyList(), restored.signals())
  }

  @Test
  fun `finish reason survives restoration for manual finish and time cap`() {
    val timer = spec(timeCapSec = 30)

    val manualStart = clock.markNow()
    val manual = TimerEngine(BlockFormat.ForTime, timer, clock, manualStart)
    advance(15)
    manual.finish()
    val restoredManual =
      TimerEngine(BlockFormat.ForTime, timer, clock, manualStart, manual.progress)
    assertState(
      restoredManual.state(),
      TimerPhase.Finished,
      totalElapsed = 15,
      finishReason = FinishReason.Manual,
    )

    val capStart = clock.markNow()
    val capped = TimerEngine(BlockFormat.ForTime, timer, clock, capStart)
    advance(40)
    capped.signals()
    val restoredCapped = TimerEngine(BlockFormat.ForTime, timer, clock, capStart, capped.progress)
    assertState(
      restoredCapped.state(),
      TimerPhase.Finished,
      totalElapsed = 40,
      finishReason = FinishReason.TimeCap,
    )
    assertEquals(emptyList(), restoredCapped.signals())
  }

  @Test
  fun `manual finish at an already signalled position is still reported once`() {
    val paused = engine(BlockFormat.ForTime, spec(timeCapSec = 60))
    advance(20)
    paused.pause()
    advance(5)
    paused.signals()
    assertEquals(listOf(Finished(FinishReason.Manual)), paused.finish())
    assertEquals(emptyList(), paused.signals())

    val sameMark = engine(BlockFormat.ForTime, spec(timeCapSec = 60))
    advance(20)
    val mark = clock.markNow()
    sameMark.signals(mark)
    assertEquals(listOf(Finished(FinishReason.Manual)), sameMark.finish(mark))
    advance(100)
    assertEquals(emptyList(), sameMark.signals())
  }

  @Test
  fun `skipping the for_time work phase is a manual finish, not the time cap`() {
    val engine = engine(BlockFormat.ForTime, spec(timeCapSec = 60))
    advance(10)
    engine.signals()
    advance(10)

    assertEquals(listOf(Finished(FinishReason.Manual)), engine.skipPhase())
    advance(100)
    assertState(
      engine.state(),
      TimerPhase.Finished,
      totalElapsed = 20,
      finishReason = FinishReason.Manual,
    )
    assertEquals(emptyList(), engine.signals())
  }

  @Test
  fun `intervals alternate work and rest with no rest after the last round`() {
    val engine = engine(BlockFormat.Intervals, spec(workSec = 20, restSec = 10, rounds = 3))

    advance(10)
    assertState(engine.state(), TimerPhase.Work, round = 1)
    advance(20)
    assertState(engine.state(), TimerPhase.Rest, remaining = 10, round = 1)
    advance(10)
    assertState(engine.state(), TimerPhase.Work, round = 2)
    advance(30)
    assertState(engine.state(), TimerPhase.Work, remaining = 20, round = 3, totalRounds = 3)
    advance(19)
    assertState(engine.state(), TimerPhase.Work, remaining = 1, round = 3)
    advance(1)
    assertState(
      engine.state(),
      TimerPhase.Finished,
      totalElapsed = 90,
      finishReason = FinishReason.Completed,
    )
    assertFalse(PhaseChanged(TimerPhase.Rest, 3) in engine.signals())
  }

  @Test
  fun `tabata follows the same alternating schedule as intervals`() {
    val workRest = spec(workSec = 20, restSec = 10, rounds = 2)
    val tabata = engine(BlockFormat.Tabata, workRest)
    val intervals = engine(BlockFormat.Intervals, workRest)

    repeat(6) {
      advance(10)
      assertEquals(intervals.state(), tabata.state())
    }
    assertState(
      tabata.state(),
      TimerPhase.Finished,
      totalElapsed = 60,
      finishReason = FinishReason.Completed,
    )
  }

  @Test
  fun `zero rest leaves out the rest phase and its signals`() {
    val engine = engine(BlockFormat.Intervals, spec(workSec = 20, restSec = 0, rounds = 2))

    advance(30)
    assertState(engine.state(), TimerPhase.Work, remaining = 20, round = 2)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 2)),
      engine.signals(),
    )
  }

  @Test
  fun `rest between sets counts down at once`() {
    val rest = TimerEngine.forRest(45, clock)

    assertState(rest.state(), TimerPhase.Rest, remaining = 45, round = 1, totalRounds = 1)
    advance(45)
    assertState(
      rest.state(),
      TimerPhase.Finished,
      totalElapsed = 45,
      finishReason = FinishReason.Completed,
    )
    assertEquals(
      beeps(TimerPhase.Rest, 1, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Rest, 1)) +
        beeps(TimerPhase.Rest, 1, 5) +
        listOf(Finished(FinishReason.Completed)),
      rest.signals(),
    )
  }

  @Test
  fun `pause freezes mid phase and resume continues from the same position`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))

    advance(12)
    engine.pause()
    assertTrue(engine.isPaused)
    advance(60)
    assertState(engine.state(), TimerPhase.Work, remaining = 58, totalElapsed = 12)
    engine.resume()
    advance(3)
    assertState(engine.state(), TimerPhase.Work, remaining = 55, totalElapsed = 15)
  }

  @Test
  fun `incremental signals across a pause are neither lost nor repeated`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))

    advance(5)
    assertEquals(listOf(CountdownBeep(TimerPhase.Countdown, 0)), engine.signals())
    advance(7)
    engine.pause()
    advance(28)
    assertEquals(
      listOf(CountdownBeep(TimerPhase.Countdown, 0), ThreeSecondWarning(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 1)),
      engine.signals(),
    )
    advance(30)
    assertEquals(emptyList(), engine.signals())
    engine.resume()
    advance(2)
    assertEquals(emptyList(), engine.signals())
    advance(55)
    assertEquals(
      beeps(TimerPhase.Work, 1, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 4),
      engine.signals(),
    )
  }

  @Test
  fun `state and signals are restored from the start mark and persisted progress`() {
    val start = clock.markNow()
    val timer = spec(intervalSec = 30, rounds = 3)
    val original = TimerEngine(BlockFormat.Emom, timer, clock, start)

    advance(27)
    original.signals()
    original.pause()
    advance(100)
    val whilePaused = TimerEngine(BlockFormat.Emom, timer, clock, start, original.progress)
    assertEquals(original.state(), whilePaused.state())
    assertTrue(whilePaused.isPaused)

    original.resume()
    val restored = TimerEngine(BlockFormat.Emom, timer, clock, start, original.progress)
    repeat(2) {
      advance(5)
      assertEquals(original.state(), restored.state())
    }
    assertEquals(
      beeps(TimerPhase.Work, 1, 2) + listOf(ThreeSecondWarning(TimerPhase.Work, 1)),
      restored.signals(),
    )
  }

  @Test
  fun `signals between distant ticks include every missed event exactly once`() {
    val workRest = spec(workSec = 20, restSec = 10, rounds = 2)
    val rare = engine(BlockFormat.Intervals, workRest)
    val frequent = engine(BlockFormat.Intervals, workRest)
    val everySecond = mutableListOf<TimerSignal>()

    repeat(70) {
      advance(1)
      everySecond += frequent.signals()
    }
    val expected =
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 5) +
        listOf(PhaseChanged(TimerPhase.Rest, 1)) +
        beeps(TimerPhase.Rest, 1, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Rest, 1)) +
        beeps(TimerPhase.Rest, 1, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 2)) +
        beeps(TimerPhase.Work, 2, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Work, 2)) +
        beeps(TimerPhase.Work, 2, 5) +
        listOf(Finished(FinishReason.Completed))
    assertEquals(expected, rare.signals())
    assertEquals(expected, everySecond)
    assertEquals(expected, rare.signalsBetween(Duration.ZERO, 70.seconds))
    assertEquals(
      listOf(ThreeSecondWarning(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 5) +
        listOf(PhaseChanged(TimerPhase.Rest, 1)),
      rare.signalsBetween(26.seconds, 30.seconds),
    )
  }

  @Test
  fun `skipping a phase jumps forward without warnings of the skipped part`() {
    val start = clock.markNow()
    val workRest = spec(workSec = 20, restSec = 10, rounds = 2)
    val engine = TimerEngine(BlockFormat.Intervals, workRest, clock, start)

    advance(15)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(ThreeSecondWarning(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(PhaseChanged(TimerPhase.Work, 1), PhaseChanged(TimerPhase.Rest, 1)),
      engine.skipPhase(),
    )
    assertState(engine.state(), TimerPhase.Rest, remaining = 10, round = 1)
    assertEquals(emptyList(), engine.signals())

    val restored = TimerEngine(BlockFormat.Intervals, workRest, clock, start, engine.progress)
    assertEquals(engine.state(), restored.state())

    assertEquals(listOf(PhaseChanged(TimerPhase.Work, 2)), engine.skipPhase())
    assertEquals(listOf(Finished(FinishReason.Completed)), engine.skipPhase())
    assertState(
      engine.state(),
      TimerPhase.Finished,
      totalElapsed = 60,
      finishReason = FinishReason.Completed,
    )
  }

  @Test
  fun `a sixty second phase beeps at five four then twice per second in its last three seconds`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    // Work spans 10..70, so the end-relative offsets are 55, 56, 57.5, 58, 58.5, 59 and 59.5.
    fun window(from: Duration, to: Duration) = engine.signalsBetween(from, to)
    val beep = CountdownBeep(TimerPhase.Work, 1)
    val warning = ThreeSecondWarning(TimerPhase.Work, 1)

    assertEquals(listOf(beep), window(64.seconds, 65.seconds))
    assertEquals(listOf(beep), window(65.seconds, 66.seconds))
    assertEquals(listOf(warning), window(66.seconds, 67.seconds))
    assertEquals(listOf(beep), window(67.seconds, 67_500.milliseconds))
    assertEquals(listOf(beep), window(67_500.milliseconds, 68.seconds))
    assertEquals(listOf(beep), window(68.seconds, 68_500.milliseconds))
    assertEquals(listOf(beep), window(68_500.milliseconds, 69.seconds))
    assertEquals(listOf(beep), window(69.seconds, 69_500.milliseconds))
  }

  @Test
  fun `a four second phase beeps only for offsets shorter than its length`() {
    val engine = engine(BlockFormat.Emom, spec(intervalSec = 4, rounds = 1))

    // Nothing is scheduled between the last countdown beep and the work phase at 4 s before its
    // end.
    assertEquals(
      listOf(PhaseChanged(TimerPhase.Work, 1)),
      engine.signalsBetween(9500.milliseconds, 10.seconds),
    )
    assertEquals(
      listOf(ThreeSecondWarning(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 5) +
        listOf(Finished(FinishReason.Completed)),
      engine.signalsBetween(10.seconds, 14.seconds),
    )
  }

  @Test
  fun `a two second phase has three beeps and no warning`() {
    val engine = engine(BlockFormat.Emom, spec(intervalSec = 2, rounds = 1))

    assertEquals(
      listOf(PhaseChanged(TimerPhase.Work, 1)),
      engine.signalsBetween(9500.milliseconds, 10.seconds),
    )
    assertEquals(
      beeps(TimerPhase.Work, 1, 3) + listOf(Finished(FinishReason.Completed)),
      engine.signalsBetween(10.seconds, 12.seconds),
    )
  }

  @Test
  fun `pausing between countdown beeps neither loses nor repeats them`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    val beep = CountdownBeep(TimerPhase.Work, 1)

    advance(65)
    engine.signals()
    engine.pause()
    advance(60)
    assertEquals(emptyList(), engine.signals())
    engine.resume()
    advance(1)
    assertEquals(listOf(beep), engine.signals())
    advance(1)
    assertEquals(listOf(ThreeSecondWarning(TimerPhase.Work, 1)), engine.signals())
    advanceMillis(500)
    assertEquals(listOf(beep), engine.signals())
    advanceMillis(500)
    assertEquals(listOf(beep), engine.signals())
    assertEquals(emptyList(), engine.signals())
  }

  @Test
  fun `untimed formats are rejected with an explicit check`() {
    assertFalse(TimerEngine.supports(BlockFormat.Sets))
    assertFalse(TimerEngine.supports(BlockFormat.Flow))
    assertTrue(TimerEngine.supports(BlockFormat.Tabata))
    assertFailsWith<IllegalArgumentException> { engine(BlockFormat.Flow, spec()) }
    assertFailsWith<IllegalArgumentException> { engine(BlockFormat.Emom, spec(intervalSec = 60)) }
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
  fun `finish one tick before the end reports pending events and the manual finish`() {
    val engine = engine(BlockFormat.Amrap, spec(durationSec = 60))
    advance(69)

    val signals = engine.finish()

    assertEquals(Finished(FinishReason.Manual), signals.last())
    // The events pending at 69 s are reported by the same call, not lost.
    assertTrue(ThreeSecondWarning(TimerPhase.Work, 1) in signals)
    assertEquals(emptyList(), engine.signals())
    assertEquals(emptyList(), engine.finish())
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
  fun `total rounds is the highest round of the schedule`() {
    val emom = engine(BlockFormat.Emom, spec(intervalSec = 30, rounds = 3))
    assertEquals(3, emom.state().totalRounds)

    advance(100)
    assertState(
      emom.state(),
      TimerPhase.Finished,
      totalElapsed = 100,
      round = 3,
      totalRounds = 3,
    )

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
