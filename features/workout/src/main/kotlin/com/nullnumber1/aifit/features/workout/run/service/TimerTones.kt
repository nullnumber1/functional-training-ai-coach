package com.nullnumber1.aifit.features.workout.run.service

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.VibratorManager
import com.nullnumber1.aifit.core.timer.TimerSignal
import com.nullnumber1.aifit.core.timer.runtime.SignalSink
import java.util.logging.Logger

private val timerTonesLogger: Logger =
  Logger.getLogger("com.nullnumber1.aifit.features.workout.run.service.TimerTones")

/** Injectable output so signal-to-tone mapping can be tested without real audio hardware. */
internal interface ToneOutput {
  fun play(type: Int, durationMs: Int)

  fun vibrate(durationMs: Long)

  fun vibrate(pattern: LongArray)
}

/** The part of [ToneGenerator] the timer uses. */
internal interface TonePlayer {
  /** Returns `false` when the tone cannot be played, like [ToneGenerator.startTone]. */
  fun startTone(type: Int, durationMs: Int): Boolean

  fun release()
}

/** Creates the player of the device; throws when the audio system cannot give one. */
internal fun interface TonePlayerFactory {
  fun create(): TonePlayer
}

/**
 * Sound and vibration for timer signals. Durations are file-level constants, not literals at calls.
 * The tone and the vibration of a signal are independent: a failure of one is logged and does not
 * stop the other.
 */
class TimerTones internal constructor(private val output: ToneOutput) : SignalSink {
  constructor(
    context: Context,
  ) : this(AndroidToneOutput(context, TonePlayerFactory(::AndroidTonePlayer)))

  override fun onSignal(signal: TimerSignal) {
    when (signal) {
      is TimerSignal.PhaseChanged -> {
        play(ToneGenerator.TONE_PROP_BEEP2, PHASE_TONE_MS)
        vibrate { output.vibrate(PHASE_VIBRATION_MS) }
      }
      is TimerSignal.ThreeSecondWarning -> {
        play(ToneGenerator.TONE_PROP_BEEP, WARNING_TONE_MS)
        vibrate { output.vibrate(WARNING_VIBRATION_MS) }
      }
      is TimerSignal.CountdownBeep -> play(ToneGenerator.TONE_PROP_BEEP, COUNTDOWN_TONE_MS)
      is TimerSignal.Finished -> {
        play(ToneGenerator.TONE_PROP_ACK, FINISH_TONE_MS)
        vibrate { output.vibrate(FINISH_PATTERN) }
      }
    }
  }

  private fun play(type: Int, durationMs: Int) = attempt("tone") { output.play(type, durationMs) }

  private fun vibrate(block: () -> Unit) = attempt("vibration", block)

  /** Logs only the type of a failure, never the signal; an [Error] still propagates. */
  private fun attempt(name: String, block: () -> Unit) {
    runCatching(block).onFailure { failure ->
      if (failure is Error) throw failure
      timerTonesLogger.warning("Timer $name failed: ${failure::class.java.simpleName}")
    }
  }

  private companion object {
    const val PHASE_TONE_MS = 400
    const val PHASE_VIBRATION_MS = 400L
    const val WARNING_TONE_MS = 150
    const val WARNING_VIBRATION_MS = 100L
    const val COUNTDOWN_TONE_MS = 100
    const val FINISH_TONE_MS = 800
    val FINISH_PATTERN = longArrayOf(0L, 300L, 150L, 300L)
  }
}

/**
 * Output of the device. The player is created by the first tone, not with the timer: the audio
 * system may be unable to give one, and the timer must work without sound. A player that failed is
 * released and the next tone creates a new one, so each tone makes one attempt. Not synchronized:
 * all signals come from the timer dispatcher.
 */
internal class AndroidToneOutput(context: Context, private val players: TonePlayerFactory) :
  ToneOutput {
  private var player: TonePlayer? = null
  private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator

  override fun play(type: Int, durationMs: Int) {
    var started = false
    try {
      val current = player ?: players.create().also { player = it }
      started = current.startTone(type, durationMs)
    } finally {
      if (!started) dropPlayer()
    }
    check(started) { "The tone did not start" }
  }

  private fun dropPlayer() {
    val broken = player
    player = null
    broken?.release()
  }

  override fun vibrate(durationMs: Long) {
    // #72 declares VIBRATE in the app manifest; this library must not declare it itself.
    @SuppressLint("MissingPermission")
    vibrator.vibrate(VibrationEffect.createOneShot(durationMs, VibrationEffect.DEFAULT_AMPLITUDE))
  }

  override fun vibrate(pattern: LongArray) {
    // #72 declares VIBRATE in the app manifest; this library must not declare it itself.
    @SuppressLint("MissingPermission")
    vibrator.vibrate(VibrationEffect.createWaveform(pattern, NO_REPEAT))
  }

  private companion object {
    const val NO_REPEAT = -1
  }
}

/** [TonePlayer] over the [ToneGenerator] of the platform, whose constructor may throw. */
internal class AndroidTonePlayer : TonePlayer {
  private val generator = ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME)

  override fun startTone(type: Int, durationMs: Int): Boolean =
    generator.startTone(type, durationMs)

  override fun release() = generator.release()

  private companion object {
    const val TONE_VOLUME = 100
  }
}
