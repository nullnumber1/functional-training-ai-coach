package com.nullnumber1.aifit.features.checkin.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** The heading stays daily for a session started today, and carries a date once it is older. */
class TodayViewModelUnfinishedWorkoutTest {

  private val dispatcher = StandardTestDispatcher()
  private val zone = ZoneId.of("UTC")
  // The configured zone reads 00:10: yesterday's late session is already a day old.
  private val now = Instant.parse("2026-12-14T00:10:00Z")

  @BeforeTest
  fun setUp() {
    Dispatchers.setMain(dispatcher)
  }

  @AfterTest
  fun tearDown() {
    Dispatchers.resetMain()
  }

  @Test
  fun `the daily heading is kept today and dropped for earlier in progress sessions`() {
    val today = startedWorkout("today", WorkoutStatus.InProgress, "2026-12-14T00:05:00Z")
    val crossed = startedWorkout("crossed", WorkoutStatus.InProgress, "2026-12-13T23:50:00Z")
    val older = startedWorkout("older", WorkoutStatus.InProgress, "2026-12-09T09:00:00Z")

    assertEquals(null, unfinishedStart(today))
    assertEquals(LocalDate.of(2026, 12, 13), unfinishedStart(crossed))
    assertEquals(LocalDate.of(2026, 12, 9), unfinishedStart(older))
  }

  @Test
  fun `a generated plan and a legacy record never show the unfinished heading`() {
    val planned = startedWorkout("planned", WorkoutStatus.Generated, "2026-12-09T09:00:00Z")
    val legacy = startedWorkout("legacy", WorkoutStatus.InProgress)

    assertEquals(null, unfinishedStart(planned))
    assertEquals(null, unfinishedStart(legacy))
  }

  private fun unfinishedStart(record: WorkoutRecord): LocalDate? {
    var start: LocalDate? = null
    runTest(dispatcher) {
      val viewModel =
        TodayViewModel(
          workouts = FakeWorkouts(initialNext = record, initialAll = listOf(record)),
          settings = FakeSettings(),
          generator = FakeGenerator(),
          clock = FixedClock(now),
          zone = zone,
        )
      viewModel.state.test {
        awaitItem()
        val ready = awaitItem() as TodayUiState.Ready
        start = ready.next?.unfinishedStart
        cancelAndIgnoreRemainingEvents()
      }
    }
    return start
  }

  private fun startedWorkout(
    id: String,
    status: WorkoutStatus,
    startedAt: String? = null,
  ): WorkoutRecord = workout(id, status, startedAt = startedAt?.let(Instant::parse))
}
