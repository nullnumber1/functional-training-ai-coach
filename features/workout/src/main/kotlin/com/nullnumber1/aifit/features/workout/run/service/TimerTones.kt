package com.nullnumber1.aifit.features.workout.run.service

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.VibrationEffect
import android.os.VibratorManager
import com.nullnumber1.aifit.core.timer.TimerSignal
import com.nullnumber1.aifit.core.timer.runtime.SignalSink

/** Injectable output so signal-to-tone mapping can be tested without real audio hardware. */
internal interface ToneOutput {
  fun play(type: Int, durationMs: Int)

  fun vibrate(durationMs: Long)

  fun vibrate(pattern: LongArray)
}

/**
 * Sound and vibration for timer signals. Durations are file-level constants, not literals at calls.
 */
class TimerTones internal constructor(private val output: ToneOutput) : SignalSink {
  constructor(context: Context) : this(AndroidToneOutput(context))

  override fun onSignal(signal: TimerSignal) {
    when (signal) {
      is TimerSignal.PhaseChanged -> {
        output.play(ToneGenerator.TONE_PROP_BEEP2, PHASE_TONE_MS)
        output.vibrate(PHASE_VIBRATION_MS)
      }
      is TimerSignal.ThreeSecondWarning -> {
        output.play(ToneGenerator.TONE_PROP_BEEP, WARNING_TONE_MS)
        output.vibrate(WARNING_VIBRATION_MS)
      }
      is TimerSignal.CountdownBeep -> output.play(ToneGenerator.TONE_PROP_BEEP, COUNTDOWN_TONE_MS)
      is TimerSignal.Finished -> {
        output.play(ToneGenerator.TONE_PROP_ACK, FINISH_TONE_MS)
        output.vibrate(FINISH_PATTERN)
      }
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

private class AndroidToneOutput(context: Context) : ToneOutput {
  private val generator = ToneGenerator(AudioManager.STREAM_MUSIC, TONE_VOLUME)
  private val vibrator = context.getSystemService(VibratorManager::class.java).defaultVibrator

  override fun play(type: Int, durationMs: Int) {
    generator.startTone(type, durationMs)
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
    const val TONE_VOLUME = 100
    const val NO_REPEAT = -1
  }
}
