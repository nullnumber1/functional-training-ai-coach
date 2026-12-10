package com.nullnumber1.aifit.core.speech

import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Dictation driven by commands and a background reader. Commands mutate state on the caller; the
 * reader, the ticker and the recognizer run in [scope]. [lock] guards state and the recording
 * session, [recognizerLock] guards the native recognizer's creation and close. Every recording has
 * a generation token, so a stale tick or a late recognition result cannot stop or finish a newer
 * session. Closing a recognizer is deferred until no recognition is using it.
 */
internal class OfflineDictation(
  private val models: SpeechModelManager,
  private val audio: AudioSource,
  private val recognizerFactory: (File) -> Recognizer,
  private val modelDir: File,
  private val scope: CoroutineScope,
  private val clock: () -> Long,
  private val recognitionDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : Dictation {
  private val lock = Any()
  private val recognizerLock = Any()
  private val mutableState = MutableStateFlow<DictationState>(DictationState.Idle)
  override val state: StateFlow<DictationState> = mutableState.asStateFlow()

  private var capture: AudioCapture? = null
  private var recordJob: Job? = null
  private var tickJob: Job? = null
  private var recognitionJob: Job? = null
  // Guarded by recognizerLock.
  private var recognizer: Recognizer? = null
  private var generation = 0
  private var recognizersInFlight = 0
  private var closeRecognizerWhenIdle = false
  private var startedAt = 0L
  private var samples = FloatArray(INITIAL_CAPACITY)
  private var sampleCount = 0
  // True once stop or cancel was requested, so the reader drains its last chunk and exits.
  private var stopRequested = false

  init {
    scope.launch {
      models.state.collect { modelState ->
        if (modelState !is SpeechModelState.Ready) {
          synchronized(recognizerLock) {
            val closeNow =
              synchronized(lock) {
                if (recognizersInFlight == 0) {
                  true
                } else {
                  closeRecognizerWhenIdle = true
                  false
                }
              }
            if (closeNow) closeRecognizerLocked()
          }
        } else {
          synchronized(lock) { closeRecognizerWhenIdle = false }
        }
      }
    }
  }

  override fun start() {
    synchronized(lock) {
      if (mutableState.value != DictationState.Idle) return
      val modelMissing = models.state.value !is SpeechModelState.Ready || closeRecognizerWhenIdle
      val opened = if (modelMissing) null else openAudio()
      val failure =
        when {
          modelMissing -> DictationFailure.ModelMissing
          opened == null -> DictationFailure.Microphone
          else -> null
        }
      if (failure != null) {
        mutableState.value = DictationState.Failed(failure)
        return
      }
      val active = checkNotNull(opened)
      val token = ++generation
      capture = active
      startedAt = clock()
      sampleCount = 0
      stopRequested = false
      mutableState.value = DictationState.Recording(0)
      recordJob = scope.launch { record(active, token) }
      tickJob = scope.launch { tick(active, token) }
    }
  }

  /** Any failure to open the microphone is a [DictationFailure.Microphone], including a crash. */
  private fun openAudio(): AudioCapture? = runCatching(audio::open).getOrNull()

  override fun stop() {
    synchronized(lock) {
      if (mutableState.value !is DictationState.Recording) return
      stopLocked(generation)
    }
  }

  /**
   * Caller holds [lock] and has checked that [token] is still the active session. The reader keeps
   * ownership of the microphone until its blocked read returns; the recognition job then drains the
   * last chunks and releases the device, so stopping never truncates a short phrase.
   */
  private fun stopLocked(token: Int) {
    stopRequested = true
    capture?.stopRecording()
    tickJob?.cancel()
    tickJob = null
    val reader = recordJob
    recordJob = null
    mutableState.value = DictationState.Recognizing
    recognitionJob =
      scope.launch(recognitionDispatcher) {
        reader?.join()
        val recorded =
          synchronized(lock) {
            if (token != generation) FloatArray(0) else drainLocked()
          }
        val active =
          synchronized(lock) {
            val current = capture
            capture = null
            current
          }
        active?.release()
        recognize(recorded, token)
      }
  }

  override fun cancel() {
    synchronized(lock) {
      generation++
      stopRequested = true
      capture?.stopRecording()
      recordJob?.cancel()
      tickJob?.cancel()
      recognitionJob?.cancel()
      tickJob = null
      recognitionJob = null
      sampleCount = 0
      samples = FloatArray(INITIAL_CAPACITY)
      mutableState.value = DictationState.Idle
      releaseCaptureAfterReadLocked()
    }
  }

  override fun reset() {
    synchronized(lock) {
      if (
        mutableState.value is DictationState.Recognized ||
          mutableState.value is DictationState.Failed
      ) {
        mutableState.value = DictationState.Idle
      }
    }
  }

  private suspend fun record(active: AudioCapture, token: Int) {
    var finished = false
    while (!finished) {
      val read = runCatching(active::read)
      if (read.isFailure) {
        failMicrophone(token)
        finished = true
      } else {
        val chunk = read.getOrNull()
        if (chunk == null) {
          finished = true
        } else {
          finished =
            synchronized(lock) {
              if (token != generation || capture !== active) {
                true
              } else {
                appendLocked(chunk)
                // After stop, queued chunks are the end of the phrase; drain them all.
                stopRequested && chunk.isEmpty()
              }
            }
        }
      }
    }
  }

  /** A read error ends the recording with a microphone failure, not a silent `NoSpeech`. */
  private fun failMicrophone(token: Int) {
    synchronized(lock) {
      if (token != generation || mutableState.value !is DictationState.Recording) return
      stopRequested = true
      capture?.stopRecording()
      tickJob?.cancel()
      tickJob = null
      mutableState.value = DictationState.Failed(DictationFailure.Microphone)
      releaseCaptureAfterReadLocked()
    }
  }

  private suspend fun tick(active: AudioCapture, token: Int) {
    while (true) {
      delay(TICK_MS)
      val elapsed = clock() - startedAt
      val expired =
        synchronized(lock) {
          if (
            token != generation ||
              capture !== active ||
              mutableState.value !is DictationState.Recording
          ) {
            true
          } else {
            mutableState.value = DictationState.Recording(elapsed)
            if (elapsed >= MAX_RECORDING_MS) {
              stopLocked(token)
              true
            } else {
              false
            }
          }
        }
      if (expired) return
    }
  }

  private suspend fun recognize(samples: FloatArray, token: Int) {
    val canRun =
      synchronized(lock) {
        if (token != generation || mutableState.value !is DictationState.Recognizing) {
          false
        } else {
          recognizersInFlight++
          true
        }
      }
    if (!canRun) return
    val outcome = runCatching {
      try {
        obtainRecognizer().recognize(samples)
      } finally {
        finishRecognizerUse()
      }
    }
    synchronized(lock) {
      if (token != generation || mutableState.value !is DictationState.Recognizing) return
      outcome.fold(
        onSuccess = { text ->
          val trimmed = text.trim()
          mutableState.value =
            if (trimmed.isEmpty()) {
              DictationState.Failed(DictationFailure.NoSpeech)
            } else {
              DictationState.Recognized(trimmed)
            }
        },
        onFailure = { mutableState.value = DictationState.Failed(DictationFailure.Recognition) },
      )
    }
  }

  /**
   * The heavy factory runs under [recognizerLock], never under [lock], so commands on the main
   * thread are not blocked by the first load of the ONNX model.
   */
  private fun obtainRecognizer(): Recognizer =
    synchronized(recognizerLock) {
      val usable =
        synchronized(lock) {
          models.state.value is SpeechModelState.Ready && !closeRecognizerWhenIdle
        }
      if (!usable) throw IllegalStateException("Speech model is not ready")
      recognizer ?: recognizerFactory(modelDir).also { recognizer = it }
    }

  private fun finishRecognizerUse() {
    synchronized(recognizerLock) {
      val closeNow =
        synchronized(lock) {
          recognizersInFlight--
          recognizersInFlight == 0 && closeRecognizerWhenIdle
        }
      if (closeNow) closeRecognizerLocked()
    }
  }

  private fun appendLocked(chunk: FloatArray) {
    if (chunk.isEmpty()) return
    val required = sampleCount + chunk.size
    if (required > samples.size) {
      var capacity = samples.size
      while (capacity < required) capacity *= 2
      samples = samples.copyOf(capacity)
    }
    chunk.copyInto(samples, sampleCount)
    sampleCount = required
  }

  private fun drainLocked(): FloatArray {
    val recorded = samples.copyOf(sampleCount)
    sampleCount = 0
    samples = FloatArray(INITIAL_CAPACITY)
    return recorded
  }

  /** Caller holds [lock]. The device is freed after the reader's blocking call has returned. */
  private fun releaseCaptureAfterReadLocked() {
    val active = capture ?: return
    val reader = recordJob
    capture = null
    recordJob = null
    scope.launch {
      reader?.join()
      active.release()
    }
  }

  /** Caller holds [recognizerLock] and no recognition is using the recognizer. */
  private fun closeRecognizerLocked() {
    val current = recognizer
    recognizer = null
    current?.close()
  }

  private companion object {
    const val INITIAL_CAPACITY = 16_000
    const val TICK_MS = 100L
    const val MAX_RECORDING_MS = 120_000L
  }
}
