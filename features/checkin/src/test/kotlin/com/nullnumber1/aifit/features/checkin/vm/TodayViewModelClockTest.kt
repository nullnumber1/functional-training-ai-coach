package com.nullnumber1.aifit.features.checkin.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.checkin.today.DayPart
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Date-dependent values follow the clock and the zone even when no repository flow emits. */
class TodayViewModelClockTest {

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
  fun `midnight updates days since last and the unfinished heading without a repository emission`() =
    runTest(dispatcher) {
      val clock = TestClock(Instant.parse("2026-12-13T23:59:00Z"))
      val ticks = MutableSharedFlow<Instant>(replay = 1, extraBufferCapacity = 4)
      val unfinished =
        workout(
          "run",
          WorkoutStatus.InProgress,
          startedAt = Instant.parse("2026-12-13T23:50:00Z"),
        )
      val completed =
        workout(
          "done",
          WorkoutStatus.Completed,
          completedAt = Instant.parse("2026-12-12T10:00:00Z"),
        )
      val viewModel =
        TodayViewModel(
          workouts =
            FakeWorkouts(initialNext = unfinished, initialAll = listOf(unfinished, completed)),
          settings = FakeSettings(),
          generator = FakeGenerator(),
          clock = clock,
          ticks = ticks,
          zoneProvider = { ZoneId.of("UTC") },
        )

      viewModel.state.test {
        awaitItem()
        assertTrue(ticks.tryEmit(clock.now()))
        val before = awaitItem() as TodayUiState.Ready
        assertEquals(1, before.daysSinceLast)
        assertNull(before.next?.unfinishedStart)

        clock.set(Instant.parse("2026-12-14T00:01:00Z"))
        assertTrue(ticks.tryEmit(clock.now()))
        val after = awaitItem() as TodayUiState.Ready
        assertEquals(2, after.daysSinceLast)
        assertEquals(LocalDate.of(2026, 12, 13), after.next?.unfinishedStart)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `the greeting changes from afternoon to evening at 18 without a repository emission`() =
    runTest(dispatcher) {
      val clock = TestClock(Instant.parse("2026-12-13T17:59:00Z"))
      val ticks = MutableSharedFlow<Instant>(replay = 1, extraBufferCapacity = 4)
      val viewModel =
        TodayViewModel(
          workouts = FakeWorkouts(initialNext = workout("w1")),
          settings = FakeSettings(),
          generator = FakeGenerator(),
          clock = clock,
          ticks = ticks,
          zoneProvider = { ZoneId.of("UTC") },
        )

      viewModel.state.test {
        awaitItem()
        assertTrue(ticks.tryEmit(clock.now()))
        assertEquals(DayPart.Afternoon, (awaitItem() as TodayUiState.Ready).dayPart)

        clock.set(Instant.parse("2026-12-13T18:01:00Z"))
        assertTrue(ticks.tryEmit(clock.now()))
        assertEquals(DayPart.Evening, (awaitItem() as TodayUiState.Ready).dayPart)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a zone change is picked up on the next tick at the same instant`() =
    runTest(dispatcher) {
      val clock = TestClock(Instant.parse("2026-12-13T23:30:00Z"))
      val ticks = MutableSharedFlow<Instant>(replay = 1, extraBufferCapacity = 4)
      var zone: ZoneId = ZoneId.of("UTC")
      val unfinished =
        workout(
          "run",
          WorkoutStatus.InProgress,
          startedAt = Instant.parse("2026-12-13T20:00:00Z"),
        )
      val completed =
        workout(
          "done",
          WorkoutStatus.Completed,
          completedAt = Instant.parse("2026-12-12T10:00:00Z"),
        )
      val viewModel =
        TodayViewModel(
          workouts =
            FakeWorkouts(initialNext = unfinished, initialAll = listOf(unfinished, completed)),
          settings = FakeSettings(),
          generator = FakeGenerator(),
          clock = clock,
          ticks = ticks,
          zoneProvider = { zone },
        )

      viewModel.state.test {
        awaitItem()
        assertTrue(ticks.tryEmit(clock.now()))
        val before = awaitItem() as TodayUiState.Ready
        assertEquals(1, before.daysSinceLast)
        assertNull(before.next?.unfinishedStart)

        // 23:30 UTC becomes 02:30 the next day at UTC+3; the instant does not move.
        zone = ZoneId.of("+03:00")
        assertTrue(ticks.tryEmit(clock.now()))
        val after = awaitItem() as TodayUiState.Ready
        assertEquals(2, after.daysSinceLast)
        assertEquals(LocalDate.of(2026, 12, 13), after.next?.unfinishedStart)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `returning after the state flow stopped reads the current time and zone`() =
    runTest(dispatcher) {
      val clock = TestClock(Instant.parse("2026-12-13T23:30:00Z"))
      var zone: ZoneId = ZoneId.of("UTC")
      val unfinished =
        workout(
          "run",
          WorkoutStatus.InProgress,
          startedAt = Instant.parse("2026-12-13T20:00:00Z"),
        )
      val completed =
        workout(
          "done",
          WorkoutStatus.Completed,
          completedAt = Instant.parse("2026-12-12T10:00:00Z"),
        )
      val viewModel =
        TodayViewModel(
          workouts =
            FakeWorkouts(initialNext = unfinished, initialAll = listOf(unfinished, completed)),
          settings = FakeSettings(),
          generator = FakeGenerator(),
          clock = clock,
          ticks = minuteTicker(clock),
          zoneProvider = { zone },
        )

      viewModel.state.test {
        awaitItem()
        val before = awaitItem() as TodayUiState.Ready
        assertEquals(1, before.daysSinceLast)
        cancelAndIgnoreRemainingEvents()
      }
      // Past WhileSubscribed's stop window: the ticker is gone while the screen is away.
      advanceTimeBy(2 * MINUTE_TICK_MS)
      runCurrent()

      clock.set(Instant.parse("2026-12-14T00:01:00Z"))
      zone = ZoneId.of("+03:00")

      viewModel.state.test {
        awaitItem()
        val after = awaitItem() as TodayUiState.Ready
        assertEquals(2, after.daysSinceLast)
        assertEquals(LocalDate.of(2026, 12, 13), after.next?.unfinishedStart)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `the minute ticker emits once a minute and reads the clock on every tick`() =
    runTest(dispatcher) {
      val clock = TestClock(Instant.parse("2026-12-13T23:59:00Z"))
      val seen = mutableListOf<Instant>()
      val job = launch { minuteTicker(clock).take(2).collect { seen += it } }

      runCurrent()
      assertEquals(listOf(clock.now()), seen)

      clock.set(Instant.parse("2026-12-14T00:00:30Z"))
      advanceTimeBy(MINUTE_TICK_MS - 1)
      runCurrent()
      assertEquals(1, seen.size)

      advanceTimeBy(1)
      runCurrent()
      assertEquals(2, seen.size)
      assertEquals(Instant.parse("2026-12-14T00:00:30Z"), seen[1])
      job.join()
    }

  @Test
  fun `ticking stops when nobody collects Today state`() =
    runTest(dispatcher) {
      val clock = TestClock(Instant.parse("2026-12-13T23:59:00Z"))
      val viewModel =
        TodayViewModel(
          workouts = FakeWorkouts(initialNext = workout("w1")),
          settings = FakeSettings(),
          generator = FakeGenerator(),
          clock = clock,
          ticks = minuteTicker(clock),
          zoneProvider = { ZoneId.of("UTC") },
        )
      val collector = launch { viewModel.state.collect {} }

      runCurrent()
      val whileSubscribed = clock.reads
      advanceTimeBy(MINUTE_TICK_MS)
      runCurrent()
      assertTrue(clock.reads > whileSubscribed)

      collector.cancel()
      val afterCancel = clock.reads
      // Past the stop timeout and two more tick intervals: an upstream still running would read
      // again.
      advanceTimeBy(2 * MINUTE_TICK_MS)
      runCurrent()
      assertEquals(afterCancel, clock.reads)
    }

  /** Records every read so the test can tell whether a ticker is still alive. */
  private class TestClock(initial: Instant) : Clock {
    private var current = initial
    var reads = 0
      private set

    override fun now(): Instant {
      reads++
      return current
    }

    fun set(value: Instant) {
      current = value
    }
  }
}
