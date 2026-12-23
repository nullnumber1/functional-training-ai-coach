package com.nullnumber1.aifit.features.checkin.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.model.history.BodyArea
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.features.checkin.CheckinReducer
import com.nullnumber1.aifit.features.checkin.CheckinUiState
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class CheckinViewModelTest {

  private val dispatcher = StandardTestDispatcher()

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `no duration does not generate`() =
    runTest(dispatcher) {
      val generator = FakeGenerator(GenerationOutcome.Generated("w1"))
      val viewModel = CheckinViewModel(generator)
      viewModel.generate()
      advanceUntilIdle()
      assertTrue(generator.calls.isEmpty())
      assertEquals(CheckinUiState(), viewModel.state.value.form)
      assertFalse(viewModel.state.value.generating)
    }

  @Test
  fun `partner flag is off by default and is saved across process death`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(FakeGenerator(), savedState = handle)
      runCurrent()
      assertFalse(first.state.value.form.withPartner)

      first.onEvent(CheckinReducer.Event.PartnerToggled)
      assertTrue(first.state.value.form.withPartner)
      assertEquals(true, handle.get<Boolean>("withPartner"))

      val second = CheckinViewModel(FakeGenerator(), savedState = handle)
      runCurrent()
      assertTrue(second.state.value.form.withPartner)
    }

  @Test
  fun `a turned on partner flag reaches the generated checkin`() =
    runTest(dispatcher) {
      val generator = FakeGenerator(GenerationOutcome.Generated("w1"))
      val viewModel = CheckinViewModel(generator)
      runCurrent()
      viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      viewModel.onEvent(CheckinReducer.Event.PartnerToggled)
      viewModel.generate()
      advanceUntilIdle()

      assertEquals(
        listOf<Checkin?>(Checkin(40, null, emptyList(), null, withPartner = true)),
        generator.calls,
      )
    }

  @Test
  fun `fields reach generator and blank note becomes null`() =
    runTest(dispatcher) {
      val generator = FakeGenerator(GenerationOutcome.Generated("w1"))
      val viewModel = CheckinViewModel(generator)
      runCurrent() // options load before the place is known
      viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      viewModel.onEvent(CheckinReducer.Event.EnergySelected(4))
      viewModel.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.LowerBack))
      viewModel.onEvent(CheckinReducer.Event.NoteChanged("   "))
      viewModel.generate()
      advanceUntilIdle()
      val expectedCalls: List<Checkin?> = listOf(Checkin(40, 4, listOf(BodyArea.LowerBack), null))
      assertEquals(expectedCalls, generator.calls)
      viewModel.events.test {
        assertEquals(CheckinEvent.OpenPreview("w1"), awaitItem())
      }
      assertFalse(viewModel.state.value.generating)
    }

  @Test
  fun `non blank note is passed through`() =
    runTest(dispatcher) {
      val generator = FakeGenerator(GenerationOutcome.Generated("w2"))
      val viewModel = CheckinViewModel(generator)
      runCurrent() // options load before the place is known
      viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.LONG_MINUTES))
      viewModel.onEvent(CheckinReducer.Event.NoteChanged("Rack is busy"))
      viewModel.generate()
      advanceUntilIdle()
      val expectedCalls: List<Checkin?> = listOf(Checkin(60, null, emptyList(), "Rack is busy"))
      assertEquals(expectedCalls, generator.calls)
    }

  @Test
  fun `generator exception becomes server error and clears progress`() =
    runTest(dispatcher) {
      val generator =
        FakeGenerator().apply { failure = java.io.IOException("synthetic transport failure") }
      val viewModel = CheckinViewModel(generator)
      runCurrent() // options load before the place is known
      viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      viewModel.generate()
      advanceUntilIdle()
      assertFalse(viewModel.state.value.generating)
      assertEquals(GenerationErrorKind.Server, viewModel.state.value.error)
    }

  @Test
  fun `failure sets error and retry repeats the same checkin`() =
    runTest(dispatcher) {
      val generator =
        FakeGenerator(
          GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()),
          GenerationOutcome.Generated("retried"),
        )
      val viewModel = CheckinViewModel(generator)
      runCurrent() // options load before the place is known
      viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      viewModel.generate()
      advanceUntilIdle()
      assertEquals(GenerationErrorKind.Offline, viewModel.state.value.error)
      assertFalse(viewModel.state.value.generating)

      viewModel.retry()
      advanceUntilIdle()
      assertEquals(2, generator.calls.size)
      assertEquals(generator.calls.first(), generator.calls.last())
      viewModel.events.test {
        assertEquals(CheckinEvent.OpenPreview("retried"), awaitItem())
      }
      assertNull(viewModel.state.value.error)
    }

  @Test
  fun `dictation starts on the first tap and appends recognition to the note`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val viewModel = CheckinViewModel(FakeGenerator(), dictation = dictation)
      advanceUntilIdle()
      assertEquals(DictationButtonState.Idle, viewModel.state.value.dictationButton)

      viewModel.onEvent(CheckinReducer.Event.NoteChanged("was"))
      viewModel.onDictate()
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)
      assertEquals(DictationButtonState.Recording, viewModel.state.value.dictationButton)

      viewModel.onDictate()
      advanceUntilIdle()
      assertEquals(listOf("start", "stop"), dictation.commands)
      assertEquals(DictationButtonState.Busy, viewModel.state.value.dictationButton)

      dictation.publish(DictationState.Recognized("text"))
      advanceUntilIdle()
      assertEquals("was text", viewModel.state.value.form.note)
      assertEquals(listOf("start", "stop", "reset"), dictation.commands)
    }

  @Test
  fun `missing model reports a one-shot message and keeps the note`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val viewModel = CheckinViewModel(FakeGenerator(), dictation = dictation)
      advanceUntilIdle()
      viewModel.onEvent(CheckinReducer.Event.NoteChanged("was"))
      viewModel.onDictate()
      advanceUntilIdle()

      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()

      assertEquals("was", viewModel.state.value.form.note)
      assertTrue(viewModel.state.value.modelDownloadDialog)
      assertEquals(listOf("start", "reset"), dictation.commands)
      // The dialog already explains the missing model: no snackbar on top of it.
      viewModel.messageEvents.test { expectNoEvents() }
    }

  @Test
  fun `speech and recognition failures report one-shot messages`() =
    runTest(dispatcher) {
      val cases =
        listOf(
          DictationFailure.Microphone to CheckinMessage.Microphone,
          DictationFailure.NoSpeech to CheckinMessage.NoSpeech,
          DictationFailure.Recognition to CheckinMessage.RecognitionFailed,
        )
      cases.forEach { (reason, message) ->
        val dictation = FakeDictation()
        val viewModel = CheckinViewModel(FakeGenerator(), dictation = dictation)
        advanceUntilIdle()
        viewModel.onDictate()
        advanceUntilIdle()

        dictation.publish(DictationState.Failed(reason))
        advanceUntilIdle()

        assertEquals(listOf("start", "reset"), dictation.commands)
        viewModel.messageEvents.test {
          assertEquals(message, awaitItem())
          cancelAndIgnoreRemainingEvents()
        }
      }
    }

  @Test
  fun `no dictation collaborator means no button and no taps`() =
    runTest(dispatcher) {
      val viewModel = CheckinViewModel(FakeGenerator())
      advanceUntilIdle()

      assertNull(viewModel.state.value.dictationButton)
      viewModel.onDictate()
      advanceUntilIdle()
      assertEquals(CheckinScreenModel(), viewModel.state.value)
    }

  @Test
  fun `leaving the screen does not abort a model download`() =
    runTest(dispatcher) {
      val resumed = CompletableDeferred<Unit>()
      var cancelled = false
      val models =
        object : SpeechModelManager by FakeSpeechModels() {
          override suspend fun download() {
            try {
              resumed.await()
            } finally {
              cancelled = true
            }
          }
        }
      val viewModel = CheckinViewModel(FakeGenerator(), null, models, appScope = this)
      viewModel.downloadModel()
      advanceUntilIdle()
      assertFalse(cancelled)

      val store = ViewModelStore().apply { put("checkin", viewModel) }
      store.clear()
      advanceUntilIdle()
      assertFalse(cancelled)

      resumed.complete(Unit)
      advanceUntilIdle()
      assertTrue(cancelled)
      SpeechDownloads.cancel(models)
    }

  @Test
  fun `download progress is shown and a failed download reports a retryable message`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val models = FakeSpeechModels()
      val viewModel = CheckinViewModel(FakeGenerator(), dictation, models, appScope = this)
      advanceUntilIdle()

      viewModel.downloadModel()
      advanceUntilIdle()
      assertEquals(1, models.downloads)
      SpeechDownloads.cancel(models)

      models.publish(SpeechModelState.WaitingForConnection(167_000_000L))
      advanceUntilIdle()
      assertTrue(viewModel.state.value.modelWaiting)
      assertEquals(DictationButtonState.Idle, viewModel.state.value.dictationButton)

      models.publish(SpeechModelState.Downloading(45_000_000L, 167_000_000L))
      advanceUntilIdle()
      assertFalse(viewModel.state.value.modelWaiting)
      assertEquals(45 to 167, viewModel.state.value.modelDownloadMb)
      assertEquals(DictationButtonState.Busy, viewModel.state.value.dictationButton)
      viewModel.onDictate()
      assertEquals(emptyList<String>(), dictation.commands)

      models.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
      advanceUntilIdle()
      assertNull(viewModel.state.value.modelDownloadMb)
      assertEquals(DictationButtonState.Idle, viewModel.state.value.dictationButton)
      viewModel.messageEvents.test {
        assertEquals(CheckinMessage.ModelDownloadFailed, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `an over long note is cut before it reaches saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(FakeGenerator(), savedState = handle)
      first.onEvent(CheckinReducer.Event.NoteChanged("x".repeat(2_001)))

      assertEquals(2_000, first.state.value.form.note.length)
      assertEquals(2_000, handle.get<String>("note")?.length)

      val second = CheckinViewModel(FakeGenerator(), savedState = handle)
      assertEquals(2_000, second.state.value.form.note.length)
    }

  @Test
  fun `an inherited oversized note is shrunk in saved state on restore`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle().apply { set("note", "x".repeat(2_001)) }

      val viewModel = CheckinViewModel(FakeGenerator(), savedState = handle)

      assertEquals(2_000, viewModel.state.value.form.note.length)
      assertEquals(2_000, handle.get<String>("note")?.length)
    }

  @Test
  fun `form survives a recreated view model with the same saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val longNote = "dictated note. ".repeat(57)
      val first = CheckinViewModel(FakeGenerator(), savedState = handle)
      runCurrent() // options load before the place is known
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
      first.onEvent(CheckinReducer.Event.EnergySelected(4))
      first.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.LowerBack))
      first.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.Knees))
      first.onEvent(CheckinReducer.Event.NoteChanged(longNote))

      val second = CheckinViewModel(FakeGenerator(), savedState = handle)
      runCurrent() // options load before the place is known

      assertEquals(
        CheckinUiState(
          minutes = CheckinUiState.SHORT_MINUTES,
          energy = 4,
          soreAreas = setOf(BodyArea.LowerBack, BodyArea.Knees),
          note = longNote,
        ),
        second.state.value.form,
      )
    }

  @Test
  fun `restored valid form can be retried with the same checkin`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = CheckinViewModel(FakeGenerator(), savedState = handle)
      first.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.LONG_MINUTES))
      first.onEvent(CheckinReducer.Event.EnergySelected(3))
      first.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.Neck))
      first.onEvent(CheckinReducer.Event.NoteChanged("Sore neck"))
      // Process death keeps only the bundle-backed values of the handle.
      val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })
      val generator = FakeGenerator(GenerationOutcome.Generated("restored-retry"))
      val second = CheckinViewModel(generator, savedState = restoredHandle)
      runCurrent() // options load before the place is known

      second.retry()
      advanceUntilIdle()

      assertEquals(
        listOf<Checkin?>(Checkin(60, 3, listOf(BodyArea.Neck), "Sore neck")),
        generator.calls,
      )
      second.events.test {
        assertEquals(CheckinEvent.OpenPreview("restored-retry"), awaitItem())
      }
    }

  @Test
  fun `empty saved state keeps the default form`() =
    runTest(dispatcher) {
      val generator = FakeGenerator(GenerationOutcome.Generated("unused"))
      val viewModel = CheckinViewModel(generator, savedState = SavedStateHandle())
      runCurrent() // options load before the place is known

      assertEquals(CheckinUiState(), viewModel.state.value.form)
      viewModel.retry()
      advanceUntilIdle()
      assertTrue(generator.calls.isEmpty())
    }

  @Test
  fun `cancel aborts the generator, keeps the draft and allows a new generation`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator =
        FakeGenerator(GenerationOutcome.Generated("aborted")).apply { this.gate = gate }
      val handle = SavedStateHandle()
      val viewModel = CheckinViewModel(generator, savedState = handle)
      runCurrent() // options load before the place is known
      fill(viewModel)
      val form = viewModel.state.value.form
      val saved = handle.keys().associateWith { handle.get<Any>(it) }

      viewModel.generate()
      runCurrent()
      assertTrue(viewModel.state.value.generating)
      advanceTimeBy(10_001L)
      runCurrent()
      assertTrue(viewModel.state.value.lateGenerating)

      viewModel.cancel()
      runCurrent()
      val cancelled = viewModel.state.value
      assertFalse(cancelled.generating)
      assertFalse(cancelled.lateGenerating)
      assertNull(cancelled.error)
      assertTrue(generator.cancelled)
      assertEquals(form, cancelled.form)
      assertEquals(saved, handle.keys().associateWith { handle.get<Any>(it) })

      gate.complete(Unit)
      advanceTimeBy(20_000L)
      viewModel.events.test { expectNoEvents() }

      generator.gate = null
      viewModel.generate()
      advanceUntilIdle()
      viewModel.events.test { assertEquals(CheckinEvent.OpenPreview("aborted"), awaitItem()) }
      assertFalse(viewModel.state.value.generating)
    }

  @Test
  fun `late caption appears after ten seconds and clears on a generated answer`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator = FakeGenerator(GenerationOutcome.Generated("late")).apply { this.gate = gate }
      val viewModel = fill(CheckinViewModel(generator))
      runCurrent() // options load before the place is known

      viewModel.generate()
      runCurrent()
      val early = viewModel.state.value
      assertTrue(early.generating)
      assertFalse(early.lateGenerating)
      assertEquals(
        WorkoutStreamProgress(WorkoutStreamStage.Connecting),
        early.generationProgress,
      )
      assertEquals(0, early.generationElapsedSeconds)

      // One millisecond past each tick keeps the test off the scheduler's exact-boundary edge.
      repeat(9) {
        advanceTimeBy(1_001L)
        assertEquals(it + 1, viewModel.state.value.generationElapsedSeconds)
      }
      assertFalse(viewModel.state.value.lateGenerating)
      advanceTimeBy(1_001L)
      val atTen = viewModel.state.value
      assertEquals(10, atTen.generationElapsedSeconds)
      assertTrue(atTen.lateGenerating)

      gate.complete(Unit)
      advanceUntilIdle()
      val done = viewModel.state.value
      assertFalse(done.generating)
      assertFalse(done.lateGenerating)
      assertNull(done.generationProgress)
      assertNull(done.generationElapsedSeconds)
    }

  @Test
  fun `generator progress events reach the screen state one by one`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val events = Channel<WorkoutStreamProgress>(capacity = 8)
      val generator =
        FakeGenerator(GenerationOutcome.Generated("streamed")).apply {
          this.gate = gate
          onRun = { onProgress -> for (event in events) onProgress(event) }
        }
      val viewModel = fill(CheckinViewModel(generator))
      runCurrent() // options load before the place is known

      viewModel.generate()
      runCurrent()
      assertEquals(
        WorkoutStreamProgress(WorkoutStreamStage.Connecting),
        viewModel.state.value.generationProgress,
      )
      gate.complete(Unit)

      val steps =
        listOf(
          WorkoutStreamProgress(WorkoutStreamStage.Receiving, 120, 0),
          WorkoutStreamProgress(WorkoutStreamStage.Receiving, 540, 2),
          WorkoutStreamProgress(WorkoutStreamStage.Validating, 540, 2),
        )
      steps.forEach { step ->
        events.send(step)
        runCurrent()
        assertEquals(step, viewModel.state.value.generationProgress)
      }

      events.close()
      advanceUntilIdle()
      assertNull(viewModel.state.value.generationProgress)
      assertNull(viewModel.state.value.generationElapsedSeconds)
      viewModel.events.test { assertEquals(CheckinEvent.OpenPreview("streamed"), awaitItem()) }
    }

  @Test
  fun `cancel clears streaming progress and stops the timer`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator =
        FakeGenerator(GenerationOutcome.Generated("aborted")).apply { this.gate = gate }
      val viewModel = fill(CheckinViewModel(generator))
      runCurrent() // options load before the place is known

      viewModel.generate()
      runCurrent()
      assertEquals(0, viewModel.state.value.generationElapsedSeconds)
      viewModel.cancel()
      runCurrent()
      val cancelled = viewModel.state.value
      assertFalse(cancelled.generating)
      assertFalse(cancelled.lateGenerating)
      assertNull(cancelled.generationProgress)
      assertNull(cancelled.generationElapsedSeconds)
      advanceTimeBy(15_000L)
      assertEquals(cancelled, viewModel.state.value)

      gate.complete(Unit)
      advanceUntilIdle()
      viewModel.events.test { expectNoEvents() }
    }

  @Test
  fun `late caption clears on failure and on not configured`() =
    runTest(dispatcher) {
      listOf(
          GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()) to
            GenerationErrorKind.Offline,
          GenerationOutcome.NotConfigured to GenerationErrorKind.NotConfigured,
        )
        .forEach { (outcome, expectedError) ->
          val gate = CompletableDeferred<Unit>()
          val generator = FakeGenerator(outcome).apply { this.gate = gate }
          val viewModel = fill(CheckinViewModel(generator))
          runCurrent() // options load before the place is known
          viewModel.generate()
          runCurrent()
          advanceTimeBy(10_001L)
          runCurrent()
          assertTrue(viewModel.state.value.lateGenerating)

          gate.complete(Unit)
          advanceUntilIdle()
          val finished = viewModel.state.value
          assertFalse(finished.generating)
          assertFalse(finished.lateGenerating)
          assertEquals(expectedError, finished.error)
          assertNull(finished.generationProgress)
          assertNull(finished.generationElapsedSeconds)
        }
    }

  @Test
  fun `retry restarts the late caption timer`() =
    runTest(dispatcher) {
      val firstGate = CompletableDeferred<Unit>()
      val generator =
        FakeGenerator(
            GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()),
            GenerationOutcome.Generated("retried-late"),
          )
          .apply { gate = firstGate }
      val viewModel = fill(CheckinViewModel(generator))
      runCurrent() // options load before the place is known

      viewModel.generate()
      runCurrent()
      firstGate.complete(Unit)
      advanceUntilIdle()
      assertEquals(GenerationErrorKind.Offline, viewModel.state.value.error)

      val secondGate = CompletableDeferred<Unit>()
      generator.gate = secondGate
      viewModel.retry()
      runCurrent()
      assertFalse(viewModel.state.value.lateGenerating)
      repeat(9) { advanceTimeBy(1_001L) }
      assertFalse(viewModel.state.value.lateGenerating)
      advanceTimeBy(1_001L)
      runCurrent()
      assertTrue(viewModel.state.value.lateGenerating)

      secondGate.complete(Unit)
      advanceUntilIdle()
      assertFalse(viewModel.state.value.lateGenerating)
      viewModel.events.test {
        assertEquals(CheckinEvent.OpenPreview("retried-late"), awaitItem())
      }
    }

  @Test
  fun `repeated generate and retry in flight do not start a second request`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator = FakeGenerator(GenerationOutcome.Generated("first")).apply { this.gate = gate }
      val viewModel = fill(CheckinViewModel(generator))
      runCurrent() // options load before the place is known

      viewModel.generate()
      runCurrent()
      viewModel.generate()
      viewModel.retry()
      // The request is still gated: advancing time would keep the per-second timer running.
      runCurrent()
      assertEquals(1, generator.calls.size)
      assertFalse(generator.cancelled)

      gate.complete(Unit)
      advanceUntilIdle()
      assertEquals(1, generator.calls.size)
      viewModel.events.test { assertEquals(CheckinEvent.OpenPreview("first"), awaitItem()) }
      // The first request's job was not replaced, so a later request is still cancellable.
      generator.gate = CompletableDeferred<Unit>()
      viewModel.generate()
      runCurrent()
      viewModel.cancel()
      runCurrent()
      assertTrue(generator.cancelled)
    }

  @Test
  fun `dismissing the error keeps the draft and retry repeats the same checkin`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val generator =
        FakeGenerator(
          GenerationOutcome.Failed(AiFailureKind.Offline, emptyList()),
          GenerationOutcome.Generated("after-dismiss"),
        )
      val viewModel = CheckinViewModel(generator, savedState = handle)
      runCurrent() // options load before the place is known
      fill(viewModel)
      val form = viewModel.state.value.form
      val saved = handle.keys().associateWith { handle.get<Any>(it) }

      viewModel.generate()
      advanceUntilIdle()
      assertEquals(GenerationErrorKind.Offline, viewModel.state.value.error)

      viewModel.dismissError()
      assertNull(viewModel.state.value.error)
      assertEquals(form, viewModel.state.value.form)
      assertEquals(saved, handle.keys().associateWith { handle.get<Any>(it) })

      viewModel.retry()
      advanceUntilIdle()
      assertEquals(2, generator.calls.size)
      assertEquals(generator.calls.first(), generator.calls.last())
      viewModel.events.test {
        assertEquals(CheckinEvent.OpenPreview("after-dismiss"), awaitItem())
      }
    }

  private fun fill(viewModel: CheckinViewModel): CheckinViewModel {
    viewModel.onEvent(CheckinReducer.Event.MinutesSelected(CheckinUiState.SHORT_MINUTES))
    viewModel.onEvent(CheckinReducer.Event.EnergySelected(4))
    viewModel.onEvent(CheckinReducer.Event.AreaToggled(BodyArea.LowerBack))
    viewModel.onEvent(CheckinReducer.Event.NoteChanged("Rack is busy"))
    return viewModel
  }
}
