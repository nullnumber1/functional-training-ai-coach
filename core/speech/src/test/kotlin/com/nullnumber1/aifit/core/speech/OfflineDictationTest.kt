package com.nullnumber1.aifit.core.speech

import com.nullnumber1.aifit.core.speech.DictationFailure.Microphone
import com.nullnumber1.aifit.core.speech.DictationFailure.ModelMissing
import com.nullnumber1.aifit.core.speech.DictationFailure.NoSpeech
import com.nullnumber1.aifit.core.speech.DictationFailure.Recognition
import com.nullnumber1.aifit.core.speech.DictationState.Failed
import com.nullnumber1.aifit.core.speech.DictationState.Idle
import com.nullnumber1.aifit.core.speech.DictationState.Recognized
import com.nullnumber1.aifit.core.speech.DictationState.Recognizing
import com.nullnumber1.aifit.core.speech.DictationState.Recording
import com.nullnumber1.aifit.core.speech.SpeechModelState.NotInstalled
import com.nullnumber1.aifit.core.speech.SpeechModelState.Ready
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit.SECONDS
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private val MODEL_DIR = File("model")
private const val WAIT_SECONDS = 5L

private class FakeModels(initial: SpeechModelState) : SpeechModelManager {
  private val mutable = MutableStateFlow(initial)
  override val state = mutable.asStateFlow()

  override suspend fun download() = Unit

  override suspend fun delete() = Unit

  fun publish(value: SpeechModelState) {
    mutable.value = value
  }
}

private class FakeAudio(var chunks: List<FloatArray> = listOf(floatArrayOf(0.1f, 0.2f, 0.3f))) :
  AudioSource {
  var failure: Exception? = null
  var readFailure: Exception? = null
  var opens = 0
    private set

  var capture: FakeCapture? = null
    private set

  override fun open(): AudioCapture {
    opens++
    failure?.let { throw it }
    return FakeCapture(chunks, readFailure).also { capture = it }
  }
}

private class FakeCapture(
  chunks: List<FloatArray>,
  private val readFailure: Exception? = null,
) : AudioCapture {
  private val remaining = ArrayDeque(chunks)
  var closes = 0
    private set

  var stops = 0
    private set

  override fun read(): FloatArray? {
    readFailure?.let { throw it }
    return remaining.removeFirstOrNull()
  }

  override fun stopRecording() {
    stops++
  }

  override fun release() {
    closes++
  }
}

private class FakeRecognizer(var output: String = "ok") : Recognizer {
  var failure: Exception? = null
  var calls = 0
    private set

  var samples: FloatArray? = null
    private set

  var closes = 0
    private set

  override fun recognize(samples: FloatArray): String {
    calls++
    this.samples = samples
    failure?.let { throw it }
    return output
  }

  override fun close() {
    closes++
  }
}

/** A recognizer whose decode can be held open from the test thread. */
private class GateRecognizer(private val output: String = "late") : Recognizer {
  val entered = CountDownLatch(1)
  val release = CountDownLatch(1)
  val finished = CountDownLatch(1)
  val closed = CountDownLatch(1)
  var closes = 0
    private set

  var closedWhileDecoding = false
    private set

  private val decoding = AtomicBoolean(false)

  override fun recognize(samples: FloatArray): String {
    decoding.set(true)
    entered.countDown()
    try {
      release.await()
      return output
    } finally {
      decoding.set(false)
      finished.countDown()
    }
  }

  override fun close() {
    if (decoding.get()) closedWhileDecoding = true
    closes++
    closed.countDown()
  }
}

private class FakeFactory(private val recognizer: Recognizer) : (File) -> Recognizer {
  var calls = 0
    private set

  var dir: File? = null
    private set

  override fun invoke(value: File): Recognizer {
    calls++
    dir = value
    return recognizer
  }
}

/** A factory held open from the test thread; commands must not wait for it. */
private class BlockingFactory(
  private val recognizer: Recognizer,
  private val entered: CountDownLatch,
  private val release: CountDownLatch,
) : (File) -> Recognizer {
  override fun invoke(value: File): Recognizer {
    entered.countDown()
    release.await()
    return recognizer
  }
}

private class Harness(
  val models: FakeModels,
  val audio: FakeAudio,
  val factory: FakeFactory,
  val dictation: OfflineDictation,
)

private fun TestScope.harness(
  installed: Boolean = true,
  chunks: List<FloatArray> = listOf(floatArrayOf(0.1f, 0.2f, 0.3f)),
  recognizer: Recognizer = FakeRecognizer(),
  recognitionDispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
): Harness {
  val models = FakeModels(if (installed) Ready(1L) else NotInstalled(1L))
  val audio = FakeAudio(chunks)
  val factory = FakeFactory(recognizer)
  val dictation =
    OfflineDictation(
      models = models,
      audio = audio,
      recognizerFactory = factory,
      modelDir = MODEL_DIR,
      scope = backgroundScope,
      clock = { testScheduler.currentTime },
      recognitionDispatcher = recognitionDispatcher,
    )
  return Harness(models, audio, factory, dictation)
}

private fun TestScope.runCurrent() = testScheduler.runCurrent()

class OfflineDictationTest {
  @Test
  fun `missing model fails on start and reset returns to idle`() =
    runTest(StandardTestDispatcher()) {
      val h = harness(installed = false)

      h.dictation.start()
      assertEquals(Failed(ModelMissing), h.dictation.state.value)
      assertEquals(0, h.audio.opens)
      h.dictation.reset()
      assertEquals(Idle, h.dictation.state.value)
    }

  @Test
  fun `stop recognizes trimmed text from the recorded chunks`() =
    runTest(StandardTestDispatcher()) {
      val recognizer = FakeRecognizer("  Присед 80 кг.  ")
      val h =
        harness(
          recognizer = recognizer,
          chunks = listOf(floatArrayOf(0.1f, 0.2f), floatArrayOf(0.3f), floatArrayOf(-0.4f)),
        )

      h.dictation.start()
      assertEquals(Recording(0), h.dictation.state.value)
      runCurrent()
      assertEquals(Recording(0), h.dictation.state.value)
      h.dictation.stop()
      assertEquals(Recognizing, h.dictation.state.value)
      runCurrent()
      assertEquals(Recognized("Присед 80 кг."), h.dictation.state.value)
      assertContentEquals(floatArrayOf(0.1f, 0.2f, 0.3f, -0.4f), recognizer.samples)
      assertEquals(MODEL_DIR, h.factory.dir)
      assertEquals(1, h.factory.calls)
      assertEquals(1, checkNotNull(h.audio.capture).closes)
    }

  @Test
  fun `short phrase is recognized before a full buffer is read`() =
    runTest(StandardTestDispatcher()) {
      val recognizer = FakeRecognizer("Присед")
      val h = harness(recognizer = recognizer, chunks = listOf(floatArrayOf(0.1f, 0.2f)))

      // Stop before the reader coroutine runs: the pending chunk is the whole recording.
      h.dictation.start()
      h.dictation.stop()
      runCurrent()

      assertEquals(Recognized("Присед"), h.dictation.state.value)
      assertContentEquals(floatArrayOf(0.1f, 0.2f), recognizer.samples)
    }

  @Test
  fun `microphone is released only after a blocked read returns`() =
    runTest(StandardTestDispatcher()) {
      val entered = CountDownLatch(1)
      val resume = CountDownLatch(1)
      val released = CountDownLatch(1)
      val recognized = CountDownLatch(1)
      val delivered = AtomicBoolean(false)
      val reading = AtomicBoolean(false)
      var releasedWhileReading = false
      val audio =
        object : AudioSource {
          override fun open(): AudioCapture =
            object : AudioCapture {
              override fun read(): FloatArray? {
                if (!delivered.compareAndSet(false, true)) return null
                reading.set(true)
                entered.countDown()
                resume.await()
                reading.set(false)
                return floatArrayOf(0.1f)
              }

              override fun stopRecording() {
                resume.countDown()
              }

              override fun release() {
                releasedWhileReading = reading.get()
                released.countDown()
              }
            }
        }
      val dictation =
        OfflineDictation(
          models = FakeModels(Ready(1L)),
          audio = audio,
          recognizerFactory = { FakeRecognizer("ok") },
          modelDir = MODEL_DIR,
          scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
          clock = { testScheduler.currentTime },
          recognitionDispatcher = Dispatchers.Default,
        )
      backgroundScope.launch(Dispatchers.Default) {
        dictation.state.first { it is Recognized }
        recognized.countDown()
      }

      dictation.start()
      assertTrue(entered.await(WAIT_SECONDS, SECONDS))
      dictation.stop()
      assertTrue(released.await(WAIT_SECONDS, SECONDS))
      assertTrue(recognized.await(WAIT_SECONDS, SECONDS))

      assertFalse(releasedWhileReading)
      assertEquals(Recognized("ok"), dictation.state.value)
    }

  @Test
  fun `blank recognition fails with no speech`() =
    runTest(StandardTestDispatcher()) {
      val h = harness(recognizer = FakeRecognizer(" "))

      h.dictation.start()
      h.dictation.stop()
      runCurrent()
      assertEquals(Failed(NoSpeech), h.dictation.state.value)
      h.dictation.reset()
      assertEquals(Idle, h.dictation.state.value)
    }

  @Test
  fun `engine failure fails with recognition`() =
    runTest(StandardTestDispatcher()) {
      val recognizer = FakeRecognizer().apply { failure = IllegalStateException("engine") }
      val h = harness(recognizer = recognizer)

      h.dictation.start()
      h.dictation.stop()
      runCurrent()
      assertEquals(Failed(Recognition), h.dictation.state.value)
    }

  @Test
  fun `microphone errors fail with microphone`() =
    runTest(StandardTestDispatcher()) {
      for (failure in listOf(SecurityException(), IllegalStateException("uninitialized"))) {
        val h = harness()
        h.audio.failure = failure
        h.dictation.start()
        assertEquals(Failed(Microphone), h.dictation.state.value)
        assertEquals(1, h.audio.opens)
      }
    }

  @Test
  fun `audio read failure fails with microphone`() =
    runTest(StandardTestDispatcher()) {
      val h = harness()
      h.audio.readFailure = IllegalStateException("dead object")

      h.dictation.start()
      runCurrent()

      assertEquals(Failed(Microphone), h.dictation.state.value)
      assertEquals(1, checkNotNull(h.audio.capture).closes)
    }

  @Test
  fun `recording publishes elapsed time and stops itself at 120 seconds`() =
    runTest(StandardTestDispatcher()) {
      val recognizer = FakeRecognizer()
      val h = harness(recognizer = recognizer)

      h.dictation.start()
      testScheduler.advanceTimeBy(100)
      testScheduler.runCurrent()
      assertEquals(Recording(100), h.dictation.state.value)
      testScheduler.advanceTimeBy(121_000)
      testScheduler.runCurrent()

      assertEquals(Recognized("ok"), h.dictation.state.value)
      assertEquals(1, recognizer.calls)
      assertEquals(1, checkNotNull(h.audio.capture).closes)
    }

  @Test
  fun `start while recording is ignored`() =
    runTest(StandardTestDispatcher()) {
      val h = harness()

      h.dictation.start()
      h.dictation.start()
      assertEquals(Recording(0), h.dictation.state.value)
      assertEquals(1, h.audio.opens)
    }

  @Test
  fun `cancel while recognizing drops a result produced after cancel`() =
    runTest(StandardTestDispatcher()) {
      val recognizer = GateRecognizer("late")
      val h = harness(recognizer = recognizer, recognitionDispatcher = Dispatchers.Default)

      h.dictation.start()
      h.dictation.stop()
      assertEquals(Recognizing, h.dictation.state.value)
      runCurrent()
      assertTrue(recognizer.entered.await(WAIT_SECONDS, SECONDS))

      h.dictation.cancel()
      assertEquals(Idle, h.dictation.state.value)
      try {
        recognizer.release.countDown()
        assertTrue(recognizer.finished.await(WAIT_SECONDS, SECONDS))
        runCurrent()
        assertEquals(Idle, h.dictation.state.value)
      } finally {
        recognizer.release.countDown()
      }
      assertEquals(1, h.factory.calls)
    }

  @Test
  fun `model removed during recognition closes the recognizer after decoding`() =
    runTest(StandardTestDispatcher()) {
      val recognizer = GateRecognizer()
      val h = harness(recognizer = recognizer, recognitionDispatcher = Dispatchers.Default)
      // Recognition runs on Default, so wait on the published state, not on the test dispatcher.
      val published = CountDownLatch(1)
      backgroundScope.launch(Dispatchers.Default) {
        h.dictation.state.first { it is Recognized }
        published.countDown()
      }

      h.dictation.start()
      runCurrent()
      h.dictation.stop()
      assertTrue(recognizer.entered.await(WAIT_SECONDS, SECONDS))

      h.models.publish(NotInstalled(1L))
      runCurrent()
      assertEquals(0, recognizer.closes)
      try {
        recognizer.release.countDown()
        assertTrue(recognizer.closed.await(WAIT_SECONDS, SECONDS))
        assertTrue(published.await(WAIT_SECONDS, SECONDS))
        assertEquals(1, recognizer.closes)
        assertFalse(recognizer.closedWhileDecoding)
        assertEquals(Recognized("late"), h.dictation.state.value)
      } finally {
        recognizer.release.countDown()
      }
      h.dictation.reset()
      h.dictation.start()
      assertEquals(Failed(ModelMissing), h.dictation.state.value)
    }

  @Test
  fun `slow recognizer factory does not block cancel`() =
    runTest(StandardTestDispatcher()) {
      val entered = CountDownLatch(1)
      val release = CountDownLatch(1)
      val models = FakeModels(Ready(1L))
      val audio = FakeAudio()
      val factory = BlockingFactory(FakeRecognizer(), entered, release)
      val dictation =
        OfflineDictation(
          models = models,
          audio = audio,
          recognizerFactory = factory,
          modelDir = MODEL_DIR,
          scope = backgroundScope,
          clock = { testScheduler.currentTime },
          recognitionDispatcher = Dispatchers.Default,
        )
      dictation.start()
      dictation.stop()
      runCurrent()
      assertTrue(entered.await(WAIT_SECONDS, SECONDS))
      val cancelled = CountDownLatch(1)
      try {
        backgroundScope.launch(Dispatchers.Default) {
          dictation.cancel()
          cancelled.countDown()
        }
        assertTrue(cancelled.await(WAIT_SECONDS, SECONDS))
        assertEquals(Idle, dictation.state.value)
      } finally {
        release.countDown()
      }
    }

  @Test
  fun `removing the model closes the recognizer and blocks the next start`() =
    runTest(StandardTestDispatcher()) {
      val recognizer = FakeRecognizer()
      val h = harness(recognizer = recognizer)

      h.dictation.start()
      h.dictation.stop()
      runCurrent()
      assertEquals(Recognized("ok"), h.dictation.state.value)
      assertEquals(1, h.factory.calls)
      h.models.publish(NotInstalled(1L))
      runCurrent()
      assertEquals(1, recognizer.closes)
      h.dictation.reset()
      h.dictation.start()
      assertEquals(Failed(ModelMissing), h.dictation.state.value)
      assertEquals(1, h.factory.calls)
    }
}
