package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Boundary cases for the limits of [WorkoutValidator]: every limit is pinned at its exact value and
 * one step either side, so an off-by-one in a comparison changes a result. Expected values are
 * written by hand from the KDoc of the validator and requirements §5.2.
 */
class WorkoutValidatorLimitsTest {

  private val catalog =
    mapOf(
      "air_squat" to listOf(listOf(Equipment.Bodyweight)),
      "goblet" to listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
    )
  private val validator = WorkoutValidator(catalog, emptySet())

  private val noTimer = TimerSpec(null, null, null, null, null, null)

  private fun item(
    id: String? = "air_squat",
    reps: Int? = 10,
    sets: Int? = null,
    load: Load? = null,
    timeSec: Int? = null,
    distanceM: Int? = null,
    calories: Int? = null,
    restSec: Int? = null,
  ) = Item(id, null, sets, reps, timeSec, distanceM, calories, load, restSec, null)

  private fun block(
    format: BlockFormat,
    timer: TimerSpec = noTimer,
    items: List<Item> = listOf(item()),
  ) = Block(BlockKind.Metcon, format, timer, items, null)

  private fun plan(vararg blocks: Block, minutes: Int = 40) =
    WorkoutPlan("Session", "Because.", minutes, blocks.toList())

  private fun problems(vararg blocks: Block, minutes: Int = 40, target: Int? = null) =
    validator.validate(plan(*blocks, minutes = minutes), target)

  private fun runValidator(available: Set<Equipment>) =
    WorkoutValidator(catalog + ("outdoor_run" to listOf(listOf(Equipment.RunningRoute))), available)

  private fun runPlan(distanceM: Int? = 5_000, timeSec: Int? = null, timeCapSec: Int? = null) =
    WorkoutPlan(
      "Easy Run",
      "Cardio week.",
      40,
      listOf(
        Block(
          BlockKind.Metcon,
          BlockFormat.ForTime,
          if (timeCapSec == null) noTimer else noTimer.copy(timeCapSec = timeCapSec),
          listOf(Item("outdoor_run", null, 1, null, timeSec, distanceM, null, null, null, null)),
          null,
        ),
      ),
    )

  @Test
  fun `amrap and intervals need their timer fields`() {
    assertEquals(
      listOf("blocks[0]: Amrap needs timer.durationSec"),
      problems(block(BlockFormat.Amrap)),
    )
    assertEquals(
      emptyList(),
      problems(block(BlockFormat.Amrap, noTimer.copy(durationSec = 600))),
    )
    assertEquals(
      listOf(
        "blocks[0]: Intervals needs timer.workSec",
        "blocks[0]: Intervals needs timer.restSec",
        "blocks[0]: Intervals needs timer.rounds",
      ),
      problems(block(BlockFormat.Intervals)),
    )
  }

  @Test
  fun `timer duration and cap fields accept their limits and reject one step outside`() {
    fun timerProblems(timer: TimerSpec) = problems(block(BlockFormat.ForTime, timer))
    fun setsTimerProblems(timer: TimerSpec) =
      problems(block(BlockFormat.Sets, timer, listOf(item(sets = 3))))

    assertEquals(
      listOf("blocks[0]: timer.durationSec 0 is outside 1..3600"),
      timerProblems(noTimer.copy(durationSec = 0)),
    )
    assertEquals(emptyList(), timerProblems(noTimer.copy(durationSec = 1)))
    assertEquals(emptyList(), timerProblems(noTimer.copy(durationSec = 3600)))
    assertEquals(
      listOf("blocks[0]: timer.durationSec 3601 is outside 1..3600"),
      timerProblems(noTimer.copy(durationSec = 3601)),
    )

    assertEquals(
      listOf("blocks[0]: timer.timeCapSec 0 is outside 1..3600"),
      setsTimerProblems(noTimer.copy(timeCapSec = 0)),
    )
    assertEquals(emptyList(), setsTimerProblems(noTimer.copy(timeCapSec = 1)))
    assertEquals(emptyList(), setsTimerProblems(noTimer.copy(timeCapSec = 3600)))
    assertEquals(
      listOf("blocks[0]: timer.timeCapSec 3601 is outside 1..3600"),
      setsTimerProblems(noTimer.copy(timeCapSec = 3601)),
    )
  }

  @Test
  fun `timer interval and work fields accept their limits and reject one step outside`() {
    fun timerProblems(timer: TimerSpec) = problems(block(BlockFormat.ForTime, timer))

    assertEquals(
      listOf("blocks[0]: timer.intervalSec 0 is outside 1..600"),
      timerProblems(noTimer.copy(intervalSec = 0)),
    )
    assertEquals(emptyList(), timerProblems(noTimer.copy(intervalSec = 1)))
    assertEquals(emptyList(), timerProblems(noTimer.copy(intervalSec = 600)))
    assertEquals(
      listOf("blocks[0]: timer.intervalSec 601 is outside 1..600"),
      timerProblems(noTimer.copy(intervalSec = 601)),
    )

    assertEquals(
      listOf("blocks[0]: timer.workSec 0 is outside 1..600"),
      timerProblems(noTimer.copy(workSec = 0)),
    )
    assertEquals(emptyList(), timerProblems(noTimer.copy(workSec = 1)))
    assertEquals(emptyList(), timerProblems(noTimer.copy(workSec = 600)))
    assertEquals(
      listOf("blocks[0]: timer.workSec 601 is outside 1..600"),
      timerProblems(noTimer.copy(workSec = 601)),
    )
  }

  @Test
  fun `timer rest and rounds fields accept their limits and reject one step outside`() {
    fun timerProblems(timer: TimerSpec) = problems(block(BlockFormat.ForTime, timer))

    assertEquals(
      listOf("blocks[0]: timer.restSec -1 is outside 0..600"),
      timerProblems(noTimer.copy(restSec = -1)),
    )
    assertEquals(emptyList(), timerProblems(noTimer.copy(restSec = 0)))
    assertEquals(emptyList(), timerProblems(noTimer.copy(restSec = 600)))
    assertEquals(
      listOf("blocks[0]: timer.restSec 601 is outside 0..600"),
      timerProblems(noTimer.copy(restSec = 601)),
    )

    assertEquals(
      listOf("blocks[0]: timer.rounds 0 is outside 1..100"),
      timerProblems(noTimer.copy(rounds = 0)),
    )
    assertEquals(emptyList(), timerProblems(noTimer.copy(rounds = 1)))
    assertEquals(emptyList(), timerProblems(noTimer.copy(rounds = 100)))
    assertEquals(
      listOf("blocks[0]: timer.rounds 101 is outside 1..100"),
      timerProblems(noTimer.copy(rounds = 101)),
    )
  }

  @Test
  fun `a block exactly at the max length is accepted and one second over is rejected`() {
    // 6 × 600 work + 5 × 0 rest = 3600 s.
    val exact = block(BlockFormat.Intervals, noTimer.copy(workSec = 600, restSec = 0, rounds = 6))
    assertEquals(emptyList(), problems(exact))
    // 7 × 511 work + 6 × 4 rest = 3601 s.
    val over = block(BlockFormat.Intervals, noTimer.copy(workSec = 511, restSec = 4, rounds = 7))
    assertEquals(listOf("blocks[0]: block lasts 3601s, longer than 3600s"), problems(over))
  }

  @Test
  fun `block total time is limited at the target plus tolerance`() {
    // Target 40 min + 10 min tolerance = 50 min = 3000 s.
    val exact = block(BlockFormat.Amrap, noTimer.copy(durationSec = 3_000))
    assertEquals(emptyList(), problems(exact, minutes = 40, target = 40))
    val over = block(BlockFormat.Amrap, noTimer.copy(durationSec = 3_001))
    assertEquals(
      listOf("blocks take 50 min, more than the target 40"),
      problems(over, minutes = 40, target = 40),
    )
  }

  @Test
  fun `run session time and cap are limited at the target plus tolerance`() {
    val validator = runValidator(setOf(Equipment.RunningRoute))
    // Target 40 min + 10 min tolerance = 3000 s.
    assertEquals(emptyList(), validator.validate(runPlan(distanceM = null, timeSec = 3_000), 40))
    assertEquals(
      listOf("run session timeSec 3001 is outside the target 40"),
      validator.validate(runPlan(distanceM = null, timeSec = 3_001), 40),
    )
    assertEquals(emptyList(), validator.validate(runPlan(timeCapSec = 3_000), 40))
    assertEquals(
      listOf(
        "run session timeCapSec 3001 is outside the target 40",
        "blocks take 50 min, more than the target 40",
      ),
      validator.validate(runPlan(timeCapSec = 3_001), 40),
    )
    // A time well inside the target would be rejected only if tolerance were subtracted.
    assertEquals(emptyList(), validator.validate(runPlan(distanceM = null, timeSec = 2_400), 40))
    assertEquals(emptyList(), validator.validate(runPlan(timeCapSec = 2_400), 40))
    // Without a target there is nothing to compare against.
    assertEquals(emptyList(), validator.validate(runPlan(distanceM = null, timeSec = 3_001), null))
  }

  @Test
  fun `dose and load values are limited`() {
    fun doseProblems(item: Item) =
      problems(block(BlockFormat.Amrap, noTimer.copy(durationSec = 600), listOf(item)))
    val notPositive = "blocks[0].items[0]: reps, timeSec, distanceM and calories must be positive"

    assertEquals(listOf(notPositive), doseProblems(item(reps = 0)))
    assertEquals(emptyList(), doseProblems(item(reps = 1)))
    assertEquals(emptyList(), doseProblems(item(reps = 100)))
    assertEquals(
      listOf("blocks[0].items[0]: reps 101 is outside 1..100"),
      doseProblems(item(reps = 101)),
    )

    assertEquals(listOf(notPositive), doseProblems(item(reps = null, timeSec = 0)))
    assertEquals(emptyList(), doseProblems(item(reps = null, timeSec = 1)))
    assertEquals(emptyList(), doseProblems(item(reps = null, timeSec = 3600)))
    assertEquals(
      listOf("blocks[0].items[0]: timeSec 3601 is outside 1..3600"),
      doseProblems(item(reps = null, timeSec = 3601)),
    )

    assertEquals(listOf(notPositive), doseProblems(item(reps = null, distanceM = 0)))
    assertEquals(emptyList(), doseProblems(item(reps = null, distanceM = 1)))
    assertEquals(emptyList(), doseProblems(item(reps = null, distanceM = 10_000)))
    assertEquals(
      listOf("blocks[0].items[0]: distanceM 10001 is outside 1..10000"),
      doseProblems(item(reps = null, distanceM = 10_001)),
    )

    assertEquals(listOf(notPositive), doseProblems(item(reps = null, calories = 0)))
    assertEquals(emptyList(), doseProblems(item(reps = null, calories = 1)))
    assertEquals(emptyList(), doseProblems(item(reps = null, calories = 300)))
    assertEquals(
      listOf("blocks[0].items[0]: calories 301 is outside 1..300"),
      doseProblems(item(reps = null, calories = 301)),
    )

    fun withKg(kg: Double) =
      problems(
        block(
          BlockFormat.Amrap,
          noTimer.copy(durationSec = 600),
          listOf(item(load = Load(kg, null, null))),
        ),
      )

    assertEquals(listOf("blocks[0].items[0]: load.kg 0.0 is outside (0, 400.0]"), withKg(0.0))
    assertEquals(emptyList(), withKg(Double.MIN_VALUE))
    assertEquals(emptyList(), withKg(400.0))
    assertEquals(listOf("blocks[0].items[0]: load.kg 400.5 is outside (0, 400.0]"), withKg(400.5))
  }

  @Test
  fun `sets count, set requirements and item rest are limited`() {
    fun setsProblem(sets: Int? = 3, reps: Int? = 10, timeSec: Int? = null, restSec: Int? = null) =
      problems(
        block(
          BlockFormat.Sets,
          items = listOf(item(sets = sets, reps = reps, timeSec = timeSec, restSec = restSec)),
        ),
      )

    assertEquals(listOf("blocks[0].items[0]: sets 0 is outside 1..12"), setsProblem(sets = 0))
    assertEquals(emptyList(), setsProblem(sets = 1))
    assertEquals(emptyList(), setsProblem(sets = 12))
    assertEquals(listOf("blocks[0].items[0]: sets 13 is outside 1..12"), setsProblem(sets = 13))

    assertEquals(
      listOf(
        "blocks[0].items[0]: one of reps, timeSec, distanceM, calories is required",
        "blocks[0].items[0]: format sets needs reps or timeSec",
      ),
      setsProblem(reps = null),
    )
    assertEquals(emptyList(), setsProblem(reps = null, timeSec = 30))

    assertEquals(
      listOf("blocks[0].items[0]: restSec -1 is outside 0..600"),
      setsProblem(restSec = -1),
    )
    assertEquals(emptyList(), setsProblem(restSec = 0))
    assertEquals(emptyList(), setsProblem(restSec = 600))
    assertEquals(
      listOf("blocks[0].items[0]: restSec 601 is outside 0..600"),
      setsProblem(restSec = 601),
    )
  }

  @Test
  fun `catalog accepts an available option and names the closest missing one`() {
    val press =
      catalog +
        ("press" to
          listOf(listOf(Equipment.Dumbbell, Equipment.Bench), listOf(Equipment.Kettlebell)))
    val pressBlock =
      block(BlockFormat.Amrap, noTimer.copy(durationSec = 600), listOf(item(id = "press")))
    // Both options are missing something; the second misses one item, the first two.
    assertEquals(
      listOf("blocks[0].items[0]: 'press' needs unavailable equipment Kettlebell"),
      WorkoutValidator(press, emptySet()).validate(plan(pressBlock), null),
    )
    // Only the second option is available.
    assertEquals(
      emptyList(),
      WorkoutValidator(press, setOf(Equipment.Kettlebell)).validate(plan(pressBlock), null),
    )
    // An exercise with no equipment options needs nothing.
    val stretch = catalog + ("stretch" to emptyList())
    assertEquals(
      emptyList(),
      WorkoutValidator(stretch, emptySet())
        .validate(
          plan(
            block(BlockFormat.Amrap, noTimer.copy(durationSec = 600), listOf(item(id = "stretch"))),
          ),
          null,
        ),
    )
  }

  @Test
  fun `catalog names the first option when two options miss the same number of items`() {
    val row =
      catalog +
        ("row" to
          listOf(listOf(Equipment.Rower), listOf(Equipment.Dumbbell), listOf(Equipment.Bench)))
    val rowBlock =
      block(BlockFormat.Amrap, noTimer.copy(durationSec = 600), listOf(item(id = "row")))
    // Every option misses one item; the tie keeps the first option in catalog order.
    assertEquals(
      listOf("blocks[0].items[0]: 'row' needs unavailable equipment Rower"),
      WorkoutValidator(row, emptySet()).validate(plan(rowBlock), null),
    )
  }
}
