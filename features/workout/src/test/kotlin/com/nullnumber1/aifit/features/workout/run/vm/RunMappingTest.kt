package com.nullnumber1.aifit.features.workout.run.vm

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.timer.FinishReason
import com.nullnumber1.aifit.core.timer.TimerEngine
import com.nullnumber1.aifit.core.timer.TimerPhase
import com.nullnumber1.aifit.core.timer.runtime.TimerStatus
import com.nullnumber1.aifit.features.workout.model.BlockUi
import com.nullnumber1.aifit.features.workout.model.ItemUi
import com.nullnumber1.aifit.features.workout.run.ui.RunPhase
import com.nullnumber1.aifit.features.workout.run.ui.RunScreenState
import com.nullnumber1.aifit.features.workout.run.ui.TimerUi
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Pure run-screen mapping: For Time counts up to its cap, every other format counts down, and EMOM
 * positions alternate by interval (F7).
 */
class RunMappingTest {
  private val cap = 600.seconds
  private val forTimeSpec = TimerSpec(null, cap.inWholeSeconds.toInt(), null, null, null, null)
  private val amrapSpec = TimerSpec(cap.inWholeSeconds.toInt(), null, null, null, null, null)

  @Test
  fun `for time work phase shows elapsed time`() {
    val ui =
      checkNotNull(
        RunMapping.timerUi(
          RunVmFixtures.status(
            RunVmFixtures.FOR_TIME,
            TimerPhase.Work,
            elapsed = 125.seconds,
            remaining = 475.seconds,
          ),
          BlockFormat.ForTime,
          forTimeSpec,
        ),
      )

    assertTrue(ui.countUp)
    assertEquals(125.seconds, ui.remaining)
    assertEquals(1f - 475f / 600f, ui.progress, 0.0001f)
  }

  @Test
  fun `amrap work phase keeps the countdown for the same numbers`() {
    val ui =
      checkNotNull(
        RunMapping.timerUi(
          RunVmFixtures.status(
            RunVmFixtures.AMRAP,
            TimerPhase.Work,
            elapsed = 125.seconds,
            remaining = 475.seconds,
          ),
          BlockFormat.Amrap,
          amrapSpec,
        ),
      )

    assertFalse(ui.countUp)
    assertEquals(475.seconds, ui.remaining)
    assertEquals(1f - 475f / 600f, ui.progress, 0.0001f)
  }

  @Test
  fun `for time initial countdown stays a countdown`() {
    val ui =
      checkNotNull(
        RunMapping.timerUi(
          RunVmFixtures.status(
            RunVmFixtures.FOR_TIME,
            TimerPhase.Countdown,
            elapsed = 5.seconds,
            remaining = 5.seconds,
          ),
          BlockFormat.ForTime,
          forTimeSpec,
        ),
      )

    assertFalse(ui.countUp)
    assertEquals(RunPhase.Countdown, ui.phase)
    assertEquals(5.seconds, ui.remaining)
  }

  @Test
  fun `a finished for time clock keeps the measured work time and a full ring`() {
    val ui =
      checkNotNull(
        RunMapping.timerUi(
          RunVmFixtures.status(
            RunVmFixtures.FOR_TIME,
            TimerPhase.Finished,
            elapsed = TimerEngine.COUNTDOWN + 21.seconds,
            finishReason = FinishReason.Manual,
          ),
          BlockFormat.ForTime,
          forTimeSpec,
        ),
      )

    assertEquals(RunPhase.Finished, ui.phase)
    assertTrue(ui.countUp)
    assertEquals(21.seconds, ui.remaining)
    assertEquals(1f, ui.progress)
  }

  @Test
  fun `measured work seconds exclude the countdown and never go below zero`() {
    assertEquals(0, RunMapping.measuredWorkSeconds(Duration.ZERO))
    assertEquals(0, RunMapping.measuredWorkSeconds(5.seconds))
    assertEquals(21, RunMapping.measuredWorkSeconds(TimerEngine.COUNTDOWN + 21.seconds))
    assertEquals(
      cap.inWholeSeconds.toInt(),
      RunMapping.measuredWorkSeconds(TimerEngine.COUNTDOWN + cap),
    )
    assertEquals(21, RunMapping.measuredWorkSeconds(TimerEngine.COUNTDOWN + 21.9.seconds))
  }

  @Test
  fun `a for time finish during the countdown shows zero elapsed work time`() {
    val ui =
      checkNotNull(
        RunMapping.timerUi(
          RunVmFixtures.status(RunVmFixtures.FOR_TIME, TimerPhase.Finished, elapsed = 5.seconds),
          BlockFormat.ForTime,
          forTimeSpec,
        ),
      )

    assertTrue(ui.countUp)
    assertEquals(0.seconds, ui.remaining)
  }

  @Test
  fun `a finished rest only timer of a for time block keeps its zero countdown`() {
    val ui =
      checkNotNull(
        RunMapping.timerUi(
          RunVmFixtures.status(
            RunVmFixtures.FOR_TIME,
            TimerPhase.Finished,
            elapsed = TimerEngine.COUNTDOWN + 21.seconds,
            restOnly = true,
          ),
          BlockFormat.ForTime,
          forTimeSpec,
        ),
      )

    assertFalse(ui.countUp)
    assertEquals(0.seconds, ui.remaining)
  }

  @Test
  fun `first open block is null once every block is completed`() {
    assertEquals(0, RunMapping.firstOpenBlock(RunVmFixtures.record()))
    assertEquals(2, RunMapping.firstOpenBlock(RunVmFixtures.record(completedBlocks = setOf(0, 1))))
    assertNull(
      RunMapping.firstOpenBlock(RunVmFixtures.record(completedBlocks = setOf(0, 1, 2, 3))),
    )
  }

  @Test
  fun `for time ready clock shows the whole cap`() {
    val ui = checkNotNull(RunMapping.timerUi(null, BlockFormat.ForTime, forTimeSpec))

    assertEquals(RunPhase.Ready, ui.phase)
    assertFalse(ui.countUp)
    assertEquals(cap, ui.remaining)
  }

  @Test
  fun `emom positions alternate through the planned positions`() {
    assertEquals(0, RunMapping.emomItemIndex(3, 1))
    assertEquals(1, RunMapping.emomItemIndex(3, 2))
    assertEquals(2, RunMapping.emomItemIndex(3, 3))
    assertEquals(0, RunMapping.emomItemIndex(3, 4))
  }

  @Test
  fun `before the first emom interval the first position is shown`() {
    assertEquals(0, RunMapping.emomItemIndex(3, null))
    assertEquals(0, RunMapping.emomItemIndex(3, 0))
  }

  @Test
  fun `an empty emom block has no position`() {
    assertNull(RunMapping.emomItemIndex(0, 2))
    assertNull(RunMapping.emomItemIndex(0, null))
  }

  @Test
  fun `a single emom position repeats every interval`() {
    assertEquals(0, RunMapping.emomItemIndex(1, 5))
  }

  @Test
  fun `a manual page wins for formats without an automatic position`() {
    val block = flowBlock(3)

    assertEquals(2, RunMapping.shownItemIndex(block, emptySet(), null, 2))
    assertEquals(0, RunMapping.shownItemIndex(block, emptySet(), null, null))
    // A stale page from a shorter plan falls back to the first item.
    assertEquals(0, RunMapping.shownItemIndex(block, emptySet(), null, 7))
  }

  @Test
  fun `sets advances without a manual page and shows a completed one when swiped to`() {
    val first = Item("first", null, 2, 8, null, null, null, null, null, null)
    val second = Item("second", null, 2, 8, null, null, null, null, null, null)
    val block =
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(first, second),
        null,
      )
    val firstDone = setOf(0 to 0, 0 to 1)

    // Automatic position skips the finished item; a manual page to it is shown (#439).
    assertEquals(0, RunMapping.shownItemIndex(block, emptySet(), null, null))
    assertEquals(1, RunMapping.shownItemIndex(block, firstDone, null, null))
    assertEquals(0, RunMapping.shownItemIndex(block, firstDone, null, 0))
    assertEquals(1, RunMapping.shownItemIndex(block, firstDone, null, 1))
  }

  @Test
  fun `sets position skips an item without rest and picks the first item with rests left`() {
    val noRest = Item("no-rest", null, 2, 8, null, null, null, null, null, null)
    val rested = Item("rested", null, 2, 8, null, null, null, null, 60, null)
    val block =
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(rested, noRest, rested, rested),
        null,
      )

    assertEquals(0, RunMapping.currentItemIndex(block, emptySet(), null))
    // The first item is done: the item without rest is skipped.
    assertEquals(2, RunMapping.currentItemIndex(block, setOf(0 to 0, 0 to 1), null))
    // The last item is done while the third still has rests: block order wins.
    val lastDone = setOf(0 to 0, 0 to 1, 3 to 0, 3 to 1)
    assertEquals(2, RunMapping.currentItemIndex(block, lastDone, null))
    // Nothing countable is left: the last item stays shown.
    val allDone = lastDone + setOf(2 to 0, 2 to 1)
    assertEquals(3, RunMapping.currentItemIndex(block, allDone, null))
    // A swipe still shows the item without rest.
    assertEquals(1, RunMapping.shownItemIndex(block, emptySet(), null, 1))
  }

  @Test
  fun `a rest count is capped at the planned sets and an item without sets is complete`() {
    val block =
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        listOf(
          Item("two", null, 2, 8, null, null, null, null, 60, null),
          Item("none", null, null, 8, null, null, null, null, 60, null),
        ),
        null,
      )

    val first = countRest(RestCounts(), 1, block, 0)
    assertEquals(listOf(1, 0), first.counts.items)
    assertFalse(first.completed)
    val second = countRest(first.counts, 1, block, 0)
    assertEquals(listOf(2, 0), second.counts.items)
    assertTrue(second.completed)
    val third = countRest(second.counts, 1, block, 0)
    assertEquals(listOf(2, 0), third.counts.items)
    assertFalse(third.completed)
    val none = countRest(third.counts, 1, block, 1)
    assertEquals(listOf(2, 0), none.counts.items)
    assertFalse(none.completed)
    // Counts of another block never apply.
    assertEquals(listOf(1, 0), countRest(third.counts, 2, block, 0).counts.items)
  }

  @Test
  fun `progress is the union of logged sets and finished rests of the block`() {
    val record =
      RunVmFixtures.record(
        setLogs =
          listOf(
            SetLog(1, 1, 0, null, null, null, true),
            SetLog(1, 1, 1, null, null, null, false),
            SetLog(2, 0, 0, null, null, null, true),
          ),
      )

    assertEquals(
      setOf(0 to 0, 0 to 1, 1 to 0),
      runProgress(record, 1, RestCounts(1, listOf(2, 0))),
    )
    assertEquals(setOf(1 to 0), runProgress(record, 1, RestCounts(2, listOf(2, 0))))
  }

  @Test
  fun `emom ignores manual pages and follows its interval`() {
    val block =
      Block(
        BlockKind.Metcon,
        BlockFormat.Emom,
        TimerSpec(null, null, 60, null, null, 4),
        listOf(item(), Item("second", null, null, 10, null, null, null, null, null, null)),
        null,
      )

    assertEquals(0, RunMapping.shownItemIndex(block, emptySet(), 1, 1))
    assertEquals(1, RunMapping.shownItemIndex(block, emptySet(), 2, 0))
    assertEquals(1, RunMapping.shownItemIndex(block, emptySet(), 2, null))
  }

  @Test
  fun `three estimated blocks without a timer leave fifteen minutes`() {
    assertEquals(15, RunMapping.remainingMinutes(List(3) { timedBlock(300) }, 0, null))
  }

  @Test
  fun `running countdown and the next block round up to seven minutes`() {
    assertEquals(
      7,
      RunMapping.remainingMinutes(listOf(timedBlock(300), timedBlock(300)), 0, clock(61)),
    )
  }

  @Test
  fun `for time uses its estimate instead of elapsed time`() {
    assertEquals(
      10,
      RunMapping.remainingMinutes(
        listOf(forTimeBlock(300), timedBlock(300)),
        0,
        clock(120, countUp = true),
      ),
    )
  }

  @Test
  fun `a finished last block with nothing left shows no label`() {
    assertNull(RunMapping.remainingMinutes(listOf(timedBlock(300), timedBlock(0)), 1, clock(0)))
  }

  @Test
  fun `countdown and rest clocks do not replace the block estimate`() {
    val blocks = listOf(timedBlock(300), timedBlock(300))
    assertEquals(10, RunMapping.remainingMinutes(blocks, 0, clock(10, RunPhase.Countdown)))
    assertEquals(10, RunMapping.remainingMinutes(blocks, 0, clock(90, RunPhase.Rest)))
  }

  @Test
  fun `multi round work phases do not replace the block estimate`() {
    assertEquals(
      10,
      RunMapping.remainingMinutes(
        listOf(emomBlock(60, 10)),
        0,
        clock(60, round = 1, totalRounds = 10),
      ),
    )
    assertEquals(
      2,
      RunMapping.remainingMinutes(
        listOf(intervalsBlock(20, 10, 3)),
        0,
        clock(20, round = 1, totalRounds = 3),
      ),
    )
  }

  @Test
  fun `fractional seconds are summed before rounding up`() {
    assertEquals(
      7,
      RunMapping.remainingMinutes(
        listOf(timedBlock(300), timedBlock(300)),
        0,
        TimerUi(RunPhase.Work, 60.9.seconds, 0f, null, null, false),
      ),
    )
  }

  @Test
  fun `run data ignores phase clocks outside the work phase`() {
    // The declared total equals the raw estimates (300 + 600 = 900 s), so scaling is neutral.
    val record =
      RunVmFixtures.record()
        .copy(
          plan =
            WorkoutPlan(
              title = "Two blocks",
              rationale = "Synthetic rationale.",
              estimatedMinutes = 15,
              blocks = listOf(timedBlock(300), forTimeBlock(600)),
            ),
        )
    fun minutes(status: TimerStatus?) =
      (buildRunData(record, emptyList(), emptyMap(), status, 0, 0, RunVmFixtures.ID).screen
          as RunScreenState.Ready)
        .run
        .remainingMinutes

    // The AMRAP estimates 300 s and the following For Time block 600 s: both are 15 minutes.
    assertEquals(15, minutes(null))
    assertEquals(15, minutes(RunVmFixtures.status(0, TimerPhase.Countdown, remaining = 10.seconds)))
    assertEquals(15, minutes(RunVmFixtures.status(0, TimerPhase.Rest, remaining = 90.seconds)))
    // A Work clock contributes the share of its scaled estimate that is still left. With no time
    // elapsed the share is full, so the announced 15 minutes do not change; halfway through it
    // only half of the 300-second estimate is left, which makes 13 minutes with the next block.
    assertEquals(15, minutes(RunVmFixtures.status(0, TimerPhase.Work, remaining = 61.seconds)))
    assertEquals(
      13,
      minutes(
        RunVmFixtures.status(
          0,
          TimerPhase.Work,
          elapsed = 150.seconds,
          remaining = 150.seconds,
        ),
      ),
    )
  }

  @Test
  fun `declared total scales block estimates to the planned workout length`() {
    // Raw estimates 370 + 555 + 740 + 555 = 2220 s (37 min); the plan declares 60 min, so the
    // scaled shares are 10, 15, 20 and 15 minutes.
    val blocks = listOf(timedBlock(370), timedBlock(555), timedBlock(740), timedBlock(555))
    val declared = WorkoutPlan("Four blocks", "Synthetic rationale.", 60, blocks)

    fun minutes(index: Int) =
      RunMapping.remainingMinutes(declared.blocks, index, null, declared.estimatedMinutes)

    assertEquals(60, minutes(0))
    assertEquals(50, minutes(1))
    assertEquals(35, minutes(2))
    assertEquals(15, minutes(3))
  }

  @Test
  fun `four block plan after the warmup leaves between 53 and 56 minutes`() {
    // Raw estimates: warmup flow 237 s (a 12 kcal row, three rep items and one timed item, five
    // transitions), strength sets 1188 s (4 items × 3 sets of 8 reps with 60 s rest), AMRAP 900 s
    // and cooldown flow 375 s (5 timed items). Scaling those 2700 s to the declared 60 minutes
    // leaves 55 minutes once the warmup is done, instead of the old 58.
    val warmup =
      Block(
        BlockKind.Warmup,
        BlockFormat.Flow,
        TimerSpec(null, null, null, null, null, null),
        listOf(
          Item("row_calories", null, null, null, null, null, 12, null, null, null),
          Item("cat_cow", null, null, 10, null, null, null, null, null, null),
          Item("hip_hinge_warmup", null, null, 8, null, null, null, null, null, null),
          Item("band_pull_apart", null, null, 8, null, null, null, null, null, null),
          Item("scapular_row", null, null, null, 24, null, null, null, null, null),
        ),
        null,
      )
    val strength =
      Block(
        BlockKind.Strength,
        BlockFormat.Sets,
        TimerSpec(null, null, null, null, null, null),
        List(4) { Item("goblet_squat", null, 3, 8, null, null, null, null, 60, null) },
        null,
      )
    val cooldown =
      Block(
        BlockKind.Mobility,
        BlockFormat.Flow,
        TimerSpec(null, null, null, null, null, null),
        List(5) { Item("stretch", null, null, null, 60, null, null, null, null, null) },
        null,
      )
    val plan =
      WorkoutPlan(
        "Hinge and Press: Posterior Chain Focus",
        "Synthetic rationale.",
        60,
        listOf(warmup, strength, timedBlock(900), cooldown),
      )

    val left = RunMapping.remainingMinutes(plan.blocks, 1, null, plan.estimatedMinutes)
    assertNotNull(left)
    assertTrue(left in 53..56, "$left")
  }

  @Test
  fun `starting a block timer on a scaled plan keeps the announced minutes`() {
    val blocks = listOf(timedBlock(370), timedBlock(555), timedBlock(740), timedBlock(555))
    val declared = WorkoutPlan("Four blocks", "Synthetic rationale.", 60, blocks)

    fun minutes(timer: TimerUi?) =
      RunMapping.remainingMinutes(declared.blocks, 0, timer, declared.estimatedMinutes)

    // One tick before the start there is no running clock; on the first Work tick the whole
    // countdown is left, so its share of the scaled 10-minute estimate is still the full estimate.
    assertEquals(60, minutes(null))
    assertEquals(60, minutes(clock(370)))
  }

  @Test
  fun `half of a countdown contributes half of the scaled block estimate`() {
    val blocks = listOf(timedBlock(370), timedBlock(555), timedBlock(740), timedBlock(555))
    val declared = WorkoutPlan("Four blocks", "Synthetic rationale.", 60, blocks)
    val half = TimerUi(RunPhase.Work, 185.seconds, 0.5f, null, null, false)

    // The first block's scaled estimate is 10 minutes; half of it and 50 minutes of later blocks
    // leave 55 minutes. A single block of the same declared length leaves exactly half of 60.
    assertEquals(
      55,
      RunMapping.remainingMinutes(declared.blocks, 0, half, declared.estimatedMinutes),
    )
    assertEquals(30, RunMapping.remainingMinutes(listOf(timedBlock(2220)), 0, half, 60))
  }

  @Test
  fun `running countdown of the last block follows the declared length`() {
    val blocks = listOf(timedBlock(370), timedBlock(555), timedBlock(740), timedBlock(555))
    val declared = WorkoutPlan("Four blocks", "Synthetic rationale.", 60, blocks)

    // The last block's scaled estimate is 15 minutes. A 61-second clock with no elapsed time
    // still has its whole share left, so the label keeps 15 minutes instead of two.
    assertEquals(
      15,
      RunMapping.remainingMinutes(
        declared.blocks,
        3,
        clock(61),
        declared.estimatedMinutes,
      ),
    )
    // Halfway through that clock only half of the scaled estimate is left: 7.5 minutes, rounded up.
    assertEquals(
      8,
      RunMapping.remainingMinutes(
        declared.blocks,
        3,
        TimerUi(RunPhase.Work, 30.seconds, 0.5f, null, null, false),
        declared.estimatedMinutes,
      ),
    )
  }

  @Test
  fun `without a declared total block estimates keep their raw values`() {
    val blocks = listOf(timedBlock(300), timedBlock(300))
    assertEquals(10, RunMapping.remainingMinutes(blocks, 0, null))
    assertEquals(5, RunMapping.remainingMinutes(blocks, 1, null))
    assertEquals(7, RunMapping.remainingMinutes(blocks, 0, clock(61)))
    // A non-positive total is treated as absent.
    assertEquals(10, RunMapping.remainingMinutes(blocks, 0, null, 0))
  }

  @Test
  fun `an amrap logs box jump reps and a distance carry as non-run rows`() {
    val boxJump = Item("box_jump", null, null, 8, null, null, null, null, null, null)
    val carry =
      Item("sandbag_medicine_ball_carry", null, null, null, null, 40, null, null, null, null)
    val block = Block(BlockKind.Metcon, BlockFormat.Amrap, amrapSpec, listOf(boxJump, carry), null)
    val names = listOf("Box Jump", "Sandbag / Medicine Ball Carry")
    val exercises =
      listOf(
        Exercise(ExerciseId("box_jump"), names[0], MovementPattern.Locomotion, emptyList()),
        Exercise(
          ExerciseId("sandbag_medicine_ball_carry"),
          names[1],
          MovementPattern.Carry,
          emptyList(),
        ),
      )

    val rows = RunMapping.setRows(block, logBlockUi(block, names), 0, emptyList(), exercises)

    assertEquals(names, rows.map { it.exerciseName })
    assertFalse(rows.any { it.isRun })
    assertEquals(8, rows[0].plannedReps)
    assertEquals(40.0, checkNotNull(rows[1].plannedDistanceM), 0.0001)
  }

  @Test
  fun `a calorie only item maps its planned calories into the log row`() {
    val airBike = Item("air_bike_calories", null, null, null, null, null, 15, null, null, null)
    val block = Block(BlockKind.Metcon, BlockFormat.Amrap, amrapSpec, listOf(airBike), null)
    val names = listOf("Air Bike (Calories)")

    val rows = RunMapping.setRows(block, logBlockUi(block, names), 0, emptyList())

    val row = rows.single()
    assertEquals(15, row.plannedCalories)
    assertNull(row.plannedKg)
    assertNull(row.plannedReps)
    assertNull(row.plannedDistanceM)
    assertNull(row.plannedTimeSec)
    assertFalse(row.isRun)
  }

  @Test
  fun `an emom lists each plan-only item once and a run once per round`() {
    val burpee = Item("burpee", null, null, 10, null, null, null, null, null, null)
    val squat = Item("air_squat", null, null, 15, null, null, null, null, null, null)
    val run = Item("outdoor_run", null, null, null, null, 200, null, null, null, null)
    val spec = TimerSpec(null, null, 60, null, null, 10)
    val block = Block(BlockKind.Metcon, BlockFormat.Emom, spec, listOf(burpee, squat, run), null)
    val names = listOf("Burpee", "Air Squat", "Outdoor run")

    val rows = RunMapping.setRows(block, logBlockUi(block, names), 0, emptyList())

    assertEquals(
      listOf(1, 1, 10),
      names.indices.map { index -> rows.count { it.itemIndex == index } },
    )
    assertFalse(rows.filter { it.itemIndex < 2 }.any { it.isRun || it.interactive })
    assertTrue(rows.filter { it.itemIndex == 2 }.all { it.isRun })
  }

  private fun logBlockUi(block: Block, names: List<String>) =
    BlockUi(
      index = 0,
      kind = block.kind,
      format = block.format,
      timer = block.timer,
      items = names.mapIndexed { index, name -> ItemUi(index, name, block.items[index], false) },
      note = null,
      completed = false,
      locked = false,
    )

  private fun flowBlock(count: Int) =
    Block(
      BlockKind.Warmup,
      BlockFormat.Flow,
      TimerSpec(null, null, null, null, null, null),
      List(count) { item() },
      null,
    )

  private fun timedBlock(seconds: Int) =
    Block(
      BlockKind.Strength,
      BlockFormat.Amrap,
      TimerSpec(seconds, null, null, null, null, null),
      listOf(item()),
      null,
    )

  private fun forTimeBlock(seconds: Int) =
    Block(
      BlockKind.Metcon,
      BlockFormat.ForTime,
      TimerSpec(null, seconds, null, null, null, null),
      listOf(item()),
      null,
    )

  private fun emomBlock(interval: Int, rounds: Int) =
    Block(
      BlockKind.Metcon,
      BlockFormat.Emom,
      TimerSpec(null, null, interval, null, null, rounds),
      listOf(item()),
      null,
    )

  private fun intervalsBlock(work: Int, rest: Int, rounds: Int) =
    Block(
      BlockKind.Metcon,
      BlockFormat.Intervals,
      TimerSpec(null, null, null, work, rest, rounds),
      listOf(item()),
      null,
    )

  private fun item() = Item("air_squat", null, null, 10, null, null, null, null, null, null)

  private fun clock(
    seconds: Int,
    phase: RunPhase = RunPhase.Work,
    countUp: Boolean = false,
    round: Int? = null,
    totalRounds: Int? = null,
  ) = TimerUi(phase, seconds.seconds, 0f, round, totalRounds, false, countUp)
}
