package com.nullnumber1.aifit.features.workout.acceptance

import android.media.ToneGenerator
import android.os.Looper
import java.util.concurrent.CopyOnWriteArrayList
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** One call of the constructor of [ToneGenerator]; failed calls are counted as well. */
internal data class GeneratorRequest(
  val stream: Int,
  val volume: Int,
  val onMainThread: Boolean,
)

/** A tone that was really played by the generator with the number [generator], counted from one. */
internal data class PlayedTone(val generator: Int, val type: Int, val durationMs: Int)

/** Synthetic failure with a text that must not reach the log. */
internal class SyntheticAudioFailure : RuntimeException(AUDIO_FAILURE_DETAIL)

internal const val AUDIO_FAILURE_DETAIL = "synthetic audio failure detail"

/** The audio system of the device: it decides whether generators can be created and can play. */
internal object AudioSystem {
  val requests = CopyOnWriteArrayList<GeneratorRequest>()
  val played = CopyOnWriteArrayList<PlayedTone>()
  val released = CopyOnWriteArrayList<Int>()

  /** Gets the number of the request and says whether the generator can be created. */
  @Volatile var canCreate: (Int) -> Boolean = { true }

  /** Gets the number of the generator and answers `startTone`; it may throw as well. */
  @Volatile var canPlay: (Int) -> Boolean = { true }

  fun reset() {
    requests.clear()
    played.clear()
    released.clear()
    canCreate = { true }
    canPlay = { true }
  }

  fun create(stream: Int, volume: Int): Int {
    requests +=
      GeneratorRequest(
        stream,
        volume,
        onMainThread = Looper.myLooper() == Looper.getMainLooper(),
      )
    val number = requests.size
    if (!canCreate(number)) throw SyntheticAudioFailure()
    return number
  }

  fun start(generator: Int, type: Int, durationMs: Int): Boolean {
    val plays = generator !in released && canPlay(generator)
    if (plays) played += PlayedTone(generator, type, durationMs)
    return plays
  }
}

/** Replaces the platform generator, so the tests need neither audio hardware nor a factory. */
@Implements(ToneGenerator::class)
internal class AudioSystemShadow {
  private var number = 0

  @Implementation
  fun __constructor__(streamType: Int, volume: Int) {
    number = AudioSystem.create(streamType, volume)
  }

  @Implementation
  fun startTone(toneType: Int, durationMs: Int): Boolean =
    AudioSystem.start(number, toneType, durationMs)

  @Implementation
  fun release() {
    AudioSystem.released += number
  }
}
