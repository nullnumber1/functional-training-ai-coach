package com.nullnumber1.aifit.features.checkin.vm

import app.cash.turbine.test
import com.nullnumber1.aifit.core.ai.usecase.GenerationOutcome
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.checkin.today.BlockLine
import com.nullnumber1.aifit.features.checkin.today.TodayUiState
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** A generated single-run-block workout uses the ordinary generated card until it is started. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class TodayViewModelGeneratedRunTest {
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
  fun `a generated run session uses the ordinary generated card before start`() =
    runTest(dispatcher) {
      val record =
        workout("w1", WorkoutStatus.Generated)
          .copy(
            plan =
              WorkoutPlan(
                "Easy Run",
                "Cardio week.",
                40,
                listOf(
                  Block(
                    BlockKind.Metcon,
                    BlockFormat.ForTime,
                    TimerSpec(null, null, null, null, null, null),
                    listOf(Item("outdoor_run", null, 1, null, null, 5_000, null, null, null, null)),
                    null,
                  ),
                ),
              ),
          )
      val viewModel =
        TodayViewModel(
          workouts = FakeWorkouts(initialNext = record, initialAll = listOf(record)),
          settings = FakeSettings(),
          generator = FakeGenerator(GenerationOutcome.Generated("unused")),
          clock = FixedClock(Instant.parse("2026-12-06T12:00:00Z")),
          zone = ZoneId.of("UTC"),
        )

      viewModel.state.test {
        awaitItem()
        val next = checkNotNull((awaitItem() as TodayUiState.Ready).next)
        assertEquals("Easy Run", next.title)
        assertFalse(next.isRunSession)
        assertFalse(next.inProgress)
        assertEquals(listOf(BlockLine(BlockKind.Metcon, BlockFormat.ForTime, 1)), next.blocks)
        cancelAndIgnoreRemainingEvents()
      }
    }

  @Test
  fun `a started workout of several blocks with the title Run is not a run session`() =
    runTest(dispatcher) {
      val run =
        Block(
          BlockKind.Metcon,
          BlockFormat.ForTime,
          TimerSpec(null, null, null, null, null, null),
          listOf(Item("outdoor_run", null, 1, null, null, null, null, null, null, null)),
          null,
        )
      val record =
        workout("w1", WorkoutStatus.InProgress)
          .copy(plan = WorkoutPlan("Run", "Cardio week.", 40, listOf(run, run)))
      val viewModel =
        TodayViewModel(
          workouts = FakeWorkouts(initialNext = record, initialAll = listOf(record)),
          settings = FakeSettings(),
          generator = FakeGenerator(GenerationOutcome.Generated("unused")),
          clock = FixedClock(Instant.parse("2026-12-06T12:00:00Z")),
          zone = ZoneId.of("UTC"),
        )

      viewModel.state.test {
        awaitItem()
        val next = checkNotNull((awaitItem() as TodayUiState.Ready).next)
        assertEquals("Run", next.title)
        assertFalse(next.isRunSession)
        cancelAndIgnoreRemainingEvents()
      }
    }
}
