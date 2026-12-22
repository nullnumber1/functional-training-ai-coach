package com.nullnumber1.aifit.features.summary.vm

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModelStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.CoachJournalUpdater
import com.nullnumber1.aifit.core.ai.usecase.JournalOutcome
import com.nullnumber1.aifit.core.data.workout.WorkoutRepository
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.history.BlockRating
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.core.speech.DictationFailure
import com.nullnumber1.aifit.core.speech.DictationState
import com.nullnumber1.aifit.core.speech.SpeechDownloads
import com.nullnumber1.aifit.core.speech.SpeechModelFailure
import com.nullnumber1.aifit.core.speech.SpeechModelManager
import com.nullnumber1.aifit.core.speech.SpeechModelState
import com.nullnumber1.aifit.core.ui.component.DictationButtonState
import com.nullnumber1.aifit.core.ui.technique.BlockSheetTarget
import com.nullnumber1.aifit.features.summary.BlockSummary
import com.nullnumber1.aifit.features.summary.SummaryReducer.Event
import com.nullnumber1.aifit.features.summary.SummaryUiState
import java.io.IOException
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@OptIn(ExperimentalCoroutinesApi::class)
class SummaryViewModelTest {
  private val dispatcher = StandardTestDispatcher()
  private val appDispatcher = StandardTestDispatcher()
  private val appScope = CoroutineScope(appDispatcher)

  @Before
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @After
  fun tearDown() {
    appScope.cancel()
    Dispatchers.resetMain()
  }

  @Test
  fun `initial state comes from the stored plan with no ratings`() =
    runTest(dispatcher) {
      val viewModel = viewModel(FakeWorkouts(inProgress()))
      advanceUntilIdle()

      assertEquals(
        SummaryVmUiState.Ready(
          summary =
            SummaryUiState(
              workoutTitle = "Morning strength",
              blocks = listOf(BlockSummary(""), BlockSummary("")),
            ),
          blockKinds = listOf(BlockKind.Strength, BlockKind.Metcon),
          blockSheets =
            listOf(
              BlockSheetTarget(BlockKind.Strength, BlockFormat.Sets, emptyList()),
              BlockSheetTarget(BlockKind.Metcon, BlockFormat.ForTime, emptyList()),
            ),
        ),
        viewModel.state.value,
      )
    }

  @Test
  fun `save writes feedback with ratings and then reports Done`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = FakeWorkouts(inProgress(), log)
      val journal = journal(log)
      val viewModel = viewModel(workouts, journal)
      advanceUntilIdle()

      viewModel.onEvent(Event.EffortChanged(8))
      viewModel.onEvent(Event.BlockRatingChanged(1, BlockRating.Hard))
      viewModel.onEvent(Event.HowItWentChanged("felt strong"))
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()
      appDispatcher.scheduler.advanceUntilIdle()

      val completion = workouts.completions.single()
      assertEquals(inProgress().id, completion.id)
      assertEquals(Feedback(8, "felt strong", mapOf(1 to BlockRating.Hard)), completion.feedback)
      assertEquals(COMPLETED_AT, completion.at)
      assertEquals(listOf("write", "journal"), log)
      viewModel.events.test {
        assertEquals(SummaryNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `blank how it went is stored as null`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(inProgress())
      val viewModel = viewModel(workouts)
      advanceUntilIdle()

      viewModel.onEvent(Event.EffortChanged(5))
      viewModel.onEvent(Event.HowItWentChanged("  \n "))
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      assertNull(workouts.completions.single().feedback.howItWent)
    }

  @Test
  fun `journal runs in app scope after the screen is gone`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val viewModel = viewModel(FakeWorkouts(inProgress(), log), journal(log))
      val store = ViewModelStore().apply { put("summary", viewModel) }
      advanceUntilIdle()

      viewModel.onEvent(Event.EffortChanged(6))
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()
      assertEquals(listOf("write"), log)

      store.clear()
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(listOf("write", "journal"), log)
    }

  @Test
  fun `failed write sets saveError and allows a retry`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val workouts = FakeWorkouts(inProgress(), log)
      val journal = journal(log)
      val viewModel = viewModel(workouts, journal)
      advanceUntilIdle()
      viewModel.onEvent(Event.EffortChanged(7))
      workouts.failure = IOException("synthetic storage failure")

      viewModel.onEvent(Event.Save)
      advanceUntilIdle()
      val failed = viewModel.state.value as SummaryVmUiState.Ready
      assertTrue(failed.saveError)
      assertTrue(failed.summary.canSave)
      assertTrue(workouts.completions.isEmpty())
      assertEquals(0, log.count { it == "journal" })
      viewModel.events.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }

      workouts.failure = null
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()
      appDispatcher.scheduler.advanceUntilIdle()
      val retried = viewModel.state.value as SummaryVmUiState.Ready
      assertFalse(retried.saveError)
      assertEquals(1, workouts.completions.size)
      assertEquals(1, log.count { it == "journal" })
    }

  @Test
  fun `cancelled workout goes to Done without a feedback screen`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(inProgress().copy(status = WorkoutStatus.Cancelled))
      val viewModel = viewModel(workouts)
      advanceUntilIdle()

      viewModel.events.test {
        assertEquals(SummaryNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
      assertTrue(viewModel.state.value !is SummaryVmUiState.Ready)
      assertTrue(workouts.completions.isEmpty())
    }

  @Test
  fun `already completed workout goes to Done without another write`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(completed())
      val viewModel = viewModel(workouts)
      advanceUntilIdle()
      viewModel.events.test {
        assertEquals(SummaryNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }

      viewModel.onEvent(Event.EffortChanged(7))
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()

      assertTrue(workouts.completions.isEmpty())
    }

  @Test
  fun `an over long how it went is cut before it reaches saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = viewModel(FakeWorkouts(inProgress()), savedStateHandle = handle)
      advanceUntilIdle()
      first.onEvent(Event.HowItWentChanged("x".repeat(2_001)))

      assertEquals(2_000, (first.state.value as SummaryVmUiState.Ready).summary.howItWent.length)
      assertEquals(2_000, handle.get<String>(KEY_HOW_IT_WENT)?.length)

      val second = viewModel(FakeWorkouts(inProgress()), savedStateHandle = handle)
      advanceUntilIdle()
      assertEquals(2_000, (second.state.value as SummaryVmUiState.Ready).summary.howItWent.length)
    }

  @Test
  fun `an inherited oversized how it went is shrunk in saved state on restore`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle().apply { set(KEY_HOW_IT_WENT, "x".repeat(2_001)) }

      val viewModel = viewModel(FakeWorkouts(inProgress()), savedStateHandle = handle)
      advanceUntilIdle()

      assertEquals(
        2_000,
        (viewModel.state.value as SummaryVmUiState.Ready).summary.howItWent.length,
      )
      assertEquals(2_000, handle.get<String>(KEY_HOW_IT_WENT)?.length)
    }

  @Test
  fun `draft is restored from saved state after process death`() =
    runTest(dispatcher) {
      val handle =
        SavedStateHandle().apply {
          set(KEY_EFFORT, 9)
          set(KEY_HOW_IT_WENT, "Draft note")
          set(KEY_BLOCK_RATINGS, ArrayList(listOf("1:Hard")))
        }
      val viewModel = viewModel(FakeWorkouts(inProgress()), savedStateHandle = handle)
      advanceUntilIdle()

      val ready = viewModel.state.value as SummaryVmUiState.Ready
      assertEquals(9, ready.summary.effort)
      assertEquals("Draft note", ready.summary.howItWent)
      assertEquals(BlockRating.Hard, ready.summary.blocks[1].rating)
      assertNull(ready.summary.blocks[0].rating)
    }

  @Test
  fun `every draft edit is written to saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val viewModel = viewModel(FakeWorkouts(inProgress()), savedStateHandle = handle)
      advanceUntilIdle()

      viewModel.onEvent(Event.EffortChanged(4))
      viewModel.onEvent(Event.BlockRatingChanged(0, BlockRating.Easy))
      viewModel.onEvent(Event.HowItWentChanged("dictated draft"))
      assertEquals(4, handle.get<Int>(KEY_EFFORT))
      assertEquals("dictated draft", handle.get<String>(KEY_HOW_IT_WENT))
      assertEquals(ArrayList(listOf("0:Easy")), handle.get<List<String>>(KEY_BLOCK_RATINGS))

      viewModel.onEvent(Event.EffortChanged(0))
      assertNull(handle.get<Int>(KEY_EFFORT))
    }

  @Test
  fun `draft survives a recreated view model with the same saved state`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val first = viewModel(FakeWorkouts(inProgress()), savedStateHandle = handle)
      advanceUntilIdle()
      first.onEvent(Event.EffortChanged(6))
      first.onEvent(Event.BlockRatingChanged(0, BlockRating.Ok))
      first.onEvent(Event.HowItWentChanged("long dictated note"))
      // Process death keeps only the bundle-backed values of the handle.
      val restoredHandle = SavedStateHandle(handle.keys().associateWith { handle.get<Any>(it) })

      val second = viewModel(FakeWorkouts(inProgress()), savedStateHandle = restoredHandle)
      advanceUntilIdle()

      val ready = second.state.value as SummaryVmUiState.Ready
      assertEquals(6, ready.summary.effort)
      assertEquals("long dictated note", ready.summary.howItWent)
      assertEquals(listOf(BlockRating.Ok, null), ready.summary.blocks.map { it.rating })
    }

  @Test
  fun `failed read shows Error and retry loads the workout`() =
    runTest(dispatcher) {
      val workouts =
        FakeWorkouts(inProgress()).apply { readFailure = IOException("synthetic read failure") }
      val viewModel = viewModel(workouts)
      advanceUntilIdle()
      assertEquals(SummaryVmUiState.Error, viewModel.state.value)
      viewModel.events.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }

      workouts.readFailure = null
      viewModel.retryLoad()
      assertEquals(SummaryVmUiState.Loading, viewModel.state.value)
      advanceUntilIdle()
      assertTrue(viewModel.state.value is SummaryVmUiState.Ready)
    }

  @Test
  fun `two saves before the write completes produce one write and one journal call`() =
    runTest(dispatcher) {
      val log = mutableListOf<String>()
      val gate = CompletableDeferred<Unit>()
      val workouts = FakeWorkouts(inProgress(), log).apply { this.gate = gate }
      val viewModel = viewModel(workouts, journal(log))
      advanceUntilIdle()

      viewModel.onEvent(Event.EffortChanged(7))
      viewModel.onEvent(Event.Save)
      viewModel.onEvent(Event.Save)
      assertTrue(workouts.completions.isEmpty())

      gate.complete(Unit)
      advanceUntilIdle()
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(1, workouts.completions.size)
      assertEquals(1, log.count { it == "journal" })
    }

  @Test
  fun `journal failure does not escape app scope`() =
    runTest(dispatcher) {
      val failures = mutableListOf<Throwable>()
      val handler = CoroutineExceptionHandler { _, failure -> failures += failure }
      val scope = CoroutineScope(appDispatcher + handler)
      val throwingJournal = CoachJournalUpdater { throw IOException("synthetic journal failure") }
      val workouts = FakeWorkouts(inProgress())
      val viewModel = viewModel(workouts, throwingJournal, scope = scope)
      advanceUntilIdle()

      viewModel.onEvent(Event.EffortChanged(7))
      viewModel.onEvent(Event.Save)
      advanceUntilIdle()
      appDispatcher.scheduler.advanceUntilIdle()

      assertEquals(1, workouts.completions.size)
      assertTrue(failures.isEmpty())
      viewModel.events.test {
        assertEquals(SummaryNavigation.Done, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `dictation starts on the first tap and stops on the second`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val viewModel = viewModel(FakeWorkouts(inProgress()), dictation = dictation)
      advanceUntilIdle()

      assertEquals(DictationButtonState.Idle, ready(viewModel).dictationButton)
      viewModel.onDictate()
      advanceUntilIdle()
      assertEquals(listOf("start"), dictation.commands)
      assertEquals(DictationButtonState.Recording, ready(viewModel).dictationButton)

      viewModel.onDictate()
      advanceUntilIdle()
      assertEquals(listOf("start", "stop"), dictation.commands)
      assertEquals(DictationButtonState.Busy, ready(viewModel).dictationButton)
    }

  @Test
  fun `a foreign recording collected before loading keeps the button busy`() =
    runTest(dispatcher) {
      val readGate = CompletableDeferred<Unit>()
      val workouts = FakeWorkouts(inProgress()).apply { this.readGate = readGate }
      val dictation = FakeDictation().apply { publish(DictationState.Recording(0L)) }
      val viewModel = viewModel(workouts, dictation = dictation)
      advanceUntilIdle()
      assertTrue(viewModel.state.value is SummaryVmUiState.Loading)

      readGate.complete(Unit)
      advanceUntilIdle()

      assertEquals(DictationButtonState.Busy, ready(viewModel).dictationButton)
      viewModel.onDictate()
      advanceUntilIdle()
      assertEquals(emptyList<String>(), dictation.commands)
    }

  @Test
  fun `model state collected before loading survives the ready state`() =
    runTest(dispatcher) {
      val readGate = CompletableDeferred<Unit>()
      val workouts = FakeWorkouts(inProgress()).apply { this.readGate = readGate }
      val models =
        FakeSpeechModels().apply {
          publish(SpeechModelState.Downloading(45_000_000L, 167_000_000L))
        }
      val dictation = FakeDictation()
      val viewModel = viewModel(workouts, dictation = dictation, speechModels = models)
      advanceUntilIdle()

      readGate.complete(Unit)
      advanceUntilIdle()

      assertEquals(45 to 167, ready(viewModel).modelDownloadMb)
      assertEquals(DictationButtonState.Busy, ready(viewModel).dictationButton)
      viewModel.onDictate()
      assertEquals(emptyList<String>(), dictation.commands)
    }

  @Test
  fun `replayed model failure is not reported on entry`() =
    runTest(dispatcher) {
      val readGate = CompletableDeferred<Unit>()
      val workouts = FakeWorkouts(inProgress()).apply { this.readGate = readGate }
      val models =
        FakeSpeechModels().apply {
          publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
        }
      val viewModel = viewModel(workouts, speechModels = models)
      advanceUntilIdle()
      readGate.complete(Unit)
      advanceUntilIdle()

      viewModel.messageEvents.test {
        expectNoEvents()
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `recognized text fills an empty field and appends to a filled one`() =
    runTest(dispatcher) {
      val handle = SavedStateHandle()
      val dictation = FakeDictation()
      val viewModel =
        viewModel(FakeWorkouts(inProgress()), savedStateHandle = handle, dictation = dictation)
      advanceUntilIdle()

      viewModel.onDictate()
      advanceUntilIdle()
      dictation.publish(DictationState.Recognized("Norm"))
      advanceUntilIdle()
      assertEquals("Norm", ready(viewModel).summary.howItWent)

      viewModel.onEvent(Event.HowItWentChanged("Norm   "))
      viewModel.onDictate()
      advanceUntilIdle()
      dictation.publish(DictationState.Recognized("Knees fine."))
      advanceUntilIdle()
      assertEquals("Norm Knees fine.", ready(viewModel).summary.howItWent)
      assertEquals("Norm Knees fine.", handle.get<String>(KEY_HOW_IT_WENT))
      assertEquals(listOf("start", "reset", "start", "reset"), dictation.commands)
    }

  @Test
  fun `dictation failures reset and report the right message`() =
    runTest(dispatcher) {
      val cases =
        listOf(
          DictationFailure.Microphone to SummaryMessage.Microphone,
          DictationFailure.NoSpeech to SummaryMessage.NoSpeech,
          DictationFailure.Recognition to SummaryMessage.RecognitionFailed,
        )
      cases.forEach { (reason, message) ->
        val dictation = FakeDictation()
        val viewModel = viewModel(FakeWorkouts(inProgress()), dictation = dictation)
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
  fun `missing model can be declined, then downloaded with progress`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val speechModels = FakeSpeechModels()
      val viewModel =
        viewModel(FakeWorkouts(inProgress()), dictation = dictation, speechModels = speechModels)
      advanceUntilIdle()

      viewModel.onDictate()
      advanceUntilIdle()
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()
      assertTrue(ready(viewModel).modelDownloadDialog)
      assertEquals(listOf("start", "reset"), dictation.commands)
      assertEquals(0, speechModels.downloads)

      viewModel.dismissModelDownload()
      assertFalse(ready(viewModel).modelDownloadDialog)
      assertEquals(0, speechModels.downloads)

      viewModel.onDictate()
      advanceUntilIdle()
      dictation.publish(DictationState.Failed(DictationFailure.ModelMissing))
      advanceUntilIdle()
      val commandsBeforeDownload = dictation.commands.toList()
      viewModel.downloadModel()
      appDispatcher.scheduler.advanceUntilIdle()
      advanceUntilIdle()
      assertEquals(1, speechModels.downloads)
      assertFalse(ready(viewModel).modelDownloadDialog)

      speechModels.publish(SpeechModelState.WaitingForConnection(167_000_000L))
      advanceUntilIdle()
      assertTrue(ready(viewModel).modelWaiting)
      assertEquals(DictationButtonState.Idle, ready(viewModel).dictationButton)

      speechModels.publish(SpeechModelState.Downloading(45_000_000L, 167_000_000L))
      advanceUntilIdle()
      assertFalse(ready(viewModel).modelWaiting)
      assertEquals(45 to 167, ready(viewModel).modelDownloadMb)
      assertEquals(DictationButtonState.Busy, ready(viewModel).dictationButton)

      speechModels.publish(SpeechModelState.Ready(1L))
      advanceUntilIdle()
      assertNull(ready(viewModel).modelDownloadMb)
      assertEquals(DictationButtonState.Idle, ready(viewModel).dictationButton)
      assertEquals(commandsBeforeDownload, dictation.commands)
    }

  @Test
  fun `model download failure reports a retryable message`() =
    runTest(dispatcher) {
      val speechModels = FakeSpeechModels()
      val viewModel =
        viewModel(
          FakeWorkouts(inProgress()),
          dictation = FakeDictation(),
          speechModels = speechModels,
        )
      advanceUntilIdle()

      viewModel.downloadModel()
      appDispatcher.scheduler.advanceUntilIdle()
      speechModels.publish(SpeechModelState.Failed(SpeechModelFailure.Network, 167_000_000L))
      advanceUntilIdle()

      assertNull(ready(viewModel).modelDownloadMb)
      assertEquals(DictationButtonState.Idle, ready(viewModel).dictationButton)
      viewModel.messageEvents.test {
        assertEquals(SummaryMessage.ModelDownloadFailed, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
      viewModel.downloadModel()
      appDispatcher.scheduler.advanceUntilIdle()
      assertEquals(2, speechModels.downloads)
    }

  @Test
  fun `download started from summary can be cancelled from settings`() =
    runTest(dispatcher) {
      var cancelled = false
      val models =
        object : SpeechModelManager by FakeSpeechModels() {
          override suspend fun download() {
            try {
              CompletableDeferred<Unit>().await()
            } finally {
              cancelled = true
            }
          }
        }
      val viewModel =
        SummaryViewModel(
          inProgress().id,
          FakeWorkouts(inProgress()),
          journal(mutableListOf()),
          FixedClock(COMPLETED_AT),
          ZoneId.of("UTC"),
          SavedStateHandle(),
          appScope,
          FakeDictation(),
          models,
        )
      advanceUntilIdle()

      viewModel.downloadModel()
      appDispatcher.scheduler.advanceUntilIdle()
      assertFalse(cancelled)

      // Settings owns the same controller, so its cancel reaches the summary's job.
      SpeechDownloads.cancel(models)
      appDispatcher.scheduler.advanceUntilIdle()
      assertTrue(cancelled)
    }

  @Test
  fun `leaving the screen cancels an active dictation`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val viewModel = viewModel(FakeWorkouts(inProgress()), dictation = dictation)
      val store = ViewModelStore().apply { put("summary", viewModel) }
      advanceUntilIdle()

      viewModel.onDictate()
      store.clear()

      assertEquals(listOf("start", "cancel"), dictation.commands)
    }

  @Test
  fun `denied microphone permission reports it without starting dictation`() =
    runTest(dispatcher) {
      val dictation = FakeDictation()
      val viewModel = viewModel(FakeWorkouts(inProgress()), dictation = dictation)
      advanceUntilIdle()

      viewModel.onDictationPermissionDenied()

      assertTrue(dictation.commands.isEmpty())
      viewModel.messageEvents.test {
        assertEquals(SummaryMessage.Microphone, awaitItem())
        cancelAndIgnoreRemainingEvents()
      }
    }

  private fun ready(viewModel: SummaryViewModel): SummaryVmUiState.Ready =
    viewModel.state.value as SummaryVmUiState.Ready

  private fun viewModel(
    workouts: FakeWorkouts,
    journal: CoachJournalUpdater = journal(mutableListOf()),
    savedStateHandle: SavedStateHandle = SavedStateHandle(),
    scope: CoroutineScope = appScope,
    dictation: FakeDictation = FakeDictation(),
    speechModels: FakeSpeechModels = FakeSpeechModels(),
  ): SummaryViewModel =
    SummaryViewModel(
      inProgress().id,
      workouts,
      journal,
      FixedClock(COMPLETED_AT),
      ZoneId.of("UTC"),
      savedStateHandle,
      scope,
      dictation,
      speechModels,
    )

  private fun inProgress(): WorkoutRecord = SummaryPreviewFixtures.record

  private fun completed(): WorkoutRecord =
    inProgress()
      .copy(
        status = WorkoutStatus.Completed,
        feedback = Feedback(7, "Synthetic session.", mapOf(0 to BlockRating.Ok)),
        completedAt = COMPLETED_AT,
      )

  private companion object {
    val COMPLETED_AT = Instant.fromEpochMilliseconds(1_796_000_300_000L)
  }
}

private class FixedClock(private val instant: Instant) : Clock {
  override fun now(): Instant = instant
}

private fun journal(log: MutableList<String>) = CoachJournalUpdater {
  log += "journal"
  JournalOutcome.NotDue
}

private data class Completion(val id: String, val feedback: Feedback, val at: Instant)

/** Only the reads and the write the summary uses are replaced; the rest reuse the preview fake. */
private class FakeWorkouts(
  private val record: WorkoutRecord?,
  private val log: MutableList<String> = mutableListOf(),
) : WorkoutRepository by SummaryPreviewFixtures.workouts {
  var failure: Exception? = null
  var readFailure: Exception? = null
  var readGate: CompletableDeferred<Unit>? = null
  var gate: CompletableDeferred<Unit>? = null
  val completions = mutableListOf<Completion>()

  override suspend fun get(id: String): WorkoutRecord? {
    readGate?.await()
    readFailure?.let { throw it }
    return record?.takeIf { it.id == id }
  }

  override suspend fun complete(id: String, feedback: Feedback, at: Instant) {
    failure?.let { throw it }
    gate?.await()
    log += "write"
    completions += Completion(id, feedback, at)
  }
}
