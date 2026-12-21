package com.nullnumber1.aifit.core.timer.active

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerSignal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ActiveTimerTest {
  private companion object {
    const val NANOS_PER_SECOND = 1_000_000_000L
  }

  private var now = 0L
  private val source = ElapsedTimeSource { now }

  private fun advance(seconds: Int) {
    now += seconds * 1_000_000_000L
  }

  private fun spec(
    durationSec: Int? = null,
    timeCapSec: Int? = null,
    workSec: Int? = null,
    restSec: Int? = null,
    rounds: Int? = null,
  ) = TimerSpec(durationSec, timeCapSec, null, workSec, restSec, rounds)

  private fun amrap(seconds: Int = 60) =
    ActiveTimer.startBlock("workout", 3, BlockFormat.Amrap, spec(durationSec = seconds), source)

  private fun intervals() =
    ActiveTimer.startBlock(
      "workout",
      1,
      BlockFormat.Intervals,
      spec(workSec = 20, restSec = 10, rounds = 2),
      source,
    )

  private fun warn(phase: TimerPhase, round: Int) = TimerSignal.ThreeSecondWarning(phase, round)

  private fun beep(phase: TimerPhase, round: Int) = TimerSignal.CountdownBeep(phase, round)

  private fun beeps(phase: TimerPhase, round: Int, count: Int) = List(count) { beep(phase, round) }

  private fun changed(phase: TimerPhase, round: Int) = TimerSignal.PhaseChanged(phase, round)

  private fun ended(reason: FinishReason) = TimerSignal.Finished(reason)

  private fun restore(snapshot: TimerSnapshot) = ActiveTimer.restore(snapshot, source)

  @Test
  fun `running timer restores from start time and keeps counting after process death`() {
    val timer = intervals()
    advance(25)
    val snapshot = timer.snapshot()
    assertEquals("workout", snapshot.workoutId)
    assertEquals(1, snapshot.blockIndex)
    assertEquals(BlockFormat.Intervals, snapshot.format)
    assertEquals(false, snapshot.restOnly)
    assertEquals(null, snapshot.pausedAtNanos)
    assertEquals(null, snapshot.finishedAtNanos)

    advance(100)
    val restored = ActiveTimer.restore(snapshot, source)
    assertEquals(timer.state(), restored.state())
    assertEquals(snapshot, restored.snapshot())

    advance(20)
    assertEquals(timer.state(), restored.state())
    assertEquals(timer.signals(), restored.signals())
  }

  @Test
  fun `paused timer restores frozen state and resumes without a jump`() {
    val timer = amrap()
    advance(12)
    timer.pause()
    val frozen = timer.state()
    val snapshot = timer.snapshot()
    assertEquals(12_000_000_000L, snapshot.pausedAtNanos)

    advance(3600)
    val restored = ActiveTimer.restore(snapshot, source)
    assertTrue(restored.isPaused)
    assertEquals(frozen, restored.state())
    assertEquals(snapshot, restored.snapshot())
    assertEquals(emptyList<TimerSignal>(), restored.signals())

    timer.resume()
    restored.resume()
    repeat(3) {
      advance(1)
      assertEquals(timer.state(), restored.state())
    }
    assertEquals(timer.snapshot(), restored.snapshot())
    assertEquals(timer.signals(), restored.signals())
  }

  @Test
  fun `phase skipped while running survives a restore`() {
    val timer = intervals()
    advance(15)
    timer.skipPhase()
    val snapshot = timer.snapshot()
    assertTrue(snapshot.skippedNanos > 0L)

    advance(100)
    val restored = ActiveTimer.restore(snapshot, source)
    assertEquals(timer.state(), restored.state())
    assertEquals(snapshot, restored.snapshot())
    advance(10)
    assertEquals(timer.state(), restored.state())
  }

  @Test
  fun `phase skipped while paused survives a restore and a later resume`() {
    val timer = intervals()
    advance(5)
    timer.pause()
    advance(10)
    timer.skipPhase()
    val snapshot = timer.snapshot()
    assertEquals(0L, snapshot.skippedNanos)
    assertEquals(10_000_000_000L, snapshot.pausedAtNanos)

    advance(100)
    val restored = ActiveTimer.restore(snapshot, source)
    assertEquals(timer.state(), restored.state())
    assertEquals(snapshot, restored.snapshot())

    timer.resume()
    restored.resume()
    advance(5)
    assertEquals(timer.state(), restored.state())
    assertEquals(timer.snapshot(), restored.snapshot())
    assertEquals(emptyList<TimerSignal>(), timer.signals())
    assertEquals(emptyList<TimerSignal>(), restored.signals())
  }

  @Test
  fun `resuming before the effective pause instant counts the forward jump as skipped`() {
    val timer =
      ActiveTimer.startBlock("workout", 4, BlockFormat.Amrap, spec(durationSec = 300), source)
    advance(5)
    timer.pause()
    timer.skipPhase()
    assertEquals(10_000_000_000L, timer.snapshot().pausedAtNanos)

    timer.resume()
    val snapshot = timer.snapshot()
    assertEquals(0L, snapshot.pausedTotalNanos)
    assertEquals(5_000_000_000L, snapshot.skippedNanos)
    assertEquals(null, snapshot.pausedAtNanos)

    val restored = ActiveTimer.restore(snapshot, source)
    assertEquals(timer.state(), restored.state())
    assertEquals(snapshot, restored.snapshot())
    assertEquals(emptyList<TimerSignal>(), timer.signals())
    assertEquals(emptyList<TimerSignal>(), restored.signals())
    advance(5)
    assertEquals(timer.state(), restored.state())
  }

  @Test
  fun `manual finish is replayed once at its own instant`() {
    val timer =
      ActiveTimer.startBlock("workout", 0, BlockFormat.ForTime, spec(timeCapSec = 60), source)
    advance(15)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(warn(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(changed(TimerPhase.Work, 1), ended(FinishReason.Manual)),
      timer.finish(),
    )
    val snapshot = timer.snapshot()
    assertEquals(15_000_000_000L, snapshot.finishedAtNanos)

    advance(100)
    val restored = ActiveTimer.restore(snapshot, source)
    assertEquals(timer.state(), restored.state())
    assertEquals(snapshot, restored.snapshot())
    assertEquals(emptyList<TimerSignal>(), restored.signals())
    assertEquals(emptyList<TimerSignal>(), restored.finish())
  }

  @Test
  fun `rest between sets survives a pause and a restore`() {
    val timer = ActiveTimer.startRest("workout", 2, 45, source)
    val start = timer.snapshot()
    assertTrue(start.restOnly)
    assertEquals(BlockFormat.Sets, start.format)
    assertEquals(45, start.spec.durationSec)

    advance(20)
    timer.pause()
    advance(100)
    val snapshot = timer.snapshot()
    val restored = ActiveTimer.restore(snapshot, source)
    assertTrue(restored.isPaused)
    assertEquals(timer.state(), restored.state())
    assertEquals(snapshot, restored.snapshot())

    timer.resume()
    restored.resume()
    advance(5)
    assertEquals(timer.state(), restored.state())
    assertEquals(timer.snapshot(), restored.snapshot())
  }

  @Test
  fun `snapshot round trips through json`() {
    val timer = intervals()
    advance(15)
    timer.pause()
    advance(100)
    timer.resume()
    advance(5)
    timer.skipPhase()
    val snapshot = timer.snapshot()

    val encoded = Json.encodeToString(TimerSnapshot.serializer(), snapshot)
    assertEquals(snapshot, Json.decodeFromString(TimerSnapshot.serializer(), encoded))
  }

  @Test
  fun `signals are consumed once across polls, pause, resume and restore`() {
    val timer = amrap()
    advance(6)
    assertEquals(beeps(TimerPhase.Countdown, 0, 2), timer.signals())
    advance(2)
    // The pause flushes the warning and the remaining beeps instead of losing them.
    assertEquals(
      listOf(warn(TimerPhase.Countdown, 0)) + beeps(TimerPhase.Countdown, 0, 2),
      timer.pause(),
    )
    assertEquals(emptyList<TimerSignal>(), timer.signals())
    val frozen = timer.state()

    advance(52)
    assertEquals(emptyList<TimerSignal>(), timer.signals())
    val snapshot = timer.snapshot()
    val restored = ActiveTimer.restore(snapshot, source)
    assertEquals(frozen, restored.state())
    assertEquals(emptyList<TimerSignal>(), restored.signals())

    timer.resume()
    restored.resume()
    assertEquals(emptyList<TimerSignal>(), timer.signals())
    assertEquals(emptyList<TimerSignal>(), restored.signals())
    advance(2)
    val phaseChanged = beeps(TimerPhase.Countdown, 0, 3) + listOf(changed(TimerPhase.Work, 1))
    assertEquals(phaseChanged, timer.signals())
    assertEquals(emptyList<TimerSignal>(), timer.signals())
    assertEquals(phaseChanged, restored.signals())
    assertEquals(emptyList<TimerSignal>(), restored.signals())
  }

  @Test
  fun `skip and finish deliver their events once including after restore`() {
    val timer = intervals()
    advance(15)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(warn(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(changed(TimerPhase.Work, 1)),
      timer.signals(),
    )
    assertEquals(listOf(changed(TimerPhase.Rest, 1)), timer.skipPhase())
    assertEquals(emptyList<TimerSignal>(), timer.signals())
    assertEquals(listOf(ended(FinishReason.Manual)), timer.finish())
    assertEquals(emptyList<TimerSignal>(), timer.signals())

    val snapshot = timer.snapshot()
    advance(100)
    val restored = ActiveTimer.restore(snapshot, source)
    assertEquals(emptyList<TimerSignal>(), restored.signals())
    assertEquals(emptyList<TimerSignal>(), restored.finish())
    assertEquals(TimerPhase.Finished, restored.state().phase)
  }

  @Test
  fun `restored running run reports missed events exactly once`() {
    advance(5)
    val snapshot = amrap().snapshot()
    advance(100)
    val restored = ActiveTimer.restore(snapshot, source)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(warn(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 5) +
        listOf(changed(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 2) +
        listOf(warn(TimerPhase.Work, 1)) +
        beeps(TimerPhase.Work, 1, 5) +
        listOf(ended(FinishReason.Completed)),
      restored.signals(),
    )
    assertEquals(emptyList<TimerSignal>(), restored.signals())
  }

  @Test
  fun `finish after restore reports pending events and Finished Manual once`() {
    val timer =
      ActiveTimer.startBlock("workout", 0, BlockFormat.ForTime, spec(timeCapSec = 60), source)
    advance(8)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(warn(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 2),
      timer.signals(),
    )
    val snapshot = timer.snapshot()

    advance(7)
    val restored = restore(snapshot)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 3) +
        listOf(changed(TimerPhase.Work, 1), ended(FinishReason.Manual)),
      restored.finish(),
    )
    assertEquals(emptyList<TimerSignal>(), restored.finish())
    assertEquals(emptyList<TimerSignal>(), restored.signals())
    assertEquals(FinishReason.Manual, restored.state().finishReason)

    advance(100)
    val again = restore(restored.snapshot())
    assertEquals(emptyList<TimerSignal>(), again.signals())
    assertEquals(emptyList<TimerSignal>(), again.finish())
    assertEquals(restored.state(), again.state())
  }

  @Test
  fun `restore after partial signalling neither repeats nor loses events`() {
    val timer = amrap()
    advance(8)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(warn(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 2),
      timer.signals(),
    )
    val snapshot = timer.snapshot()
    assertEquals(8_000_000_000L, snapshot.signalledUntilNanos)

    // Process dies; the Work phase starts before the service comes back.
    advance(10)
    val restored = restore(snapshot)
    val pending = beeps(TimerPhase.Countdown, 0, 3) + listOf(changed(TimerPhase.Work, 1))
    assertEquals(pending, restored.signals())
    assertEquals(emptyList<TimerSignal>(), restored.signals())
    assertEquals(pending, timer.signals())
  }

  @Test
  fun `pause and resume do not repeat a delivered warning`() {
    val timer = amrap()
    advance(8)
    assertEquals(
      beeps(TimerPhase.Countdown, 0, 2) +
        listOf(warn(TimerPhase.Countdown, 0)) +
        beeps(TimerPhase.Countdown, 0, 2),
      timer.signals(),
    )
    advance(1)
    assertEquals(beeps(TimerPhase.Countdown, 0, 2), timer.pause())
    // Far past every scheduled event on the clock, but the timeline is frozen at 9 s.
    advance(600)
    assertEquals(emptyList<TimerSignal>(), timer.signals(source.markNow()))
    assertEquals(TimerPhase.Countdown, timer.state().phase)

    timer.resume()
    assertEquals(emptyList<TimerSignal>(), timer.signals())
    advance(1)
    assertEquals(
      listOf(beep(TimerPhase.Countdown, 0), changed(TimerPhase.Work, 1)),
      timer.signals(),
    )
  }

  @Test
  fun `finish while paused survives a restore with both instants`() {
    val timer = amrap()
    advance(20)
    timer.signals()
    timer.pause()
    advance(30)
    assertEquals(listOf(ended(FinishReason.Manual)), timer.finish())
    val snapshot = timer.snapshot()
    assertEquals(20_000_000_000L, snapshot.pausedAtNanos)
    assertEquals(20_000_000_000L, snapshot.finishedAtNanos)

    advance(100)
    val restored = restore(snapshot)
    assertEquals(timer.state(), restored.state())
    assertEquals(snapshot, restored.snapshot())
    assertEquals(emptyList<TimerSignal>(), restored.finish())
    assertEquals(emptyList<TimerSignal>(), restored.signals())
  }

  @Test
  fun `restore rejects an inconsistent snapshot`() {
    advance(10)
    val snapshot = amrap().snapshot()
    advance(20)
    assertFailsWith<IllegalArgumentException> { restore(snapshot.copy(pausedTotalNanos = -1)) }
    assertFailsWith<IllegalArgumentException> { restore(snapshot.copy(skippedNanos = -1)) }
    assertFailsWith<IllegalArgumentException> { restore(snapshot.copy(signalledUntilNanos = -1)) }
    assertFailsWith<IllegalArgumentException> { restore(snapshot.copy(restOnly = true)) }
    assertFailsWith<IllegalArgumentException> { restore(snapshot.copy(blockIndex = -1)) }
  }

  @Test
  fun `restore rejects clock fields that contradict each other or the clock`() {
    advance(10)
    val snapshot = amrap().snapshot()
    advance(20)
    val start = snapshot.startedAtNanos
    val second = 1_000_000_000L
    val cases =
      listOf(
        // Another boot: the run would have started in the future.
        snapshot.copy(startedAtNanos = now + second),
        snapshot.copy(pausedAtNanos = start - second),
        snapshot.copy(finishedAtNanos = start - second),
        snapshot.copy(finishedAtNanos = now + second),
        snapshot.copy(pausedAtNanos = start + 5 * second, finishedAtNanos = start + 6 * second),
        // Paused longer than the run had lasted when it was frozen.
        snapshot.copy(pausedAtNanos = start + second, pausedTotalNanos = 5 * second),
        // A cursor past the reached position would silence events that never fired.
        snapshot.copy(signalledUntilNanos = 21 * second),
        snapshot.copy(pausedAtNanos = start + 5 * second, signalledUntilNanos = 6 * second),
      )
    cases.forEach { bad -> assertFailsWith<IllegalArgumentException> { restore(bad) } }
    // The boundary is allowed: everything up to now may already have been reported.
    restore(snapshot.copy(signalledUntilNanos = 20 * second))
  }

  @Test
  fun `restore accepts each limit exactly and rejects one nanosecond past it`() {
    now = 0L
    val snapshot = amrap().snapshot()
    now = 100 * NANOS_PER_SECOND
    val start = snapshot.startedAtNanos
    val atNow = now

    // startedAtNanos <= nowNanos
    restore(snapshot.copy(startedAtNanos = atNow))
    assertRejected(
      snapshot.copy(startedAtNanos = atNow + 1),
      "startedAtNanos is later than the clock: the snapshot comes from another boot",
    )

    // pausedAtNanos >= startedAtNanos
    restore(snapshot.copy(pausedAtNanos = start))
    assertRejected(
      snapshot.copy(pausedAtNanos = start - 1),
      "pausedAtNanos is before startedAtNanos",
    )

    // finishedAtNanos >= startedAtNanos
    restore(snapshot.copy(finishedAtNanos = start))
    assertRejected(
      snapshot.copy(finishedAtNanos = start - 1),
      "finishedAtNanos is before startedAtNanos",
    )

    // finishedAtNanos <= nowNanos
    restore(snapshot.copy(finishedAtNanos = atNow))
    assertRejected(
      snapshot.copy(finishedAtNanos = atNow + 1),
      "finishedAtNanos is later than the clock",
    )

    // A frozen position exactly at zero, then one nanosecond before it.
    restore(snapshot.copy(pausedAtNanos = start, pausedTotalNanos = 0))
    assertRejected(
      snapshot.copy(pausedAtNanos = start, pausedTotalNanos = 1),
      "pausedTotalNanos exceeds the run",
    )

    // The same limit for the finish position.
    restore(snapshot.copy(finishedAtNanos = start, pausedTotalNanos = 0))
    assertRejected(
      snapshot.copy(finishedAtNanos = start, pausedTotalNanos = 1),
      "pausedTotalNanos exceeds the run",
    )
  }

  private fun assertRejected(snapshot: TimerSnapshot, message: String) {
    val error = assertFailsWith<IllegalArgumentException> { restore(snapshot) }
    assertEquals(message, error.message)
  }
}
