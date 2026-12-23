package com.nullnumber1.aifit.features.workout.run.service

import android.app.Application
import android.media.ToneGenerator
import android.os.VibratorManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.TimerSignal
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import org.junit.runner.RunWith
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AndroidToneOutputTest {
  private val app = ApplicationProvider.getApplicationContext<Application>()
  private val vibrator =
    Shadows.shadowOf(app.getSystemService(VibratorManager::class.java).defaultVibrator)

  private val phase = TimerSignal.PhaseChanged(TimerPhase.Work, 1)
  private val warning = TimerSignal.ThreeSecondWarning(TimerPhase.Rest, 2)
  private val beep = TimerSignal.CountdownBeep(TimerPhase.Work, 1)
  private val finished = TimerSignal.Finished(FinishReason.Manual)

  private val phaseTone = ToneGenerator.TONE_PROP_BEEP2 to 400
  private val warningTone = ToneGenerator.TONE_PROP_BEEP to 150
  private val beepTone = ToneGenerator.TONE_PROP_BEEP to 100
  private val finishTone = ToneGenerator.TONE_PROP_ACK to 800

  private class FakePlayer(private val start: () -> Boolean = { true }) : TonePlayer {
    val tones = mutableListOf<Pair<Int, Int>>()
    var released = 0

    override fun startTone(type: Int, durationMs: Int): Boolean {
      tones += type to durationMs
      return start()
    }

    override fun release() {
      released++
    }
  }

  /** Gives the results of [steps] in order and fails the test on an extra attempt. */
  private class Players(vararg steps: () -> TonePlayer) : TonePlayerFactory {
    private val left = ArrayDeque(steps.toList())
    var attempts = 0

    override fun create(): TonePlayer {
      attempts++
      return left.removeFirst()()
    }
  }

  private val noTrack: () -> TonePlayer = { throw UnsupportedOperationException("no audio track") }

  @Test
  fun `one player serves all signals and is created by the first of them`() {
    val player = FakePlayer()
    val players = Players({ player })
    val tones = TimerTones(AndroidToneOutput(app, players))
    assertEquals(0, players.attempts)

    listOf(phase, warning, beep, finished).forEach(tones::onSignal)

    assertEquals(1, players.attempts)
    assertEquals(listOf(phaseTone, warningTone, beepTone, finishTone), player.tones)
    assertEquals(0, player.released)
  }

  @Test
  fun `every signal vibrates and makes one attempt while no player can be created`() {
    val players = Players(noTrack, noTrack, noTrack, noTrack)
    val tones = TimerTones(AndroidToneOutput(app, players))

    tones.onSignal(phase)
    assertEquals(400L, vibrator.milliseconds)
    tones.onSignal(warning)
    assertEquals(100L, vibrator.milliseconds)
    tones.onSignal(beep)
    tones.onSignal(finished)
    assertContentEquals(longArrayOf(0L, 300L, 150L, 300L), vibrator.pattern)
    assertEquals(4, players.attempts)
  }

  @Test
  fun `the signal after a failed creation has its tone`() {
    val player = FakePlayer()
    val tones = TimerTones(AndroidToneOutput(app, Players(noTrack, { player })))

    tones.onSignal(phase)
    tones.onSignal(warning)

    assertEquals(listOf(warningTone), player.tones)
  }

  @Test
  fun `a player that does not start is released once and replaced by the next signal`() {
    val failures = listOf<() -> Boolean>({ false }, { throw IllegalStateException("released") })
    failures.forEach { failure ->
      val broken = FakePlayer(failure)
      val next = FakePlayer()
      val players = Players({ broken }, { next })
      val tones = TimerTones(AndroidToneOutput(app, players))

      tones.onSignal(phase)
      assertEquals(1, broken.released)
      assertEquals(1, players.attempts)
      assertEquals(400L, vibrator.milliseconds)

      tones.onSignal(warning)
      tones.onSignal(beep)
      assertEquals(listOf(phaseTone), broken.tones)
      assertEquals(listOf(warningTone, beepTone), next.tones)
      assertEquals(1, broken.released)
      assertEquals(0, next.released)
    }
  }

  @Test
  fun `a failed release does not keep the broken player`() {
    val next = FakePlayer()
    val broken =
      object : TonePlayer {
        override fun startTone(type: Int, durationMs: Int) = false

        override fun release(): Unit = throw IllegalStateException("already released")
      }
    val tones = TimerTones(AndroidToneOutput(app, Players({ broken }, { next })))

    tones.onSignal(phase)
    assertEquals(400L, vibrator.milliseconds)
    tones.onSignal(warning)

    assertEquals(listOf(warningTone), next.tones)
  }
}
