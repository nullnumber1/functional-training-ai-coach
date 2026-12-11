package com.nullnumber1.aifit.features.workout.edit

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.WorkoutValidator
import com.nullnumber1.aifit.core.model.timedBlockSeconds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class TimerEditReducerTest {
  private val limits = WorkoutValidator.Limits()

  private fun timer(
    durationSec: Int? = null,
    timeCapSec: Int? = null,
    intervalSec: Int? = null,
    workSec: Int? = null,
    restSec: Int? = null,
    rounds: Int? = null,
  ) =
    TimerSpec(
      durationSec = durationSec,
      timeCapSec = timeCapSec,
      intervalSec = intervalSec,
      workSec = workSec,
      restSec = restSec,
      rounds = rounds,
    )

  private fun edit(format: BlockFormat, timer: TimerSpec, name: TimerField, delta: Int) =
    TimerEditReducer.reduce(TimerEditState(format, timer), TimerEditEvent.Field(name, delta)).timer

  @Test
  fun `only fields needed by the format are editable`() {
    assertEquals(setOf(TimerField.DurationSec), TimerEditReducer.editableFields(BlockFormat.Amrap))
    assertEquals(
      setOf(TimerField.IntervalSec, TimerField.Rounds),
      TimerEditReducer.editableFields(BlockFormat.Emom),
    )
    assertEquals(setOf(TimerField.TimeCapSec), TimerEditReducer.editableFields(BlockFormat.ForTime))
    assertEquals(
      setOf(TimerField.WorkSec, TimerField.RestSec, TimerField.Rounds),
      TimerEditReducer.editableFields(BlockFormat.Intervals),
    )
    assertEquals(
      TimerEditReducer.editableFields(BlockFormat.Intervals),
      TimerEditReducer.editableFields(BlockFormat.Tabata),
    )
    assertEquals(emptySet<TimerField>(), TimerEditReducer.editableFields(BlockFormat.Sets))
    assertEquals(emptySet<TimerField>(), TimerEditReducer.editableFields(BlockFormat.Flow))
  }

  @Test
  fun `duration moves by 15 and stops at validator limit`() {
    assertEquals(
      75,
      edit(BlockFormat.Amrap, timer(durationSec = 60), TimerField.DurationSec, 15).durationSec,
    )
    assertEquals(
      45,
      edit(BlockFormat.Amrap, timer(durationSec = 60), TimerField.DurationSec, -15).durationSec,
    )
    assertEquals(15, edit(BlockFormat.Amrap, timer(), TimerField.DurationSec, 15).durationSec)
    assertEquals(15, edit(BlockFormat.Amrap, timer(), TimerField.DurationSec, -15).durationSec)
    assertEquals(
      limits.maxBlockSeconds,
      edit(
          BlockFormat.Amrap,
          timer(durationSec = limits.maxBlockSeconds),
          TimerField.DurationSec,
          15,
        )
        .durationSec,
    )
    assertEquals(
      15,
      edit(BlockFormat.Amrap, timer(durationSec = 15), TimerField.DurationSec, -15).durationSec,
    )
  }

  @Test
  fun `amrap at the block limit does not grow on plus`() {
    val full = TimerEditState(BlockFormat.Amrap, timer(durationSec = limits.maxBlockSeconds))
    assertEquals(limits.maxBlockSeconds, timedBlockSeconds(full.format, full.timer))
    assertSame(
      full,
      TimerEditReducer.reduce(full, TimerEditEvent.Field(TimerField.DurationSec, 15)),
    )
  }

  @Test
  fun `time cap uses the block limit as its maximum`() {
    assertEquals(
      600,
      edit(BlockFormat.ForTime, timer(timeCapSec = 585), TimerField.TimeCapSec, 15).timeCapSec,
    )
    assertEquals(
      limits.maxBlockSeconds,
      edit(
          BlockFormat.ForTime,
          timer(timeCapSec = limits.maxBlockSeconds),
          TimerField.TimeCapSec,
          15,
        )
        .timeCapSec,
    )
    assertNull(edit(BlockFormat.ForTime, timer(), TimerField.DurationSec, 15).durationSec)
  }

  @Test
  fun `interval uses the validator interval limit`() {
    assertEquals(
      45,
      edit(BlockFormat.Emom, timer(intervalSec = 60), TimerField.IntervalSec, -15).intervalSec,
    )
    assertEquals(
      limits.maxIntervalSeconds,
      edit(
          BlockFormat.Emom,
          timer(intervalSec = limits.maxIntervalSeconds),
          TimerField.IntervalSec,
          15,
        )
        .intervalSec,
    )
    assertEquals(
      limits.maxIntervalSeconds,
      edit(BlockFormat.Emom, timer(intervalSec = 601), TimerField.IntervalSec, -15).intervalSec,
    )
    assertEquals(
      601,
      edit(BlockFormat.Emom, timer(intervalSec = 601), TimerField.IntervalSec, 15).intervalSec,
    )
  }

  @Test
  fun `work and rest snap to the grid, use validator limits and do not get stuck`() {
    val start = timer(workSec = 20, restSec = 10, rounds = 8)
    assertEquals(30, edit(BlockFormat.Tabata, start, TimerField.WorkSec, 15).workSec)
    assertEquals(15, edit(BlockFormat.Intervals, start, TimerField.RestSec, 15).restSec)
    assertEquals(0, edit(BlockFormat.Tabata, start, TimerField.RestSec, -15).restSec)
    assertEquals(
      0,
      edit(
          BlockFormat.Tabata,
          timer(workSec = 20, restSec = 0, rounds = 8),
          TimerField.RestSec,
          -15,
        )
        .restSec,
    )
    assertEquals(
      limits.maxIntervalSeconds,
      edit(BlockFormat.Intervals, timer(workSec = 601), TimerField.WorkSec, -15).workSec,
    )
    assertEquals(
      limits.maxRestSeconds,
      edit(BlockFormat.Intervals, timer(restSec = limits.maxRestSeconds), TimerField.RestSec, 15)
        .restSec,
    )
    assertNull(edit(BlockFormat.Intervals, start, TimerField.DurationSec, 15).durationSec)
  }

  @Test
  fun `rounds move by one within validator limit`() {
    assertEquals(9, edit(BlockFormat.Emom, timer(rounds = 8), TimerField.Rounds, 1).rounds)
    assertEquals(7, edit(BlockFormat.Emom, timer(rounds = 8), TimerField.Rounds, -1).rounds)
    assertEquals(1, edit(BlockFormat.Emom, timer(), TimerField.Rounds, 1).rounds)
    assertEquals(59, edit(BlockFormat.Emom, timer(rounds = 60), TimerField.Rounds, -1).rounds)
    assertEquals(
      limits.maxRounds,
      edit(BlockFormat.Intervals, timer(rounds = limits.maxRounds), TimerField.Rounds, 1).rounds,
    )
    assertEquals(1, edit(BlockFormat.Intervals, timer(rounds = 1), TimerField.Rounds, -1).rounds)
  }

  @Test
  fun `partial steps and irrelevant fields are ignored`() {
    val state = TimerEditState(BlockFormat.Amrap, timer(durationSec = 60))
    val partial = TimerEditReducer.reduce(state, TimerEditEvent.Field(TimerField.DurationSec, 7))
    assertSame(state, partial)
    val other = TimerEditReducer.reduce(state, TimerEditEvent.Field(TimerField.Rounds, 1))
    assertSame(state, other)
    val noTimer = TimerEditState(BlockFormat.Sets, timer())
    assertSame(
      noTimer,
      TimerEditReducer.reduce(noTimer, TimerEditEvent.Field(TimerField.Rounds, 1)),
    )
  }

  @Test
  fun `a valid value below the step stays editable and never jumps up on minus`() {
    val start = timer(workSec = 10, restSec = 5, rounds = 8)
    assertEquals(10, edit(BlockFormat.Intervals, start, TimerField.WorkSec, -15).workSec)
    assertEquals(15, edit(BlockFormat.Intervals, start, TimerField.WorkSec, 15).workSec)
    assertEquals(15, edit(BlockFormat.Intervals, start, TimerField.RestSec, 15).restSec)
  }

  @Test
  fun `off-grid seconds snap to the step grid`() {
    assertEquals(
      75,
      edit(BlockFormat.Amrap, timer(durationSec = 70), TimerField.DurationSec, 15).durationSec,
    )
    assertEquals(
      60,
      edit(BlockFormat.Amrap, timer(durationSec = 70), TimerField.DurationSec, -15).durationSec,
    )
  }

  @Test
  fun `a step that makes the block longer than the validator allows is rejected`() {
    val full = TimerEditState(BlockFormat.Emom, timer(intervalSec = 60, rounds = 60))
    assertEquals(limits.maxBlockSeconds, timedBlockSeconds(full.format, full.timer))
    assertSame(full, TimerEditReducer.reduce(full, TimerEditEvent.Field(TimerField.Rounds, 1)))
    assertSame(
      full,
      TimerEditReducer.reduce(full, TimerEditEvent.Field(TimerField.IntervalSec, 15)),
    )
    assertEquals(
      59,
      TimerEditReducer.reduce(full, TimerEditEvent.Field(TimerField.Rounds, -1)).timer.rounds,
    )
    val tabata = TimerEditState(BlockFormat.Tabata, timer(workSec = 600, restSec = 0, rounds = 6))
    assertSame(
      tabata,
      TimerEditReducer.reduce(tabata, TimerEditEvent.Field(TimerField.RestSec, 15)),
    )
    assertSame(tabata, TimerEditReducer.reduce(tabata, TimerEditEvent.Field(TimerField.Rounds, 1)))
  }

  @Test
  fun `every press from a plan at the validator limits gives a timer the validator accepts`() {
    val plans =
      listOf(
        BlockFormat.Amrap to timer(durationSec = limits.maxBlockSeconds),
        BlockFormat.ForTime to timer(timeCapSec = limits.maxBlockSeconds),
        BlockFormat.Emom to timer(intervalSec = limits.maxIntervalSeconds, rounds = 6),
        BlockFormat.Emom to timer(intervalSec = 36, rounds = limits.maxRounds),
        BlockFormat.Intervals to timer(workSec = 20, restSec = limits.maxRestSeconds, rounds = 5),
        BlockFormat.Tabata to timer(workSec = 1, restSec = 0, rounds = 1),
      )
    for ((format, start) in plans) {
      assertEquals(emptyList(), validate(format, start), "$format $start")
      for (field in TimerEditReducer.editableFields(format)) {
        val step = if (field == TimerField.Rounds) ROUND_STEP else SECOND_STEP
        for (delta in listOf(step, -step)) {
          val next = edit(format, start, field, delta)
          assertEquals(emptyList(), validate(format, next), "$format $field $delta -> $next")
        }
      }
    }
  }

  @Test
  fun `first press on an unset emom interval sets 60 seconds in both directions`() {
    assertEquals(
      60,
      edit(BlockFormat.Emom, timer(), TimerField.IntervalSec, SECOND_STEP).intervalSec,
    )
    assertEquals(
      60,
      edit(BlockFormat.Emom, timer(), TimerField.IntervalSec, -SECOND_STEP).intervalSec,
    )
  }

  @Test
  fun `first press on unset tabata fields sets 20 seconds 10 seconds and 8 rounds`() {
    val empty = timer()
    assertEquals(20, edit(BlockFormat.Tabata, empty, TimerField.WorkSec, SECOND_STEP).workSec)
    assertEquals(20, edit(BlockFormat.Tabata, empty, TimerField.WorkSec, -SECOND_STEP).workSec)
    assertEquals(10, edit(BlockFormat.Tabata, empty, TimerField.RestSec, SECOND_STEP).restSec)
    assertEquals(8, edit(BlockFormat.Tabata, empty, TimerField.Rounds, ROUND_STEP).rounds)
    assertEquals(8, edit(BlockFormat.Tabata, empty, TimerField.Rounds, -ROUND_STEP).rounds)
  }

  @Test
  fun `formats and fields without a default still start at the field minimum`() {
    assertEquals(
      SECOND_STEP,
      edit(BlockFormat.Amrap, timer(), TimerField.DurationSec, SECOND_STEP).durationSec,
    )
    assertEquals(
      SECOND_STEP,
      edit(BlockFormat.Intervals, timer(), TimerField.WorkSec, SECOND_STEP).workSec,
    )
    assertEquals(0, edit(BlockFormat.Intervals, timer(), TimerField.RestSec, SECOND_STEP).restSec)
    assertEquals(1, edit(BlockFormat.Intervals, timer(), TimerField.Rounds, ROUND_STEP).rounds)
    assertNull(formatDefault(BlockFormat.Amrap, TimerField.DurationSec))
    assertNull(formatDefault(BlockFormat.Intervals, TimerField.WorkSec))
    assertNull(formatDefault(BlockFormat.Emom, TimerField.Rounds))
    assertNull(formatDefault(BlockFormat.Tabata, TimerField.IntervalSec))
  }

  @Test
  fun `a filled emom interval steps from its value not from the default`() {
    assertEquals(
      60,
      edit(BlockFormat.Emom, timer(intervalSec = 45), TimerField.IntervalSec, SECOND_STEP)
        .intervalSec,
    )
    assertEquals(
      30,
      edit(BlockFormat.Emom, timer(intervalSec = 45), TimerField.IntervalSec, -SECOND_STEP)
        .intervalSec,
    )
  }

  @Test
  fun `a default that does not fit the block leaves the field unset`() {
    val state = TimerEditState(BlockFormat.Emom, timer(rounds = limits.maxRounds))
    assertNull(timedBlockSeconds(state.format, state.timer))
    assertSame(
      state,
      TimerEditReducer.reduce(state, TimerEditEvent.Field(TimerField.IntervalSec, SECOND_STEP)),
    )
    assertNull(
      edit(BlockFormat.Emom, timer(rounds = limits.maxRounds), TimerField.IntervalSec, -SECOND_STEP)
        .intervalSec,
    )
  }

  @Test
  fun `all tabata defaults together give a timer the validator accepts`() {
    val defaulted =
      edit(BlockFormat.Tabata, timer(), TimerField.WorkSec, SECOND_STEP)
        .let { edit(BlockFormat.Tabata, it, TimerField.RestSec, SECOND_STEP) }
        .let { edit(BlockFormat.Tabata, it, TimerField.Rounds, ROUND_STEP) }
    assertEquals(timer(workSec = 20, restSec = 10, rounds = 8), defaulted)
    assertEquals(emptyList(), validate(BlockFormat.Tabata, defaulted))
  }

  private fun validate(format: BlockFormat, timer: TimerSpec): List<String> {
    val item =
      Item(
        exerciseId = "run",
        newExercise = null,
        sets = null,
        reps = 10,
        timeSec = null,
        distanceM = null,
        calories = null,
        load = null,
        restSec = null,
        note = null,
      )
    val block = Block(BlockKind.Metcon, format, timer, listOf(item), null)
    val plan = WorkoutPlan("Plan", "Because", 60, listOf(block))
    return WorkoutValidator(mapOf("run" to listOf(listOf(Equipment.Bodyweight))), emptySet())
      .validate(plan, null)
  }
}
