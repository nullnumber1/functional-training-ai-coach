package com.nullnumber1.aifit.core.timer.runtime

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerSignal
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class TimerRuntimeTest {
  private companion object {
    const val NANOS_PER_MILLI = 1_000_000
  }

  private class FakeStore : TimerSnapshotStore {
    var snapshot: TimerSnapshot? = null
      private set

    val saves = mutableListOf<TimerSnapshot>()
    var clears = 0
      private set

    override fun load(): TimerSnapshot? = snapshot

    override fun save(snapshot: TimerSnapshot) {
      this.snapshot = snapshot
      saves += snapshot
    }

    override fun clear() {
      snapshot = null
      clears++
    }

    fun preload(value: TimerSnapshot?) {
      snapshot = value
    }
  }

  private class RecordingSink : SignalSink {
    val signals = mutableListOf<TimerSignal>()

    override fun onSignal(signal: TimerSignal) {
      signals += signal
    }
  }

  private data class Fixture(
    val store: FakeStore,
    val sink: RecordingSink,
    val runtime: TimerRuntime,
  )

  private fun TestScope.source() = ElapsedTimeSource { testScheduler.currentTime * NANOS_PER_MILLI }

  private fun TestScope.fixture(
    tickMillis: Long = 100,
    store: FakeStore = FakeStore(),
    sink: RecordingSink = RecordingSink(),
  ) = Fixture(store, sink, TimerRuntime(store, source(), sink, backgroundScope, tickMillis))

  private fun TestScope.advance(millis: Long) {
    testScheduler.advanceTimeBy(millis)
    testScheduler.runCurrent()
  }

  /** Ticker coroutines launched in the runtime's scope that are still running. */
  private fun TestScope.activeTickers(): Int =
    backgroundScope.coroutineContext[Job]!!.children.count { it.isActive }

  private fun TimerRuntime.current() = checkNotNull(status.value)

  private fun RecordingSink.assertSignals(vararg expected: TimerSignal) =
    assertEquals(expected.toList(), signals)

  private fun RecordingSink.assertSignals(expected: List<TimerSignal>) =
    assertEquals(expected, signals)

  private fun spec(
    durationSec: Int? = null,
    timeCapSec: Int? = null,
    workSec: Int? = null,
    restSec: Int? = null,
    rounds: Int? = null,
  ) = TimerSpec(durationSec, timeCapSec, null, workSec, restSec, rounds)

  private fun countdownWarn(): TimerSignal = TimerSignal.ThreeSecondWarning(TimerPhase.Countdown, 0)

  private fun beeps(phase: TimerPhase, round: Int, count: Int): List<TimerSignal> =
    List(count) { TimerSignal.CountdownBeep(phase, round) }

  /** The countdown phase always ends with seven beeps around its three-second warning. */
  private fun countdownFinish(): List<TimerSignal> =
    beeps(TimerPhase.Countdown, 0, 2) + listOf(countdownWarn()) + beeps(TimerPhase.Countdown, 0, 5)

  private fun workChanged(): TimerSignal = TimerSignal.PhaseChanged(TimerPhase.Work, 1)

  private fun workWarn(): TimerSignal = TimerSignal.ThreeSecondWarning(TimerPhase.Work, 1)

  private fun restChanged(): TimerSignal = TimerSignal.PhaseChanged(TimerPhase.Rest, 1)

  private fun restWarn(): TimerSignal = TimerSignal.ThreeSecondWarning(TimerPhase.Rest, 1)

  private fun completed(): TimerSignal = TimerSignal.Finished(FinishReason.Completed)

  private fun manual(): TimerSignal = TimerSignal.Finished(FinishReason.Manual)

  @Test
  fun `start publishes status and delivers each phase signal once`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startBlock("workout", 2, BlockFormat.Amrap, spec(durationSec = 6))

      assertEquals("workout", f.runtime.current().workoutId)
      assertEquals(2, f.runtime.current().blockIndex)
      assertFalse(f.runtime.current().restOnly)
      assertFalse(f.runtime.current().paused)
      assertEquals(TimerPhase.Countdown, f.runtime.current().state.phase)
      f.sink.assertSignals()

      advance(7_000)
      f.sink.assertSignals(beeps(TimerPhase.Countdown, 0, 2) + listOf(countdownWarn()))

      advance(3_000)
      f.sink.assertSignals(countdownFinish() + listOf(workChanged()))

      advance(3_000)
      f.sink.assertSignals(
        countdownFinish() +
          listOf(workChanged()) +
          beeps(TimerPhase.Work, 1, 2) +
          listOf(workWarn()),
      )

      advance(3_000)
      f.sink.assertSignals(
        countdownFinish() +
          listOf(workChanged()) +
          beeps(TimerPhase.Work, 1, 2) +
          listOf(workWarn()) +
          beeps(TimerPhase.Work, 1, 5) +
          listOf(completed()),
      )
      assertEquals(TimerPhase.Finished, f.runtime.current().state.phase)
      advance(2_000)
      assertEquals(18, f.sink.signals.size)
    }

  @Test
  fun `rare ticks still deliver every signal exactly once`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture(tickMillis = 5_000)
      f.runtime.startBlock("workout", 0, BlockFormat.Amrap, spec(durationSec = 6))

      advance(5_000)
      f.sink.assertSignals(beeps(TimerPhase.Countdown, 0, 1))

      advance(5_000)
      f.sink.assertSignals(countdownFinish() + listOf(workChanged()))

      advance(5_000)
      f.sink.assertSignals(
        countdownFinish() +
          listOf(workChanged()) +
          beeps(TimerPhase.Work, 1, 2) +
          listOf(workWarn()) +
          beeps(TimerPhase.Work, 1, 4),
      )

      advance(5_000)
      f.sink.assertSignals(
        countdownFinish() +
          listOf(workChanged()) +
          beeps(TimerPhase.Work, 1, 2) +
          listOf(workWarn()) +
          beeps(TimerPhase.Work, 1, 5) +
          listOf(completed()),
      )
      advance(5_000)
      assertEquals(18, f.sink.signals.size)
    }

  @Test
  fun `pause freezes ticks and signals and resume continues the same run`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startBlock("workout", 0, BlockFormat.Amrap, spec(durationSec = 60))
      advance(2_000)

      f.runtime.pause()
      assertTrue(f.runtime.current().paused)
      val frozen = f.runtime.current().state
      advance(10_000)
      f.sink.assertSignals()
      assertEquals(frozen, f.runtime.current().state)

      f.runtime.resume()
      assertFalse(f.runtime.current().paused)
      advance(5_000)
      f.sink.assertSignals(beeps(TimerPhase.Countdown, 0, 2) + listOf(countdownWarn()))
      advance(3_000)
      assertEquals(workChanged(), f.sink.signals.last())
    }

  @Test
  fun `skip phase forwards the engine events to the signal sink`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startBlock(
        "workout",
        1,
        BlockFormat.Intervals,
        spec(workSec = 5, restSec = 2, rounds = 2),
      )
      advance(12_000)
      f.sink.assertSignals(
        countdownFinish() +
          listOf(workChanged()) +
          beeps(TimerPhase.Work, 1, 1) +
          listOf(workWarn()),
      )

      f.runtime.skipPhase()
      assertEquals(restChanged(), f.sink.signals.last())
      assertEquals(12, f.sink.signals.size)
      assertEquals(TimerPhase.Rest, f.runtime.current().state.phase)
      advance(1_000)
      assertEquals(14, f.sink.signals.size)
    }

  @Test
  fun `finish forwards manual finish and keeps status and snapshot until stop`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startBlock("workout", 0, BlockFormat.ForTime, spec(timeCapSec = 20))
      advance(12_000)
      f.sink.assertSignals(countdownFinish() + listOf(workChanged()))

      f.runtime.finish()
      assertEquals(manual(), f.sink.signals.last())
      assertEquals(TimerPhase.Finished, f.runtime.current().state.phase)
      assertEquals(FinishReason.Manual, f.runtime.current().state.finishReason)
      val snapshot = f.store.snapshot

      advance(20_000)
      assertEquals(10, f.sink.signals.size)
      assertEquals(snapshot, f.store.snapshot)
      assertEquals(TimerPhase.Finished, f.runtime.current().state.phase)
    }

  @Test
  fun `snapshot is written on commands but not on a tick without signals`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startBlock("workout", 0, BlockFormat.Amrap, spec(durationSec = 60))
      assertEquals(1, f.store.saves.size)

      advance(2_000)
      assertEquals(1, f.store.saves.size)

      f.runtime.pause()
      f.runtime.resume()
      f.runtime.skipPhase()
      f.runtime.finish()
      assertEquals(5, f.store.saves.size)
      assertEquals(0, f.store.clears)
    }

  @Test
  fun `a signal emitting tick persists the cursor so restore does not repeat it`() =
    runTest(StandardTestDispatcher()) {
      val store = FakeStore()
      val sink = RecordingSink()
      val clock = source()
      val deadScope = CoroutineScope(StandardTestDispatcher(testScheduler))
      val first = TimerRuntime(store, clock, sink, deadScope)

      first.startBlock("workout", 0, BlockFormat.Amrap, spec(durationSec = 60))
      advance(8_000)
      val atEight =
        beeps(TimerPhase.Countdown, 0, 2) +
          listOf(countdownWarn()) +
          beeps(TimerPhase.Countdown, 0, 2)
      sink.assertSignals(atEight)
      assertEquals(6, store.saves.size)

      deadScope.cancel() // process death: only the store survives

      val restored = TimerRuntime(store, clock, sink, backgroundScope)
      assertTrue(restored.restore())
      advance(100)
      sink.assertSignals(atEight)
      advance(2_000)
      sink.assertSignals(atEight + beeps(TimerPhase.Countdown, 0, 3) + listOf(workChanged()))
    }

  @Test
  fun `finish persists the finished snapshot before notifying the sink`() =
    runTest(StandardTestDispatcher()) {
      val store = FakeStore()
      var finishedInSnapshotAtSignal = false
      val sink = SignalSink { signal ->
        if (signal is TimerSignal.Finished) {
          finishedInSnapshotAtSignal = store.snapshot?.finishedAtNanos != null
        }
      }
      val runtime = TimerRuntime(store, source(), sink, backgroundScope)
      runtime.startBlock("workout", 0, BlockFormat.ForTime, spec(timeCapSec = 60))
      runtime.finish()
      assertTrue(finishedInSnapshotAtSignal)
    }

  @Test
  fun `a failing signal sink does not stop later signals or ticks`() =
    runTest(StandardTestDispatcher()) {
      val received = mutableListOf<TimerSignal>()
      val sink = SignalSink { signal ->
        if (signal is TimerSignal.ThreeSecondWarning) {
          throw IllegalStateException("sink failure")
        }
        received += signal
      }
      val runtime = TimerRuntime(FakeStore(), source(), sink, backgroundScope, tickMillis = 5_000)
      runtime.startBlock("workout", 0, BlockFormat.Amrap, spec(durationSec = 6))

      advance(5_000)
      assertEquals(beeps(TimerPhase.Countdown, 0, 1), received)

      advance(5_000)
      // The warning throws; the beeps around it and PhaseChanged must still be delivered.
      assertEquals(beeps(TimerPhase.Countdown, 0, 7) + listOf(workChanged()), received)

      advance(10_000)
      assertEquals(
        beeps(TimerPhase.Countdown, 0, 7) +
          listOf(workChanged()) +
          beeps(TimerPhase.Work, 1, 7) +
          listOf(completed()),
        received,
      )
      assertEquals(TimerPhase.Finished, runtime.current().state.phase)
    }

  @Test
  fun `cancellation thrown by a signal sink does not stop signals or ticks`() =
    runTest(StandardTestDispatcher()) {
      val received = mutableListOf<TimerSignal>()
      val sink = SignalSink { signal ->
        received += signal
        throw CancellationException("sink cancelled")
      }
      val runtime = TimerRuntime(FakeStore(), source(), sink, backgroundScope, tickMillis = 5_000)
      runtime.startBlock("workout", 0, BlockFormat.Amrap, spec(durationSec = 6))

      advance(10_000)
      // Every signal of the batch reaches the sink although each call throws.
      assertEquals(countdownFinish() + listOf(workChanged()), received)
      assertEquals(TimerPhase.Work, runtime.current().state.phase)

      advance(10_000)
      assertEquals(
        countdownFinish() +
          listOf(workChanged()) +
          beeps(TimerPhase.Work, 1, 2) +
          listOf(workWarn()) +
          beeps(TimerPhase.Work, 1, 5) +
          listOf(completed()),
        received,
      )
      assertEquals(TimerPhase.Finished, runtime.current().state.phase)
    }

  @Test
  fun `natural finish is not repeated after process death`() =
    runTest(StandardTestDispatcher()) {
      val store = FakeStore()
      val sink = RecordingSink()
      val clock = source()
      val deadScope = CoroutineScope(StandardTestDispatcher(testScheduler))
      val first = TimerRuntime(store, clock, sink, deadScope)
      first.startBlock("workout", 0, BlockFormat.Amrap, spec(durationSec = 6))
      advance(16_000)
      sink.assertSignals(
        countdownFinish() +
          listOf(workChanged()) +
          beeps(TimerPhase.Work, 1, 2) +
          listOf(workWarn()) +
          beeps(TimerPhase.Work, 1, 5) +
          listOf(completed()),
      )
      assertEquals(TimerPhase.Finished, first.current().state.phase)
      assertEquals(19, store.saves.size)
      deadScope.cancel()

      val afterDeath = RecordingSink()
      val restored = TimerRuntime(store, clock, afterDeath, backgroundScope)
      assertTrue(restored.restore())
      advance(1_000)
      afterDeath.assertSignals()
      assertEquals(TimerPhase.Finished, restored.current().state.phase)
    }

  @Test
  fun `restore loads a paused run from the store and continues it`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startBlock("workout", 3, BlockFormat.Amrap, spec(durationSec = 60))
      advance(2_000)
      f.runtime.pause()
      val snapshot = f.store.snapshot

      val restored = TimerRuntime(f.store, source(), f.sink, backgroundScope)
      assertTrue(restored.restore())
      assertEquals(snapshot, f.store.snapshot)
      assertEquals("workout", restored.current().workoutId)
      assertEquals(3, restored.current().blockIndex)
      assertFalse(restored.current().restOnly)
      assertTrue(restored.current().paused)
      assertEquals(TimerPhase.Countdown, restored.current().state.phase)

      advance(10_000)
      f.sink.assertSignals()

      restored.resume()
      assertFalse(restored.current().paused)
      advance(5_000)
      f.sink.assertSignals(beeps(TimerPhase.Countdown, 0, 2) + listOf(countdownWarn()))
    }

  @Test
  fun `pause flushes a pending signal and restore does not repeat it`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture(tickMillis = 5_000)
      f.runtime.startBlock("workout", 0, BlockFormat.Amrap, spec(durationSec = 60))
      advance(8_000)
      f.sink.assertSignals(beeps(TimerPhase.Countdown, 0, 1))

      f.runtime.pause()
      val atEight =
        beeps(TimerPhase.Countdown, 0, 2) +
          listOf(countdownWarn()) +
          beeps(TimerPhase.Countdown, 0, 2)
      f.sink.assertSignals(atEight)
      assertTrue(f.store.snapshot!!.signalledUntilNanos > 0L)

      val restored = TimerRuntime(f.store, source(), f.sink, backgroundScope)
      assertTrue(restored.restore())
      assertTrue(restored.current().paused)
      restored.resume()
      advance(2_000)
      f.sink.assertSignals(atEight + beeps(TimerPhase.Countdown, 0, 3) + listOf(workChanged()))
    }

  @Test
  fun `restored finished run drains signals missed while the process was dead`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture(tickMillis = 20_000)
      f.runtime.startRest("workout", 0, 5)
      advance(1_000)
      f.runtime.resume() // no-op on a running run, but writes the snapshot
      advance(9_000)
      f.sink.assertSignals()

      val restored = TimerRuntime(f.store, source(), f.sink, backgroundScope)
      assertTrue(restored.restore())
      assertEquals(TimerPhase.Finished, restored.current().state.phase)
      advance(100)
      f.sink.assertSignals(
        beeps(TimerPhase.Rest, 1, 1) +
          listOf(restWarn()) +
          beeps(TimerPhase.Rest, 1, 5) +
          listOf(completed()),
      )
      advance(1_000)
      assertEquals(8, f.sink.signals.size)
      assertEquals(TimerPhase.Finished, restored.current().state.phase)
    }

  @Test
  fun `a run keeps its identity across process death and a new run gets a new one`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startRest("workout", 0, 30)
      val first = f.runtime.current().startedAtNanos
      assertEquals(f.store.snapshot?.startedAtNanos, first)

      advance(1_000)
      val restored = TimerRuntime(f.store, source(), f.sink, backgroundScope)
      assertTrue(restored.restore())
      assertEquals(first, restored.current().startedAtNanos)

      restored.startRest("workout", 0, 30)
      assertNotEquals(first, restored.current().startedAtNanos)
    }

  @Test
  fun `stop removes the timer its status and its snapshot`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      assertFalse(f.runtime.restore())
      assertNull(f.runtime.status.value)

      f.runtime.startRest("workout", 4, 30)
      assertTrue(f.runtime.current().restOnly)
      assertEquals(BlockFormat.Sets, f.store.snapshot?.format)
      advance(1_000)

      f.runtime.stop()
      assertNull(f.runtime.status.value)
      assertEquals(1, f.store.clears)
      assertNull(f.store.snapshot)
      assertFalse(f.runtime.restore())
      advance(10_000)
      f.sink.assertSignals()

      f.runtime.pause()
      f.runtime.resume()
      f.runtime.skipPhase()
      f.runtime.finish()
      assertNull(f.runtime.status.value)
      assertEquals(1, f.store.saves.size)
    }

  @Test
  fun `a new start replaces the old timer and drops its signals`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      val firstRun = beeps(TimerPhase.Countdown, 0, 2) + listOf(countdownWarn())
      f.runtime.startBlock("a", 0, BlockFormat.Amrap, spec(durationSec = 6))
      advance(7_000)
      f.sink.assertSignals(firstRun)

      f.runtime.startBlock("b", 1, BlockFormat.Amrap, spec(durationSec = 6))
      assertEquals("b", f.runtime.current().workoutId)
      assertEquals(1, f.runtime.current().blockIndex)
      assertEquals("b", f.store.snapshot?.workoutId)
      f.sink.assertSignals(firstRun)

      advance(7_000)
      f.sink.assertSignals(firstRun + firstRun)
      assertFalse(f.sink.signals.any { it is TimerSignal.PhaseChanged })
    }

  @Test
  fun `a tick exactly on a signal boundary emits it only once`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startRest("workout", 0, 5)

      advance(2_000)
      f.sink.assertSignals(beeps(TimerPhase.Rest, 1, 1) + listOf(restWarn()))
      advance(100)
      assertEquals(2, f.sink.signals.size)

      advance(2_900)
      f.sink.assertSignals(
        beeps(TimerPhase.Rest, 1, 1) +
          listOf(restWarn()) +
          beeps(TimerPhase.Rest, 1, 5) +
          listOf(completed()),
      )
      advance(500)
      assertEquals(8, f.sink.signals.size)
      assertEquals(TimerPhase.Finished, f.runtime.current().state.phase)
    }

  @Test
  fun `starting a new timer cancels the ticker of the old one`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture(tickMillis = 1_000)
      f.runtime.startRest("a", 0, 5)
      advance(500)

      f.runtime.startRest("b", 0, 5)
      assertEquals(1, activeTickers())

      // The old ticker would fire at 1 s and deliver b's first beep early.
      advance(500)
      f.sink.assertSignals()
      advance(500)
      f.sink.assertSignals(beeps(TimerPhase.Rest, 1, 1))
    }

  @Test
  fun `stop cancels the ticker of the removed run`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture(tickMillis = 1_000)
      f.runtime.startRest("a", 0, 5)
      advance(500)

      f.runtime.stop()
      assertEquals(0, activeTickers())

      f.runtime.startRest("b", 0, 5)
      advance(500)
      f.sink.assertSignals()
      advance(500)
      f.sink.assertSignals(beeps(TimerPhase.Rest, 1, 1))
    }

  @Test
  fun `pause cancels the ticker and resume starts a new one`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture(tickMillis = 1_000)
      f.runtime.startRest("a", 0, 5)
      advance(500)

      f.runtime.pause()
      assertEquals(0, activeTickers())
      f.runtime.resume()
      assertEquals(1, activeTickers())

      // The ticker started with the run would fire at 1 s; the resumed one fires at 1.5 s.
      advance(500)
      f.sink.assertSignals()
      advance(500)
      f.sink.assertSignals(beeps(TimerPhase.Rest, 1, 1))
    }

  @Test
  fun `a command does not start a second ticker`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      f.runtime.startRest("a", 0, 5)
      assertEquals(1, activeTickers())

      f.runtime.resume() // no-op on a running timer
      assertEquals(1, activeTickers())
      f.runtime.resume()
      assertEquals(1, activeTickers())
    }

  @Test
  fun `the ticker stops after the run finishes`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture(tickMillis = 1_000)
      f.runtime.startRest("a", 0, 2)

      advance(1_000)
      assertEquals(1, activeTickers())
      advance(1_000)
      assertEquals(TimerPhase.Finished, f.runtime.current().state.phase)
      assertEquals(0, activeTickers())
    }

  @Test
  fun `restore replaces a running ticker and resumes from the stored position`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture(tickMillis = 1_000)
      f.runtime.startRest("stored", 0, 5)
      advance(2_000)
      val stored = checkNotNull(f.store.snapshot)
      assertEquals(2_000_000_000L, stored.signalledUntilNanos)

      f.runtime.startRest("other", 0, 30)
      advance(500)
      f.store.preload(stored)

      assertTrue(f.runtime.restore())
      assertEquals("stored", f.runtime.current().workoutId)
      assertEquals(2.5.seconds, f.runtime.current().state.totalElapsed)
      assertEquals(1, activeTickers())

      // The replaced ticker would fire at 3 s; the restored one fires at 3.5 s.
      advance(500)
      f.sink.assertSignals(beeps(TimerPhase.Rest, 1, 1) + listOf(restWarn()))
      advance(500)
      f.sink.assertSignals(
        beeps(TimerPhase.Rest, 1, 1) + listOf(restWarn()) + beeps(TimerPhase.Rest, 1, 3),
      )
    }

  @Test
  fun `a tick without a run has no work left`() =
    runTest(StandardTestDispatcher()) {
      val f = fixture()
      val tickOnce = TimerRuntime::class.java.getDeclaredMethod("tickOnce")
      tickOnce.isAccessible = true

      // The loop only ticks with a run, so its defensive check is pinned directly.
      assertEquals(false, tickOnce.invoke(f.runtime))
    }
}
