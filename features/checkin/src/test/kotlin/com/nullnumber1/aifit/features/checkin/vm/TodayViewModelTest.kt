package com.nullnumber1.aifit.features.checkin.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamProgress
import com.nullnumber1.aifit.core.ai.structured.WorkoutStreamStage
import com.nullnumber1.aifit.core.ai.usecase.AiFailureKind
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Place
import com.nullnumber1.aifit.core.model.PlaceType
import com.nullnumber1.aifit.core.model.history.Checkin
import com.nullnumber1.aifit.core.model.history.CheckinOptions
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.checkin.generation.GenerationErrorKind
import com.nullnumber1.aifit.features.checkin.today.BlockLine
import com.nullnumber1.aifit.features.checkin.today.DayPart
import com.nullnumber1.aifit.features.checkin.today.NextWorkoutUi
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import java.io.IOException
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

class TodayViewModelTest {

  private val dispatcher = StandardTestDispatcher()
  private val zone = ZoneId.of("UTC")
  private val clock = FixedClock(Instant.parse("2026-12-06T12:00:00Z"))
  private val blockLine = BlockLine(BlockKind.Warmup, BlockFormat.Flow, 0)

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `needs setup without key address or model`() =
    runTest(dispatcher) {
      listOf(
          testAi.copy(hasKey = false),
          testAi.copy(baseUrl = " "),
          testAi.copy(model = ""),
        )
        .forEach { ai ->
          val viewModel =
            TodayViewModel(
              workouts = FakeWorkouts(),
              settings = FakeSettings(ai),
              generator = FakeGenerator(),
              clock = clock,
              zone = zone,
            )
          viewModel.state.test {
            assertEquals(TodayUiState.Loading, awaitItem())
            assertEquals(TodayUiState.NeedsSetup, awaitItem())
            cancelAndIgnoreRemainingEvents()
          }
        }
    }

  @Test
  fun `ready maps generated and in progress workouts`() =
    runTest(dispatcher) {
      listOf(WorkoutStatus.Generated to false, WorkoutStatus.InProgress to true).forEach {
        (status, inProgress) ->
        val record = workout("w1", status)
        val viewModel =
          todayViewModel(FakeWorkouts(initialNext = record, initialAll = listOf(record)))
        viewModel.state.test {
          awaitItem()
          val ready = awaitItem() as TodayUiState.Ready
          assertEquals(
            NextWorkoutUi("w1", "Synthetic session", 45, listOf(blockLine), inProgress),
            ready.next,
          )
          assertNull(ready.daysSinceLast)
          assertFalse(ready.generating)
          assertNull(ready.error)
          cancelAndIgnoreRemainingEvents()
        }
      }
    }

  @Test
  fun `days since last completion uses completed at`() =
    runTest(dispatcher) {
      val older = workout("old", WorkoutStatus.Completed, Instant.parse("2026-11-01T10:00:00Z"))
      val last = workout("last", WorkoutStatus.Completed, Instant.parse("2026-12-03T10:00:00Z"))
      val viewModel = todayViewModel(FakeWorkouts(initialAll = listOf(older, last)))
      viewModel.state.test {
        awaitItem()
        assertEquals(3, (awaitItem() as TodayUiState.Ready).daysSinceLast)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `greeting follows the local hour`() =
    runTest(dispatcher) {
      // The fixed clock reads 12:00 UTC.
      todayViewModel().state.test {
        awaitItem()
        assertEquals(DayPart.Afternoon, (awaitItem() as TodayUiState.Ready).dayPart)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `generate without checkin sends preview event`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator = FakeGenerator(GenerationOutcome.Generated("new-w")).apply { this.gate = gate }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        // Only current-time work: advanceUntilIdle would also run the delayed caption timer.
        runCurrent()
        assertTrue((awaitItem() as TodayUiState.Ready).generating)
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse((awaitItem() as TodayUiState.Ready).generating)
        cancelAndIgnoreRemainingEvents()
      }
      val expectedCalls: List<Checkin?> = listOf(null)
      assertEquals(expectedCalls, generator.calls)
      viewModel.events.test {
        assertEquals(TodayEvent.OpenPreview("new-w"), awaitItem())
      }
    }

  @Test
  fun `generate without checkin uses the default place and carries nothing`() =
    runTest(dispatcher) {
      val generator =
        FakeGenerator(GenerationOutcome.Generated("with-place")).apply {
          options =
            CheckinOptions(
              places = listOf(Place("home", "Home", PlaceType.Home)),
              workouts = listOf(workout("w1")),
            )
        }
      val viewModel = todayViewModel(generator = generator)

      viewModel.generateWithoutCheckin()
      advanceUntilIdle()

      assertNull(generator.calls.single())
      assertEquals("home", generator.places.single()?.id)
    }

  @Test
  fun `failed options read on pre-generation reports an error and retry reloads the place`() =
    runTest(dispatcher) {
      val generator =
        FakeGenerator(GenerationOutcome.Generated("with-place")).apply {
          failOptionsOnce = true
          options =
            CheckinOptions(
              places = listOf(Place("home", "Home", PlaceType.Home)),
              workouts = listOf(workout("w1")),
            )
        }
      val viewModel = todayViewModel(generator = generator)
      val collector = launch { viewModel.state.collect {} }

      viewModel.generateWithoutCheckin()
      advanceUntilIdle()
      assertEquals(
        GenerationErrorKind.Server,
        (viewModel.state.value as TodayUiState.Ready).error,
      )
      assertTrue(generator.calls.isEmpty())

      viewModel.retry()
      advanceUntilIdle()
      assertNull((viewModel.state.value as TodayUiState.Ready).error)
      assertNull(generator.calls.single())
      assertEquals("home", generator.places.single()?.id)
      collector.cancel()
    }

  @Test
  fun `elapsed seconds tick and the late caption changes at ten seconds`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator = FakeGenerator(GenerationOutcome.Generated("late")).apply { this.gate = gate }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        runCurrent()
        val early = awaitItem() as TodayUiState.Ready
        assertTrue(early.generating)
        assertFalse(early.lateGenerating)
        assertEquals(WorkoutStreamProgress(WorkoutStreamStage.Connecting), early.generationProgress)
        assertEquals(0, early.generationElapsedSeconds)

        advanceTimeBy(1_000L)
        assertEquals(1, (awaitItem() as TodayUiState.Ready).generationElapsedSeconds)

        advanceTimeBy(9_000L)
        val atNine = expectMostRecentItem() as TodayUiState.Ready
        assertEquals(9, atNine.generationElapsedSeconds)
        assertFalse(atNine.lateGenerating)

        advanceTimeBy(1_000L)
        val atTen = expectMostRecentItem() as TodayUiState.Ready
        assertEquals(10, atTen.generationElapsedSeconds)
        assertTrue(atTen.lateGenerating)

        gate.complete(Unit)
        advanceUntilIdle()
        val done = expectMostRecentItem() as TodayUiState.Ready
        assertFalse(done.generating)
        assertNull(done.generationProgress)
        assertNull(done.generationElapsedSeconds)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `generator progress events reach the ui state one by one`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val events = Channel<WorkoutStreamProgress>(capacity = 8)
      val generator =
        FakeGenerator(GenerationOutcome.Generated("streamed")).apply {
          this.gate = gate
          onRun = { onProgress -> for (event in events) onProgress(event) }
        }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        runCurrent()
        assertEquals(
          WorkoutStreamProgress(WorkoutStreamStage.Connecting),
          (awaitItem() as TodayUiState.Ready).generationProgress,
        )
        gate.complete(Unit)

        events.send(WorkoutStreamProgress(WorkoutStreamStage.Receiving, 120, 0))
        runCurrent()
        assertEquals(
          WorkoutStreamProgress(WorkoutStreamStage.Receiving, 120, 0),
          (expectMostRecentItem() as TodayUiState.Ready).generationProgress,
        )

        events.send(WorkoutStreamProgress(WorkoutStreamStage.Receiving, 540, 2))
        runCurrent()
        assertEquals(
          WorkoutStreamProgress(WorkoutStreamStage.Receiving, 540, 2),
          (expectMostRecentItem() as TodayUiState.Ready).generationProgress,
        )

        events.send(WorkoutStreamProgress(WorkoutStreamStage.Validating, 540, 2))
        runCurrent()
        assertEquals(
          WorkoutStreamProgress(WorkoutStreamStage.Validating, 540, 2),
          (expectMostRecentItem() as TodayUiState.Ready).generationProgress,
        )

        events.close()
        advanceUntilIdle()
        assertNull((expectMostRecentItem() as TodayUiState.Ready).generationProgress)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `failed outcome clears streaming progress`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator =
        FakeGenerator(GenerationOutcome.Failed(AiFailureKind.Offline, emptyList())).apply {
          this.gate = gate
        }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        runCurrent()
        assertEquals(0, (awaitItem() as TodayUiState.Ready).generationElapsedSeconds)
        gate.complete(Unit)
        advanceUntilIdle()
        val failed = expectMostRecentItem() as TodayUiState.Ready
        assertEquals(GenerationErrorKind.Offline, failed.error)
        assertFalse(failed.generating)
        assertNull(failed.generationProgress)
        assertNull(failed.generationElapsedSeconds)
        assertFalse(failed.lateGenerating)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `cancelled generation clears progress shows an error and emits no navigation`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator =
        FakeGenerator(GenerationOutcome.Generated("lost")).apply {
          this.gate = gate
          failure = CancellationException("synthetic client closed")
        }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        runCurrent()
        assertTrue((awaitItem() as TodayUiState.Ready).generating)
        gate.complete(Unit)
        advanceUntilIdle()
        val cancelled = expectMostRecentItem() as TodayUiState.Ready
        assertFalse(cancelled.generating)
        assertEquals(GenerationErrorKind.Server, cancelled.error)
        assertNull(cancelled.generationProgress)
        assertNull(cancelled.generationElapsedSeconds)
        cancelAndIgnoreRemainingEvents()
      }
      assertTrue(generator.cancelled)
      viewModel.events.test { expectNoEvents() }
    }

  @Test
  fun `completion while today is inactive does not open preview`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator =
        FakeGenerator(GenerationOutcome.Generated("background")).apply { this.gate = gate }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        runCurrent()
        assertTrue((awaitItem() as TodayUiState.Ready).generating)
        viewModel.isActive = false
        gate.complete(Unit)
        advanceUntilIdle()
        assertFalse((expectMostRecentItem() as TodayUiState.Ready).generating)
        cancelAndIgnoreRemainingEvents()
      }
      // The result is saved by the generator and shown as the ready card when Today is active
      // again.
      viewModel.events.test { expectNoEvents() }
    }

  @Test
  fun `cancel clears progress aborts the request and emits no navigation`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator =
        FakeGenerator(GenerationOutcome.Generated("aborted")).apply { this.gate = gate }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        runCurrent()
        assertTrue((awaitItem() as TodayUiState.Ready).generating)
        viewModel.cancel()
        runCurrent()
        val cancelled = awaitItem() as TodayUiState.Ready
        assertFalse(cancelled.generating)
        assertFalse(cancelled.lateGenerating)
        assertNull(cancelled.error)
        assertNull(cancelled.generationProgress)
        assertNull(cancelled.generationElapsedSeconds)
        // The timer coroutine was cancelled along with the request.
        advanceTimeBy(15_000L)
        expectNoEvents()
        gate.complete(Unit)
        advanceTimeBy(20_000L)
        expectNoEvents()
      }
      assertEquals(listOf<Checkin?>(null), generator.calls)
      viewModel.events.test { expectNoEvents() }
    }

  @Test
  fun `a second generate press keeps the first request alive`() =
    runTest(dispatcher) {
      val gate = CompletableDeferred<Unit>()
      val generator = FakeGenerator(GenerationOutcome.Generated("first")).apply { this.gate = gate }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        runCurrent()
        assertTrue((awaitItem() as TodayUiState.Ready).generating)
        // Two presses in the same frame: the second one must not abort the first request.
        viewModel.generateWithoutCheckin()
        runCurrent()
        expectNoEvents()
        gate.complete(Unit)
        advanceUntilIdle()
        val finished = awaitItem() as TodayUiState.Ready
        assertFalse(finished.generating)
        assertNull(finished.error)
      }
      assertEquals(listOf<Checkin?>(null), generator.calls)
      viewModel.events.test { assertEquals(TodayEvent.OpenPreview("first"), awaitItem()) }
    }

  @Test
  fun `dismiss error clears the banner without dropping the ready workout`() =
    runTest(dispatcher) {
      val record = workout("w1", WorkoutStatus.Generated)
      val viewModel =
        todayViewModel(
          workouts = FakeWorkouts(initialNext = record, initialAll = listOf(record)),
          generator = FakeGenerator(GenerationOutcome.Failed(AiFailureKind.Offline, emptyList())),
        )
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        advanceUntilIdle()
        val failed = awaitItem() as TodayUiState.Ready
        assertEquals(GenerationErrorKind.Offline, failed.error)
        assertEquals("Synthetic session", failed.next?.title)
        viewModel.dismissError()
        advanceUntilIdle()
        val restored = awaitItem() as TodayUiState.Ready
        assertNull(restored.error)
        assertEquals("Synthetic session", restored.next?.title)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `open next sends run for in progress and preview otherwise`() =
    runTest(dispatcher) {
      listOf(
          WorkoutStatus.Generated to TodayEvent.OpenPreview("w1"),
          WorkoutStatus.InProgress to TodayEvent.OpenRun("w1"),
        )
        .forEach { (status, expected) ->
          val viewModel = todayViewModel(FakeWorkouts(initialNext = workout("w1", status)))
          viewModel.openNext()
          viewModel.events.test { assertEquals(expected, awaitItem()) }
        }
    }

  @Test
  fun `hero and block open the preview for generated and in progress workouts`() =
    runTest(dispatcher) {
      listOf(WorkoutStatus.Generated, WorkoutStatus.InProgress).forEach { status ->
        val viewModel = todayViewModel(FakeWorkouts(initialNext = workout("w1", status)))
        viewModel.openPreview()
        viewModel.openPreview(2)
        viewModel.events.test {
          assertEquals(TodayEvent.OpenPreview("w1", null), awaitItem())
          assertEquals(TodayEvent.OpenPreview("w1", 2), awaitItem())
        }
      }
    }

  @Test
  fun `not configured outcome becomes ui error`() =
    runTest(dispatcher) {
      val viewModel = todayViewModel(generator = FakeGenerator(GenerationOutcome.NotConfigured))
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        advanceUntilIdle()
        val failed = awaitItem() as TodayUiState.Ready
        assertFalse(failed.generating)
        assertEquals(GenerationErrorKind.NotConfigured, failed.error)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `every failure kind maps to ui error and retry repeats generation`() =
    runTest(dispatcher) {
      assertEquals(AiFailureKind.entries.size, failureMapping.size)
      failureMapping.forEach { (kind, expected) ->
        val generator =
          FakeGenerator(
            GenerationOutcome.Failed(kind, emptyList()),
            GenerationOutcome.Generated("retried"),
          )
        val viewModel = todayViewModel(generator = generator)
        viewModel.state.test {
          awaitItem()
          awaitItem()
          viewModel.generateWithoutCheckin()
          advanceUntilIdle()
          assertEquals(expected, (awaitItem() as TodayUiState.Ready).error)
          viewModel.retry()
          advanceUntilIdle()
          val retried = awaitItem() as TodayUiState.Ready
          assertFalse(retried.generating)
          assertNull(retried.error)
          cancelAndIgnoreRemainingEvents()
        }
        assertEquals(2, generator.calls.size)
        viewModel.events.test {
          assertEquals(TodayEvent.OpenPreview("retried"), awaitItem())
        }
      }
    }

  @Test
  fun `generator exception becomes server error and clears progress`() =
    runTest(dispatcher) {
      val generator =
        FakeGenerator().apply { failure = java.io.IOException("synthetic transport failure") }
      val viewModel = todayViewModel(generator = generator)
      viewModel.state.test {
        awaitItem()
        awaitItem()
        viewModel.generateWithoutCheckin()
        advanceUntilIdle()
        val failed = awaitItem() as TodayUiState.Ready
        assertFalse(failed.generating)
        assertEquals(GenerationErrorKind.Server, failed.error)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `failed next read reaches Error and retryLoad returns to Ready`() =
    runTest(dispatcher) {
      val workouts =
        FakeWorkouts(initialNext = workout("w1", WorkoutStatus.Generated)).apply {
          nextFailure = IOException("synthetic read failure")
        }
      val viewModel = todayViewModel(workouts)

      viewModel.state.test {
        assertEquals(TodayUiState.Loading, awaitItem())
        advanceUntilIdle()
        assertEquals(TodayUiState.Error, expectMostRecentItem())

        workouts.nextFailure = null
        viewModel.retryLoad()
        advanceUntilIdle()
        val ready = expectMostRecentItem() as TodayUiState.Ready
        assertEquals("Synthetic session", ready.next?.title)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `settings read failure after Ready keeps the workout visible`() =
    runTest(dispatcher) {
      val settings = FakeSettings()
      val viewModel =
        TodayViewModel(
          workouts = FakeWorkouts(initialNext = workout("w1", WorkoutStatus.Generated)),
          settings = settings,
          generator = FakeGenerator(),
          clock = clock,
          zone = zone,
        )

      viewModel.state.test {
        awaitItem()
        advanceUntilIdle()
        assertEquals(
          "Synthetic session",
          (expectMostRecentItem() as TodayUiState.Ready).next?.title,
        )

        settings.aiFailureAfterFirst = IOException("synthetic DataStore failure")
        viewModel.retryLoad()
        advanceUntilIdle()
        // The stale value maps to the same Ready, so StateFlow rightly conflates it.
        expectNoEvents()
        val stillReady = viewModel.state.value as TodayUiState.Ready
        assertEquals("Synthetic session", stillReady.next?.title)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `next workout read failure after Ready keeps the workout visible`() =
    runTest(dispatcher) {
      val workouts = FakeWorkouts(initialNext = workout("w1", WorkoutStatus.Generated))
      val viewModel = todayViewModel(workouts)

      viewModel.state.test {
        awaitItem()
        advanceUntilIdle()
        assertEquals(
          "Synthetic session",
          (expectMostRecentItem() as TodayUiState.Ready).next?.title,
        )

        workouts.nextFailureAfterFirst = IOException("synthetic late read failure")
        viewModel.retryLoad()
        advanceUntilIdle()
        expectNoEvents()
        val stillReady = viewModel.state.value as TodayUiState.Ready
        assertEquals("Synthetic session", stillReady.next?.title)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `failed history read keeps an already ready workout visible`() =
    runTest(dispatcher) {
      val workouts =
        FakeWorkouts(initialNext = workout("w1", WorkoutStatus.Generated)).apply {
          allFailure = IOException("synthetic read failure")
        }
      val viewModel = todayViewModel(workouts)

      viewModel.state.test {
        awaitItem()
        advanceUntilIdle()
        val ready = expectMostRecentItem() as TodayUiState.Ready
        assertEquals("Synthetic session", ready.next?.title)
        assertNull(ready.daysSinceLast)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `read helper rethrows cancellation instead of turning it into an Error`() =
    runTest(dispatcher) {
      val cancelled = flow<WorkoutRecord?> { throw CancellationException("synthetic cancellation") }
      assertFailsWith<CancellationException> { cancelled.asRead().first() }
    }

  /** Literal expectations: computing them via the production mapper would make the test vacuous. */
  private val failureMapping =
    listOf(
      AiFailureKind.NotConfigured to GenerationErrorKind.NotConfigured,
      AiFailureKind.Offline to GenerationErrorKind.Offline,
      AiFailureKind.Timeout to GenerationErrorKind.Timeout,
      AiFailureKind.Unauthorized to GenerationErrorKind.Unauthorized,
      AiFailureKind.RateLimited to GenerationErrorKind.RateLimited,
      AiFailureKind.Rejected to GenerationErrorKind.Rejected,
      AiFailureKind.Server to GenerationErrorKind.Server,
      AiFailureKind.InvalidAnswer to GenerationErrorKind.InvalidAnswer,
      AiFailureKind.CatalogUnavailable to GenerationErrorKind.CatalogUnavailable,
    )

  private fun todayViewModel(
    workouts: FakeWorkouts = FakeWorkouts(),
    generator: FakeGenerator = FakeGenerator(GenerationOutcome.Generated("unused")),
  ) =
    TodayViewModel(
      workouts = workouts,
      settings = FakeSettings(),
      generator = generator,
      clock = clock,
      zone = zone,
    )
}
