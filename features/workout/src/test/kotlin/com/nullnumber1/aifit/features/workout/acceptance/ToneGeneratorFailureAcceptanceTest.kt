package com.nullnumber1.aifit.features.workout.acceptance

import android.app.Application
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibratorManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerSignal
import com.nullnumber1.aifit.features.workout.run.service.TimerTones
import com.nullnumber1.aifit.features.workout.run.service.ToneOutput
import java.util.concurrent.CopyOnWriteArrayList
import java.util.logging.Handler
import java.util.logging.LogRecord
import java.util.logging.Logger
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import org.robolectric.shadows.ShadowVibrator

/** #711: the signals of the timer when the device cannot give or play a tone generator. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], shadows = [AudioSystemShadow::class])
class ToneGeneratorFailureAcceptanceTest {
  private val app = ApplicationProvider.getApplicationContext<Application>()

  private val phase = TimerSignal.PhaseChanged(TimerPhase.Work, 1)
  private val warning = TimerSignal.ThreeSecondWarning(TimerPhase.Work, 1)
  private val beep = TimerSignal.CountdownBeep(TimerPhase.Work, 1)
  private val finished = TimerSignal.Finished(FinishReason.Manual)

  /** Every signal with its vibration, without the empty delay at the start of a pattern. */
  private val vibrations =
    listOf(
      phase to listOf(400L),
      warning to listOf(100L),
      beep to emptyList<Long>(),
      finished to listOf(300L, 150L, 300L),
    )

  @Before fun reset() = AudioSystem.reset()

  @Test
  fun `the timer sound is created without a tone generator`() {
    AudioSystem.canCreate = { false }

    TimerTones(app)

    assertEquals(emptyList(), AudioSystem.requests.toList())
  }

  @Test
  fun `every signal keeps its vibration when no generator can be created`() {
    AudioSystem.canCreate = { false }
    val tones = TimerTones(app)

    vibrations.forEach { (signal, expected) ->
      assertEquals(expected, vibrationOf { tones.onSignal(signal) }, "$signal")
    }
    assertEquals(emptyList(), AudioSystem.played.toList())
  }

  @Test
  fun `each signal makes one attempt while generators cannot be created`() {
    AudioSystem.canCreate = { false }
    val tones = TimerTones(app)

    vibrations.forEachIndexed { index, (signal, _) ->
      tones.onSignal(signal)
      assertEquals(index + 1, AudioSystem.requests.size, "attempts after $signal")
    }
    assertEquals(emptyList(), AudioSystem.released.toList(), "nothing was created")
  }

  @Test
  fun `the signal after a failed creation has its tone`() {
    AudioSystem.canCreate = { request -> request > 1 }
    val tones = TimerTones(app)

    tones.onSignal(phase)
    assertEquals(emptyList(), AudioSystem.played.toList())
    tones.onSignal(warning)

    assertEquals(
      listOf(PlayedTone(2, ToneGenerator.TONE_PROP_BEEP, 150)),
      AudioSystem.played.toList(),
    )
  }

  @Test
  fun `a generator that returns false is released and the next signal gets a new one`() =
    assertReplaced {
      false
    }

  @Test
  fun `a generator that throws is released and the next signal gets a new one`() = assertReplaced {
    throw SyntheticAudioFailure()
  }

  @Test
  fun `a generator that stops playing after some signals is replaced`() {
    val tones = TimerTones(app)
    tones.onSignal(phase)
    AudioSystem.canPlay = { generator -> generator > 1 }

    tones.onSignal(warning)
    tones.onSignal(finished)

    assertEquals(
      listOf(
        PlayedTone(1, ToneGenerator.TONE_PROP_BEEP2, 400),
        PlayedTone(2, ToneGenerator.TONE_PROP_ACK, 800),
      ),
      AudioSystem.played.toList(),
    )
    assertEquals(listOf(1), AudioSystem.released.toList())
  }

  @Test
  fun `two quick signals during a failure leave no generator open`() {
    AudioSystem.canPlay = { false }
    val tones = TimerTones(app)

    tones.onSignal(TimerSignal.PhaseChanged(TimerPhase.Rest, 1))
    tones.onSignal(TimerSignal.PhaseChanged(TimerPhase.Work, 2))

    assertEquals(2, AudioSystem.requests.size, "one attempt for each signal")
    assertEquals(listOf(1, 2), AudioSystem.released.toList(), "each released once")
  }

  @Test
  fun `a failed vibration keeps the tone`() {
    val output = PartlyFailingOutput(failsToVibrate = true)
    val tones = TimerTones(output)

    listOf(phase, warning, finished).forEach(tones::onSignal)

    assertEquals(
      listOf(
        ToneGenerator.TONE_PROP_BEEP2 to 400,
        ToneGenerator.TONE_PROP_BEEP to 150,
        ToneGenerator.TONE_PROP_ACK to 800,
      ),
      output.tones,
    )
  }

  @Test
  fun `a failed tone keeps the vibration`() {
    val output = PartlyFailingOutput(failsToPlay = true)
    val tones = TimerTones(output)

    listOf(phase, warning, finished).forEach(tones::onSignal)

    assertEquals(
      listOf(listOf(400L), listOf(100L), listOf(0L, 300L, 150L, 300L)),
      output.vibrations,
    )
  }

  @Test
  fun `one working generator serves every signal`() {
    val tones = TimerTones(app)

    vibrations.forEach { (signal, expected) ->
      assertEquals(expected, vibrationOf { tones.onSignal(signal) }, "$signal")
    }

    assertEquals(
      listOf(
        PlayedTone(1, ToneGenerator.TONE_PROP_BEEP2, 400),
        PlayedTone(1, ToneGenerator.TONE_PROP_BEEP, 150),
        PlayedTone(1, ToneGenerator.TONE_PROP_BEEP, 100),
        PlayedTone(1, ToneGenerator.TONE_PROP_ACK, 800),
      ),
      AudioSystem.played.toList(),
    )
    assertEquals(
      listOf(AudioManager.STREAM_MUSIC to 100),
      AudioSystem.requests.map { it.stream to it.volume },
    )
    assertEquals(emptyList(), AudioSystem.released.toList())
  }

  @Test
  fun `the log does not contain the text of a failure`() {
    val records = CopyOnWriteArrayList<String>()
    val handler =
      object : Handler() {
        override fun publish(record: LogRecord) {
          records += "${record.message} ${record.thrown}"
        }

        override fun flush() = Unit

        override fun close() = Unit
      }
    val root = Logger.getLogger("")
    root.addHandler(handler)
    try {
      AudioSystem.canCreate = { request -> request > 1 }
      AudioSystem.canPlay = { throw SyntheticAudioFailure() }
      val tones = TimerTones(app)
      tones.onSignal(phase)
      tones.onSignal(warning)
    } finally {
      root.removeHandler(handler)
    }

    assertEquals(2, AudioSystem.requests.size, "setup: both failures happened")
    val lines = records + ShadowLog.getLogs().map { "${it.msg} ${it.throwable}" }
    assertTrue(lines.none { AUDIO_FAILURE_DETAIL in it }, "$lines")
  }

  /** The first generator answers with [failure]; the vibration of both signals stays. */
  private fun assertReplaced(failure: () -> Boolean) {
    AudioSystem.canPlay = { generator -> generator > 1 || failure() }
    val tones = TimerTones(app)

    assertEquals(listOf(400L), vibrationOf { tones.onSignal(phase) })
    assertEquals(1, AudioSystem.requests.size, "the failed signal makes no second attempt")
    assertEquals(listOf(1), AudioSystem.released.toList())

    assertEquals(listOf(300L, 150L, 300L), vibrationOf { tones.onSignal(finished) })
    assertEquals(
      listOf(PlayedTone(2, ToneGenerator.TONE_PROP_ACK, 800)),
      AudioSystem.played.toList(),
    )
    assertEquals(2, AudioSystem.requests.size)
    assertEquals(listOf(1), AudioSystem.released.toList(), "released once")
  }

  /** What the device vibrated during [action]; empty when it did not vibrate. */
  private fun vibrationOf(action: () -> Unit): List<Long> {
    ShadowVibrator.reset()
    action()
    val vibrator = app.getSystemService(VibratorManager::class.java).defaultVibrator
    return shadowOf(vibrator).pattern?.dropWhile { it == 0L }.orEmpty()
  }

  /** An output whose tone or vibration fails, while the other one is recorded. */
  private class PartlyFailingOutput(
    private val failsToPlay: Boolean = false,
    private val failsToVibrate: Boolean = false,
  ) : ToneOutput {
    val tones = mutableListOf<Pair<Int, Int>>()
    val vibrations = mutableListOf<List<Long>>()

    override fun play(type: Int, durationMs: Int) {
      if (failsToPlay) throw SyntheticAudioFailure()
      tones += type to durationMs
    }

    override fun vibrate(durationMs: Long) {
      if (failsToVibrate) throw SyntheticAudioFailure()
      vibrations += listOf(durationMs)
    }

    override fun vibrate(pattern: LongArray) {
      if (failsToVibrate) throw SyntheticAudioFailure()
      vibrations += pattern.toList()
    }
  }
}
