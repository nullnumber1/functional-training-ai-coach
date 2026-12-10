package com.nullnumber1.aifit.core.speech

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.pm.PackageManager
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import java.util.concurrent.atomic.AtomicBoolean

/** Opens one 16 kHz mono microphone stream. Throws when the microphone cannot be used. */
internal interface AudioSource {
  fun open(): AudioCapture
}

/**
 * One open microphone. [read] blocks until a chunk is available; `null` ends the stream, and an
 * `IllegalStateException` reports a device error that ends the recording as a microphone failure.
 */
internal interface AudioCapture {
  fun read(): FloatArray?

  /** Stops the device so a blocked [read] can return. Does not free the device. */
  fun stopRecording()

  /** Frees the device. Called only after [read] has finished. */
  fun release()
}

/** [AudioSource] backed by `AudioRecord` on the microphone with 16-bit PCM at 16 kHz. */
internal class AudioRecordAudioSource(private val application: Application) : AudioSource {
  override fun open(): AudioCapture {
    if (
      application.checkSelfPermission(Manifest.permission.RECORD_AUDIO) !=
        PackageManager.PERMISSION_GRANTED
    ) {
      throw SecurityException("RECORD_AUDIO is not granted")
    }
    val bufferBytes =
      maxOf(
        AudioRecord.getMinBufferSize(SAMPLE_RATE, CHANNEL_CONFIG, ENCODING),
        SAMPLE_RATE * CHANNEL_COUNT * BYTES_PER_SAMPLE,
      )
    val record =
      // The app manifest declares RECORD_AUDIO; a library manifest must not, and the grant is
      // checked above. Lint cannot see either fact across module boundaries.
      @SuppressLint("MissingPermission")
      AudioRecord(MediaRecorder.AudioSource.MIC, SAMPLE_RATE, CHANNEL_CONFIG, ENCODING, bufferBytes)
    if (record.state != AudioRecord.STATE_INITIALIZED) {
      record.release()
      throw IllegalStateException("AudioRecord did not initialize")
    }
    runCatching(record::startRecording).onFailure { record.release() }.getOrThrow()
    // AudioRecord needs a large internal buffer, but reading it in whole seconds would drop a
    // phrase shorter than one second when the user stops. Read in 100 ms chunks instead.
    return AudioRecordCapture(record, minOf(bufferBytes / BYTES_PER_SAMPLE, CHUNK_FRAMES))
  }

  private companion object {
    const val SAMPLE_RATE = 16_000
    const val CHANNEL_CONFIG = AudioFormat.CHANNEL_IN_MONO
    const val ENCODING = AudioFormat.ENCODING_PCM_16BIT
    const val CHANNEL_COUNT = 1
    const val BYTES_PER_SAMPLE = 2
    const val CHUNK_FRAMES = SAMPLE_RATE / 10
  }
}

private class AudioRecordCapture(
  private val record: AudioRecord,
  bufferFrames: Int,
) : AudioCapture {
  private val buffer = ShortArray(bufferFrames)
  private val stopped = AtomicBoolean(false)
  private val released = AtomicBoolean(false)

  override fun read(): FloatArray? {
    if (released.get()) return null
    val read = record.read(buffer, 0, buffer.size)
    if (read < 0) throw IllegalStateException("AudioRecord read failed: $read")
    return if (read == 0) FloatArray(0)
    else FloatArray(read) { index -> buffer[index] / SHORT_RANGE }
  }

  override fun stopRecording() {
    if (!stopped.compareAndSet(false, true)) return
    try {
      record.stop()
    } catch (_: IllegalStateException) {
      // An already stopped device cannot be stopped twice; release still frees it.
    }
  }

  override fun release() {
    if (released.compareAndSet(false, true)) record.release()
  }

  private companion object {
    const val SHORT_RANGE = 32_768f
  }
}
