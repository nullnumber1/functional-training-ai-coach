package com.nullnumber1.aifit.core.speech

import app.cash.turbine.test
import com.nullnumber1.aifit.core.speech.DictationFailure.ModelMissing
import com.nullnumber1.aifit.core.speech.DictationState.Failed
import com.nullnumber1.aifit.core.speech.DictationState.Idle
import com.nullnumber1.aifit.core.speech.DictationState.Recognized
import com.nullnumber1.aifit.core.speech.DictationState.Recognizing
import com.nullnumber1.aifit.core.speech.DictationState.Recording
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest

class DictationOwnerTest {
  private class FakeDictation(private val startState: DictationState = Recording(0L)) : Dictation {
    private val mutable = MutableStateFlow<DictationState>(Idle)
    override val state: StateFlow<DictationState> = mutable.asStateFlow()
    val commands = mutableListOf<String>()

    fun publish(value: DictationState) {
      mutable.value = value
    }

    override fun start() {
      commands += "start"
      publish(startState)
    }

    override fun stop() {
      commands += "stop"
      publish(Recognizing)
    }

    override fun cancel() {
      commands += "cancel"
      publish(Idle)
    }

    override fun reset() {
      commands += "reset"
      publish(Idle)
    }
  }

  @Test
  fun `idle is free foreign states are foreign and own states are own`() =
    runTest(StandardTestDispatcher()) {
      val dictation = FakeDictation()
      val owner = DictationOwner(dictation)
      owner.state.test {
        assertEquals(DictationView.Free, awaitItem())
        dictation.publish(Recording(100))
        assertEquals(DictationView.Foreign, awaitItem())
        dictation.publish(Recognized("foreign"))
        assertEquals(DictationView.Foreign, awaitItem())
        dictation.publish(Idle)
        assertEquals(DictationView.Free, awaitItem())

        owner.start()
        assertEquals(DictationView.Own(Recording(0)), awaitItem())
        dictation.stop()
        assertEquals(DictationView.Own(Recognizing), awaitItem())
        dictation.publish(Recognized("own"))
        assertEquals(DictationView.Own(Recognized("own")), awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a synchronous failure from start belongs to the owner`() =
    runTest(StandardTestDispatcher()) {
      val dictation = FakeDictation(Failed(ModelMissing))
      val owner = DictationOwner(dictation)
      owner.state.test {
        assertEquals(DictationView.Free, awaitItem())
        owner.start()
        assertEquals(DictationView.Own(Failed(ModelMissing)), awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
      assertEquals(listOf("start"), dictation.commands)
      owner.consume()
      assertEquals(listOf("start", "reset"), dictation.commands)
    }

  @Test
  fun `an external reset drops ownership and later states are foreign`() =
    runTest(StandardTestDispatcher()) {
      val dictation = FakeDictation()
      val owner = DictationOwner(dictation)
      owner.state.test {
        assertEquals(DictationView.Free, awaitItem())
        owner.start()
        assertEquals(DictationView.Own(Recording(0)), awaitItem())
        dictation.publish(Idle)
        assertEquals(DictationView.Free, awaitItem())
        dictation.publish(Recording(100))
        assertEquals(DictationView.Foreign, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
      // A claim is ignored while another screen's recording is still published.
      owner.start()
      owner.stop()
      owner.release()
      assertEquals(listOf("start"), dictation.commands)
    }

  @Test
  fun `consume frees the microphone and release leaves foreign recordings alone`() =
    runTest(StandardTestDispatcher()) {
      val dictation = FakeDictation()
      val owner = DictationOwner(dictation)
      owner.release()
      dictation.publish(Recognizing)
      owner.release()
      assertEquals(emptyList<String>(), dictation.commands)
      dictation.publish(Idle)

      owner.state.test {
        assertEquals(DictationView.Free, awaitItem())
        owner.start()
        assertEquals(DictationView.Own(Recording(0)), awaitItem())
        dictation.publish(Recognized("hi"))
        assertEquals(DictationView.Own(Recognized("hi")), awaitItem())

        owner.consume()
        assertEquals(DictationView.Free, awaitItem())
        dictation.publish(Failed(ModelMissing))
        assertEquals(DictationView.Foreign, awaitItem())
        owner.consume()
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }
      dictation.publish(Idle)
      owner.start()
      owner.release()
      owner.release()
      assertEquals(listOf("start", "reset", "start", "cancel"), dictation.commands)
    }
}
