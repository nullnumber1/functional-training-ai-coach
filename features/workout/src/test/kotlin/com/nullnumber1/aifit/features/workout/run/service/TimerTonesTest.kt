package com.nullnumber1.aifit.features.workout.run.service

import android.media.ToneGenerator
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerSignal
import com.nullnumber1.aifit.core.timer.active.ElapsedTimeSource
import com.nullnumber1.aifit.core.timer.active.TimerSnapshot
import com.nullnumber1.aifit.core.timer.runtime.TimerRuntime
import com.nullnumber1.aifit.core.timer.runtime.TimerSnapshotStore
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerTonesTest {
  private class RecordingOutput : ToneOutput {
    val tones = mutableListOf<Pair<Int, Int>>()
    val vibrations = mutableListOf<Long>()
    var pattern: LongArray? = null

    override fun play(type: Int, durationMs: Int) {
      tones += type to durationMs
    }

    override fun vibrate(durationMs: Long) {
      vibrations += durationMs
    }

    override fun vibrate(pattern: LongArray) {
      this.pattern = pattern
    }
  }

  private class EmptyStore : TimerSnapshotStore {
    override fun load(): TimerSnapshot? = null

    override fun save(snapshot: TimerSnapshot) = Unit

    override fun clear() = Unit
  }

  private fun TestScope.clock() = ElapsedTimeSource { testScheduler.currentTime * 1_000_000 }

  private fun TestScope.advance(millis: Long) {
    testScheduler.advanceTimeBy(millis)
    testScheduler.runCurrent()
  }

  @Test
  fun `each signal maps to its tone and vibration`() {
    val output = RecordingOutput()
    val tones = TimerTones(output)

    tones.onSignal(TimerSignal.PhaseChanged(TimerPhase.Work, 1))
    tones.onSignal(TimerSignal.ThreeSecondWarning(TimerPhase.Rest, 2))
    tones.onSignal(TimerSignal.Finished(FinishReason.Manual))

    assertEquals(
      listOf(
        ToneGenerator.TONE_PROP_BEEP2 to 400,
        ToneGenerator.TONE_PROP_BEEP to 150,
        ToneGenerator.TONE_PROP_ACK to 800,
      ),
      output.tones,
    )
    assertEquals(listOf(400L, 100L), output.vibrations)
    assertContentEquals(longArrayOf(0L, 300L, 150L, 300L), output.pattern)
  }

  @Test
  fun `countdown beep plays a short tone without vibration`() {
    val output = RecordingOutput()
    val tones = TimerTones(output)

    tones.onSignal(TimerSignal.CountdownBeep(TimerPhase.Work, 1))

    assertEquals(listOf(ToneGenerator.TONE_PROP_BEEP to 100), output.tones)
    assertEquals(emptyList<Long>(), output.vibrations)
    assertNull(output.pattern)
  }

  @Test
  fun `a failure of the tone or of the vibration does not stop the other`() {
    val played = mutableListOf<String>()
    fun output(tone: () -> Unit, vibration: () -> Unit) =
      object : ToneOutput {
        override fun play(type: Int, durationMs: Int) = tone()

        override fun vibrate(durationMs: Long) = vibration()

        override fun vibrate(pattern: LongArray) = vibration()
      }
    val fail = { throw IllegalStateException("device failure") }
    val signals =
      listOf(
        TimerSignal.PhaseChanged(TimerPhase.Work, 1),
        TimerSignal.ThreeSecondWarning(TimerPhase.Rest, 2),
        TimerSignal.Finished(FinishReason.Manual),
      )

    signals.forEach(TimerTones(output({ played += "tone" }, fail))::onSignal)
    assertEquals(List(3) { "tone" }, played)

    played.clear()
    signals.forEach(TimerTones(output(fail, { played += "vibration" }))::onSignal)
    assertEquals(List(3) { "vibration" }, played)
  }

  @Test
  fun `an error is not swallowed`() {
    val output =
      object : ToneOutput {
        override fun play(type: Int, durationMs: Int): Unit = throw OutOfMemoryError("test")

        override fun vibrate(durationMs: Long) = Unit

        override fun vibrate(pattern: LongArray) = Unit
      }

    assertFailsWith<OutOfMemoryError> {
      TimerTones(output).onSignal(TimerSignal.CountdownBeep(TimerPhase.Work, 1))
    }
  }

  @Test
  fun `tones returned by finish and skip commands are played`() =
    runTest(StandardTestDispatcher()) {
      val output = RecordingOutput()
      val dispatcher = StandardTestDispatcher(testScheduler)
      val runtime =
        TimerRuntime(
          EmptyStore(),
          clock(),
          TimerTones(output),
          CoroutineScope(SupervisorJob() + dispatcher),
        )
      val controller =
        ServiceTimerController(ApplicationProvider.getApplicationContext(), runtime, dispatcher)

      runtime.startBlock("w", 0, BlockFormat.ForTime, TimerSpec(null, 60, null, null, null, null))
      advance(12_000)
      output.tones.clear()
      controller.finish()
      testScheduler.runCurrent()
      assertEquals(ToneGenerator.TONE_PROP_ACK to 800, output.tones.last())
      assertContentEquals(longArrayOf(0L, 300L, 150L, 300L), output.pattern)

      runtime.startBlock("w", 0, BlockFormat.Intervals, TimerSpec(null, null, null, 10, 5, 2))
      advance(12_000)
      output.tones.clear()
      controller.skipPhase()
      testScheduler.runCurrent()
      assertEquals(ToneGenerator.TONE_PROP_BEEP2 to 400, output.tones.last())
      assertEquals(400L, output.vibrations.last())
    }
}
