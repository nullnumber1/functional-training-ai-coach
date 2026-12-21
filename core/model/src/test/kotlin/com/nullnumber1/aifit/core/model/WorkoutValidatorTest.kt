package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WorkoutValidatorTest {

  private val catalog =
    mapOf(
      "air_squat" to listOf(listOf(Equipment.Bodyweight)),
      "row" to listOf(listOf(Equipment.Rower)),
      "ring_row" to listOf(listOf(Equipment.Rings)),
      "goblet" to listOf(listOf(Equipment.Dumbbell), listOf(Equipment.Kettlebell)),
    )
  private val availableEquipment = setOf(Equipment.Rower)
  private val validator = WorkoutValidator(catalog, availableEquipment)

  private val noTimer = TimerSpec(null, null, null, null, null, null)

  private fun item(
    id: String? = "air_squat",
    reps: Int? = 10,
    sets: Int? = null,
    load: Load? = null,
    new: NewExercise? = null,
    timeSec: Int? = null,
    distanceM: Int? = null,
    calories: Int? = null,
    restSec: Int? = null,
  ) = Item(id, new, sets, reps, timeSec, distanceM, calories, load, restSec, null)

  private fun block(
    format: BlockFormat,
    timer: TimerSpec = noTimer,
    items: List<Item> = listOf(item()),
  ) = Block(BlockKind.Metcon, format, timer, items, null)

  private fun plan(vararg blocks: Block, minutes: Int = 40) =
    WorkoutPlan("Session", "Because.", minutes, blocks.toList())

  private fun problems(vararg blocks: Block, minutes: Int = 40, target: Int? = null) =
    validator.validate(plan(*blocks, minutes = minutes), target)

  private fun problemsWith(
    limits: WorkoutValidator.Limits,
    vararg blocks: Block,
    minutes: Int = 40,
    target: Int? = null,
  ) =
    WorkoutValidator(catalog, availableEquipment, limits)
      .validate(plan(*blocks, minutes = minutes), target)

  private val amrap10 = block(BlockFormat.Amrap, noTimer.copy(durationSec = 600))

  private fun runValidator(available: Set<Equipment>) =
    WorkoutValidator(
      catalog +
        ("outdoor_run" to listOf(listOf(Equipment.RunningRoute))) +
        ("treadmill_run" to listOf(listOf(Equipment.Treadmill))),
      available,
    )

  private fun runPlan(
    id: String,
    distanceM: Int? = 5_000,
    timeSec: Int? = null,
    timeCapSec: Int? = null,
  ) =
    WorkoutPlan(
      "Easy Run",
      "Cardio week.",
      40,
      listOf(
        Block(
          BlockKind.Metcon,
          BlockFormat.ForTime,
          if (timeCapSec == null) noTimer else noTimer.copy(timeCapSec = timeCapSec),
          listOf(Item(id, null, 1, null, timeSec, distanceM, null, null, null, null)),
          null,
        ),
      ),
    )

  @Test
  fun `valid plan has no problems`() {
    assertEquals(emptyList(), problems(amrap10, target = 40))
  }

  @Test
  fun `structure check covers only blocks items and timer`() {
    val historical =
      WorkoutPlan(
        title = " ",
        rationale = "",
        estimatedMinutes = 0,
        blocks = listOf(amrap10.copy(items = listOf(item(reps = 0)))),
      )
    assertEquals(emptyList(), validator.validateStructure(historical))
    assertEquals(
      listOf("no blocks"),
      validator.validateStructure(historical.copy(blocks = emptyList())),
    )
    assertEquals(
      listOf("blocks[0] has no items"),
      validator.validateStructure(
        historical.copy(blocks = listOf(amrap10.copy(items = emptyList()))),
      ),
    )
    assertEquals(
      listOf("blocks[0]: timer.durationSec 0 is outside 1..3600"),
      validator.validateStructure(
        historical.copy(blocks = listOf(block(BlockFormat.Amrap, noTimer.copy(durationSec = 0)))),
      ),
    )
  }

  @Test
  fun `blank texts, non positive minutes and empty blocks are reported`() {
    val result = validator.validate(WorkoutPlan(" ", "", 0, emptyList()), null)
    assertEquals(
      listOf(
        "title is blank",
        "rationale is blank",
        "estimatedMinutes must be positive",
        "no blocks",
      ),
      result,
    )
  }

  @Test
  fun `format specific timer fields are required except the optional for_time cap`() {
    assertEquals(
      listOf("blocks[0]: Emom needs timer.intervalSec", "blocks[0]: Emom needs timer.rounds"),
      problems(block(BlockFormat.Emom)),
    )
    assertEquals(emptyList(), problems(block(BlockFormat.ForTime)))
    assertEquals(
      listOf(
        "blocks[0]: Tabata needs timer.workSec",
        "blocks[0]: Tabata needs timer.restSec",
        "blocks[0]: Tabata needs timer.rounds",
      ),
      problems(block(BlockFormat.Tabata)),
    )
  }

  @Test
  fun `timer values outside limits are reported`() {
    val emom = block(BlockFormat.Emom, noTimer.copy(intervalSec = 0, rounds = 101))
    assertEquals(
      listOf(
        "blocks[0]: timer.intervalSec 0 is outside 1..600",
        "blocks[0]: timer.rounds 101 is outside 1..100",
      ),
      problems(emom),
    )
    val long = block(BlockFormat.Emom, noTimer.copy(intervalSec = 600, rounds = 7))
    assertEquals(listOf("blocks[0]: block lasts 4200s, longer than 3600s"), problems(long))
    val negativeRest =
      block(BlockFormat.Intervals, noTimer.copy(workSec = 30, restSec = -5, rounds = 4))
    assertEquals(listOf("blocks[0]: timer.restSec -5 is outside 0..600"), problems(negativeRest))
  }

  @Test
  fun `exercise reference rules`() {
    val both = item(new = NewExercise("X", MovementPattern.Core, listOf(Equipment.Bodyweight), "d"))
    assertEquals(
      listOf("blocks[0].items[0]: set either exerciseId or newExercise, not both"),
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(both))),
    )
    assertEquals(
      listOf("blocks[0].items[0]: exerciseId or newExercise is required"),
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item(id = null)))),
    )
    assertEquals(
      listOf("blocks[0].items[0]: unknown exerciseId 'deadlift'"),
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item(id = "deadlift")))),
    )
    assertEquals(
      listOf("blocks[0].items[0]: 'ring_row' needs unavailable equipment Rings"),
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item(id = "ring_row")))),
    )
  }

  @Test
  fun `a plan naming Lying_Hamstring is rejected when partner exercises are not in the catalog`() {
    val problems =
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item(id = "Lying_Hamstring"))))
    assertTrue(
      problems.any { "unknown exerciseId 'Lying_Hamstring'" in it },
      "$problems",
    )
  }

  @Test
  fun `catalog problems accept the exercise when any option is available`() {
    val withKettlebell = WorkoutValidator(catalog, setOf(Equipment.Kettlebell))
    assertEquals(
      emptyList(),
      withKettlebell.validate(
        plan(block(BlockFormat.Amrap, amrap10.timer, listOf(item(id = "goblet")))),
        null,
      ),
    )
    val dumbbellOnly =
      WorkoutValidator(
        catalog + ("db_row" to listOf(listOf(Equipment.Dumbbell))),
        setOf(Equipment.Kettlebell),
      )
    assertEquals(
      listOf("blocks[0].items[0]: 'db_row' needs unavailable equipment Dumbbell"),
      dumbbellOnly.validate(
        plan(block(BlockFormat.Amrap, amrap10.timer, listOf(item(id = "db_row")))),
        null,
      ),
    )
  }

  @Test
  fun `new exercise must be described and use available equipment`() {
    val bad =
      item(id = null, new = NewExercise(" ", MovementPattern.Core, listOf(Equipment.Rings), ""))
    assertEquals(
      listOf(
        "blocks[0].items[0]: newExercise.name is blank",
        "blocks[0].items[0]: newExercise.description is blank",
        "blocks[0].items[0]: newExercise needs unavailable equipment Rings",
      ),
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(bad))),
    )
    val noEquipment =
      item(id = null, new = NewExercise("Crawl", MovementPattern.Locomotion, emptyList(), "d"))
    assertEquals(
      listOf("blocks[0].items[0]: newExercise.equipment is empty (use bodyweight)"),
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(noEquipment))),
    )
  }

  @Test
  fun `dose rules`() {
    assertEquals(
      listOf("blocks[0].items[0]: one of reps, timeSec, distanceM, calories is required"),
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item(reps = null)))),
    )
    assertEquals(
      listOf("blocks[0].items[0]: reps, timeSec, distanceM and calories must be positive"),
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item(reps = 0)))),
    )
  }

  @Test
  fun `sets format needs sets and reps or time`() {
    assertEquals(
      listOf("blocks[0].items[0]: format sets needs item.sets"),
      problems(block(BlockFormat.Sets)),
    )
    val onlyTime = item(reps = null, sets = 3, timeSec = 30)
    assertEquals(emptyList(), problems(block(BlockFormat.Sets, items = listOf(onlyTime))))
    assertEquals(
      listOf("blocks[0].items[0]: sets 13 is outside 1..12"),
      problems(block(BlockFormat.Sets, items = listOf(item(sets = 13)))),
    )
  }

  @Test
  fun `load must set exactly one valid value`() {
    fun withLoad(load: Load) =
      problems(block(BlockFormat.Sets, items = listOf(item(sets = 3, load = load))))
    assertEquals(
      listOf("blocks[0].items[0]: load must set exactly one of kg, rpe, percent1rm"),
      withLoad(Load(null, null, null)),
    )
    assertEquals(
      listOf("blocks[0].items[0]: load must set exactly one of kg, rpe, percent1rm"),
      withLoad(Load(60.0, 7.0, null)),
    )
    assertEquals(
      listOf("blocks[0].items[0]: load.kg -5.0 is outside (0, 400.0]"),
      withLoad(Load(-5.0, null, null)),
    )
    assertEquals(
      listOf("blocks[0].items[0]: load.rpe 11.0 is outside 1..10"),
      withLoad(Load(null, 11.0, null)),
    )
    assertEquals(
      listOf("blocks[0].items[0]: load.percent1rm 120.0 is outside 1..100"),
      withLoad(Load(null, null, 120.0)),
    )
  }

  @Test
  fun `duration must match the check-in target`() {
    assertEquals(
      listOf("estimatedMinutes 75 is not within 10 of the target 60"),
      problems(amrap10, minutes = 75, target = 60),
    )
    assertEquals(
      listOf("estimatedMinutes 5 is not within 10 of the target 60"),
      problems(amrap10, minutes = 5, target = 60),
    )
    val fortyMinutes = block(BlockFormat.Amrap, noTimer.copy(durationSec = 2400))
    assertEquals(
      listOf("blocks take 80 min, more than the target 40"),
      problems(fortyMinutes, fortyMinutes, minutes = 40, target = 40),
    )
  }

  @Test
  fun `tabata length excludes the rest after the last round`() {
    val tabata = block(BlockFormat.Tabata, noTimer.copy(workSec = 600, restSec = 600, rounds = 4))
    // 4 × 600 work + 3 × 600 rest = 4200 s (not 4800): the rest after the last round is excluded.
    assertEquals(listOf("blocks[0]: block lasts 4200s, longer than 3600s"), problems(tabata))
  }

  @Test
  fun `estimatedSeconds covers untimed sets and flow and timed formats`() {
    val sets =
      block(
        BlockFormat.Sets,
        items =
          listOf(item(reps = 10, sets = 4, restSec = 90), item(reps = 8, sets = 4, restSec = 90)),
      )
    // 4 × (10 × 3 + 90 + 15) + 4 × (8 × 3 + 90 + 15) = 1056 s, including transitions; a timer,
    // when set, wins over the estimate.
    assertEquals(1056, estimatedSeconds(sets))
    assertEquals(900, estimatedSeconds(sets.copy(timer = noTimer.copy(durationSec = 900))))

    val flow =
      block(
        BlockFormat.Flow,
        items =
          listOf(item(reps = null, timeSec = 120), item(reps = null, timeSec = 60, restSec = 30)),
      )
    // An unset sets count is one; work prefers timeSec over reps, and rest and the transition are
    // per set: (120 + 15) + (60 + 30 + 15) = 240 s.
    assertEquals(240, estimatedSeconds(flow))
    assertEquals(0, estimatedSeconds(block(BlockFormat.Amrap)))
    assertEquals(600, estimatedSeconds(amrap10))
  }

  @Test
  fun `untimed sets blocks are counted towards the target`() {
    val heavy = item(reps = 10, sets = 12, restSec = 90)
    val lighter = item(reps = 8, sets = 12, restSec = 90)
    val sets = block(BlockFormat.Sets, items = listOf(heavy, lighter))
    // 12 × (30 + 90 + 15) + 12 × (24 + 90 + 15) = 3168 s = 52 min, over the target plus tolerance.
    assertEquals(
      listOf("blocks take 52 min, more than the target 20"),
      problems(sets, minutes = 20, target = 20),
    )
    // With a timer the estimate is 900 s, so the same items fit the target.
    assertEquals(
      emptyList(),
      problems(sets.copy(timer = noTimer.copy(durationSec = 900)), minutes = 20, target = 20),
    )
  }

  @Test
  fun `flow without a timer counts item time towards the target`() {
    val flow =
      block(
        BlockFormat.Flow,
        items = listOf(item(reps = null, timeSec = 180), item(reps = null, timeSec = 120)),
      )
    assertEquals(
      listOf("blocks take 5 min, more than the target 2"),
      problemsWith(
        WorkoutValidator.Limits(minutesTolerance = 0),
        flow,
        minutes = 2,
        target = 2,
      ),
    )
  }

  @Test
  fun `upper dose limits accept the boundary and reject the next value`() {
    fun problemsFor(item: Item) = problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item)))
    assertEquals(emptyList(), problemsFor(item(reps = 100)))
    assertEquals(
      listOf("blocks[0].items[0]: reps 101 is outside 1..100"),
      problemsFor(item(reps = 101)),
    )
    assertEquals(emptyList(), problemsFor(item(reps = null, timeSec = 3600)))
    assertEquals(
      listOf("blocks[0].items[0]: timeSec 3601 is outside 1..3600"),
      problemsFor(item(reps = null, timeSec = 3601)),
    )
    assertEquals(emptyList(), problemsFor(item(reps = null, distanceM = 10_000)))
    assertEquals(
      listOf("blocks[0].items[0]: distanceM 10001 is outside 1..10000"),
      problemsFor(item(reps = null, distanceM = 10_001)),
    )
    assertEquals(emptyList(), problemsFor(item(reps = null, calories = 300)))
    assertEquals(
      listOf("blocks[0].items[0]: calories 301 is outside 1..300"),
      problemsFor(item(reps = null, calories = 301)),
    )
  }

  @Test
  fun `intervals with one round exclude the trailing rest`() {
    val one = block(BlockFormat.Intervals, noTimer.copy(workSec = 600, restSec = 600, rounds = 1))
    assertEquals(600, estimatedSeconds(one))
    val two = one.copy(timer = one.timer.copy(rounds = 2))
    assertEquals(1800, estimatedSeconds(two))
    assertEquals(emptyList(), problems(one))
  }

  @Test
  fun `item rest seconds allow zero and stop at the limit`() {
    assertEquals(
      emptyList(),
      problems(block(BlockFormat.Sets, items = listOf(item(sets = 3, restSec = 0)))),
    )
    assertEquals(
      listOf("blocks[0].items[0]: restSec 601 is outside 0..600"),
      problems(block(BlockFormat.Sets, items = listOf(item(sets = 3, restSec = 601)))),
    )
  }

  @Test
  fun `estimated sets length does not trigger the single block timer limit`() {
    val longSets =
      block(BlockFormat.Sets, items = listOf(item(sets = 12, reps = 100, restSec = 600)))
    // 12 × (100 × 3 + 600 + 15) = 10980 s: a rough estimate, never a per-block rejection.
    assertEquals(10_980, estimatedSeconds(longSets))
    assertEquals(emptyList(), problems(longSets))
  }

  @Test
  fun `a one block outdoor run is accepted at a place with a running route`() {
    assertEquals(
      emptyList(),
      runValidator(setOf(Equipment.RunningRoute)).validate(runPlan("outdoor_run"), 40),
    )
  }

  @Test
  fun `a one block treadmill run is accepted at a place with a treadmill`() {
    assertEquals(
      emptyList(),
      runValidator(setOf(Equipment.Treadmill)).validate(runPlan("treadmill_run"), 40),
    )
  }

  @Test
  fun `a run at a place with no route and no treadmill is rejected with the place reason`() {
    val problems = runValidator(setOf(Equipment.Barbell)).validate(runPlan("outdoor_run"), 40)

    assertTrue(
      problems.any { "'outdoor_run' needs a running route at this place" in it },
      "$problems",
    )
    assertTrue(
      runValidator(setOf(Equipment.Barbell)).validate(runPlan("treadmill_run"), 40).any {
        "'treadmill_run' needs a treadmill at this place" in it
      },
    )
  }

  @Test
  fun `a run session needs a distance or a time`() {
    val problems =
      runValidator(setOf(Equipment.RunningRoute))
        .validate(runPlan("outdoor_run", distanceM = null), 40)

    assertTrue(problems.any { "run session needs distanceM or timeSec" in it }, "$problems")
    assertEquals(
      emptyList(),
      runValidator(setOf(Equipment.RunningRoute))
        .validate(runPlan("outdoor_run", distanceM = null, timeSec = 1_800), 40),
    )
  }

  @Test
  fun `a run session must be one metcon for time round`() {
    val strengthRun =
      WorkoutPlan(
        "Run Reps",
        "Cardio week.",
        40,
        listOf(
          Block(
            BlockKind.Strength,
            BlockFormat.Sets,
            noTimer,
            listOf(item(id = "outdoor_run", sets = 1, reps = 10, distanceM = 5_000)),
            null,
          ),
        ),
      )
    val problems = runValidator(setOf(Equipment.RunningRoute)).validate(strengthRun, 40)
    assertTrue(problems.any { "run session needs kind metcon" in it }, "$problems")
    assertTrue(problems.any { "run session needs format for_time" in it }, "$problems")

    val planned = runPlan("outdoor_run")
    val twoSets =
      planned.copy(
        blocks =
          planned.blocks.map { block ->
            block.copy(items = block.items.map { it.copy(sets = 2) })
          },
      )
    assertTrue(
      runValidator(setOf(Equipment.RunningRoute)).validate(twoSets, 40).any {
        "run session needs one round" in it
      },
    )
    val twoRounds =
      planned.copy(
        blocks = planned.blocks.map { block -> block.copy(timer = block.timer.copy(rounds = 2)) },
      )
    assertTrue(
      runValidator(setOf(Equipment.RunningRoute)).validate(twoRounds, 40).any {
        "run session needs one round" in it
      },
    )
  }

  @Test
  fun `a run session longer than the check in target is rejected`() {
    val problems =
      runValidator(setOf(Equipment.RunningRoute))
        .validate(runPlan("outdoor_run", timeCapSec = 3_600), 40)

    assertTrue(problems.any { "more than the target 40" in it }, "$problems")
  }

  @Test
  fun `a run session time without a cap must fit the check in target`() {
    val validator = runValidator(setOf(Equipment.RunningRoute))
    val tooLong = validator.validate(runPlan("outdoor_run", distanceM = null, timeSec = 3_600), 40)

    assertTrue(
      tooLong.any { "run session timeSec 3600 is outside the target 40" in it },
      "$tooLong",
    )
    val within = validator.validate(runPlan("outdoor_run", distanceM = null, timeSec = 1_800), 40)
    assertTrue(within.none { "outside the target" in it }, "$within")
  }

  // Limits are pinned at their exact boundary and one step either side, so an off-by-one in the
  // comparison changes a result.

  @Test
  fun `amrap and intervals need their timer fields`() {
    assertEquals(
      listOf("blocks[0]: Amrap needs timer.durationSec"),
      problems(block(BlockFormat.Amrap)),
    )
    assertEquals(emptyList(), problems(amrap10))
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
  fun `timer fields accept their limits and reject one step outside`() {
    fun timerProblems(format: BlockFormat, timer: TimerSpec) = problems(block(format, timer))
    fun setsTimerProblems(timer: TimerSpec) =
      problems(block(BlockFormat.Sets, timer, listOf(item(sets = 3))))
    val forTime = BlockFormat.ForTime

    assertEquals(
      listOf("blocks[0]: timer.durationSec 0 is outside 1..3600"),
      timerProblems(forTime, noTimer.copy(durationSec = 0)),
    )
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(durationSec = 1)))
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(durationSec = 3600)))
    assertEquals(
      listOf("blocks[0]: timer.durationSec 3601 is outside 1..3600"),
      timerProblems(forTime, noTimer.copy(durationSec = 3601)),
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

    assertEquals(
      listOf("blocks[0]: timer.intervalSec 0 is outside 1..600"),
      timerProblems(forTime, noTimer.copy(intervalSec = 0)),
    )
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(intervalSec = 1)))
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(intervalSec = 600)))
    assertEquals(
      listOf("blocks[0]: timer.intervalSec 601 is outside 1..600"),
      timerProblems(forTime, noTimer.copy(intervalSec = 601)),
    )

    assertEquals(
      listOf("blocks[0]: timer.workSec 0 is outside 1..600"),
      timerProblems(forTime, noTimer.copy(workSec = 0)),
    )
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(workSec = 1)))
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(workSec = 600)))
    assertEquals(
      listOf("blocks[0]: timer.workSec 601 is outside 1..600"),
      timerProblems(forTime, noTimer.copy(workSec = 601)),
    )

    assertEquals(
      listOf("blocks[0]: timer.restSec -1 is outside 0..600"),
      timerProblems(forTime, noTimer.copy(restSec = -1)),
    )
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(restSec = 0)))
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(restSec = 600)))
    assertEquals(
      listOf("blocks[0]: timer.restSec 601 is outside 0..600"),
      timerProblems(forTime, noTimer.copy(restSec = 601)),
    )

    assertEquals(
      listOf("blocks[0]: timer.rounds 0 is outside 1..100"),
      timerProblems(forTime, noTimer.copy(rounds = 0)),
    )
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(rounds = 1)))
    assertEquals(emptyList(), timerProblems(forTime, noTimer.copy(rounds = 100)))
    assertEquals(
      listOf("blocks[0]: timer.rounds 101 is outside 1..100"),
      timerProblems(forTime, noTimer.copy(rounds = 101)),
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
    assertEquals(
      emptyList(),
      validator.validate(runPlan("outdoor_run", distanceM = null, timeSec = 3_000), 40),
    )
    assertEquals(
      listOf("run session timeSec 3001 is outside the target 40"),
      validator.validate(runPlan("outdoor_run", distanceM = null, timeSec = 3_001), 40),
    )
    assertEquals(emptyList(), validator.validate(runPlan("outdoor_run", timeCapSec = 3_000), 40))
    assertEquals(
      listOf(
        "run session timeCapSec 3001 is outside the target 40",
        "blocks take 50 min, more than the target 40",
      ),
      validator.validate(runPlan("outdoor_run", timeCapSec = 3_001), 40),
    )
    // A time well inside the target would be rejected only if tolerance were subtracted.
    assertEquals(
      emptyList(),
      validator.validate(runPlan("outdoor_run", distanceM = null, timeSec = 2_400), 40),
    )
    assertEquals(emptyList(), validator.validate(runPlan("outdoor_run", timeCapSec = 2_400), 40))
    // Without a target there is nothing to compare against.
    assertEquals(
      emptyList(),
      validator.validate(runPlan("outdoor_run", distanceM = null, timeSec = 3_001), null),
    )
  }

  @Test
  fun `load kg must be positive and at most the maximum`() {
    fun withKg(kg: Double) =
      problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item(load = Load(kg, null, null)))))

    assertEquals(listOf("blocks[0].items[0]: load.kg 0.0 is outside (0, 400.0]"), withKg(0.0))
    assertEquals(emptyList(), withKg(Double.MIN_VALUE))
    assertEquals(emptyList(), withKg(400.0))
    assertEquals(listOf("blocks[0].items[0]: load.kg 400.5 is outside (0, 400.0]"), withKg(400.5))
  }

  @Test
  fun `dose values are positive and within their upper limits`() {
    fun doseProblems(item: Item) = problems(block(BlockFormat.Amrap, amrap10.timer, listOf(item)))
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
    val pressBlock = block(BlockFormat.Amrap, amrap10.timer, listOf(item(id = "press")))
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
          plan(block(BlockFormat.Amrap, amrap10.timer, listOf(item(id = "stretch")))),
          null,
        ),
    )
  }
}
