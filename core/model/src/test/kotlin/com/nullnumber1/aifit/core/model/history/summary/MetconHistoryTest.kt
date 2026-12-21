package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class MetconHistoryTest {
  private val utc = ZoneId.of("UTC")

  @Test
  fun `key uses the serial format name and writes null timer fields as dashes`() {
    val block =
      metconBlock(BlockFormat.ForTime, timer(durationSec = 1200), metconItem("squat", reps = 5))

    assertEquals("for_time|d=1200,c=-,i=-,w=-,r=-,n=-|squatx5/d-/c-/t-/-", metconKey(block))
  }

  @Test
  fun `key keeps positions in plan order`() {
    val timer = timer(timeCapSec = 300)
    val first =
      metconBlock(
        BlockFormat.Amrap,
        timer,
        metconItem("squat", reps = 5),
        metconItem("burpee", reps = 10),
      )
    val second =
      metconBlock(
        BlockFormat.Amrap,
        timer,
        metconItem("burpee", reps = 10),
        metconItem("squat", reps = 5),
      )

    assertNotEquals(metconKey(first), metconKey(second))
    assertEquals(
      "amrap|d=-,c=300,i=-,w=-,r=-,n=-|squatx5/d-/c-/t-/-,burpeex10/d-/c-/t-/-",
      metconKey(first),
    )
    assertEquals(listOf("burpee", "squat"), metconExerciseIds(first))
  }

  @Test
  fun `different reps and a new exercise change the key`() {
    val setup = timer(durationSec = 60, rounds = 5)
    val catalog = metconBlock(BlockFormat.Emom, setup, metconItem("squat", reps = 5))
    val otherReps = metconBlock(BlockFormat.Emom, setup, metconItem("squat", reps = 10))
    val proposed = metconBlock(BlockFormat.Emom, setup, metconItem(exerciseName = "Burpee"))

    assertNotEquals(metconKey(catalog), metconKey(otherReps))
    assertEquals("emom|d=60,c=-,i=-,w=-,r=-,n=5|new:burpeex-/d-/c-/t-/-", metconKey(proposed))
    assertEquals(listOf("new:burpee"), metconExerciseIds(proposed))
  }

  @Test
  fun `distance calories time and load change the key`() {
    val setup = timer(durationSec = 600)
    fun key(item: Item): String = metconKey(metconBlock(BlockFormat.ForTime, setup, item))
    val base = metconItem("row")

    assertEquals("for_time|d=600,c=-,i=-,w=-,r=-,n=-|rowx-/d-/c-/t-/-", key(base))
    assertEquals(key(base), key(metconItem("row")))
    assertNotEquals(key(base), key(metconItem("row", distanceM = 500)))
    assertNotEquals(key(base), key(metconItem("row", calories = 20)))
    assertNotEquals(key(base), key(metconItem("row", timeSec = 120)))
    assertNotEquals(key(base), key(metconItem("row", load = Load(40.0, null, null))))
    assertNotEquals(
      key(metconItem("row", distanceM = 500)),
      key(metconItem("row", distanceM = 2000)),
    )
    assertNotEquals(
      key(metconItem("row", load = Load(40.0, null, null))),
      key(metconItem("row", load = Load(50.0, null, null))),
    )
  }

  @Test
  fun `load uses the PlanDiff notation in the last position field`() {
    val setup = timer(durationSec = 60)
    fun key(load: Load?): String =
      metconKey(
        metconBlock(BlockFormat.Amrap, setup, metconItem("squat", reps = 5, load = load)),
      )
    val prefix = "amrap|d=60,c=-,i=-,w=-,r=-,n=-|squatx5/d-/c-/t-/"

    assertEquals("${prefix}-", key(null))
    assertEquals("${prefix}40kg", key(Load(40.0, null, null)))
    assertEquals("${prefix}rpe 8", key(Load(null, 8.0, null)))
    assertEquals("${prefix}50%1rm", key(Load(null, null, 50.0)))
    assertEquals("${prefix}40kg+rpe 8", key(Load(40.0, 8.0, null)))
  }

  @Test
  fun `intervals key uses the serial format name and the timed setup`() {
    val block =
      metconBlock(
        BlockFormat.Intervals,
        timer(intervalSec = 60, workSec = 40, restSec = 20, rounds = 5),
        metconItem("row", distanceM = 500, load = Load(40.0, null, null)),
      )

    assertEquals(
      "intervals|d=-,c=-,i=60,w=40,r=20,n=5|rowx-/d500/c-/t-/40kg",
      metconKey(block),
    )

    val plan = planOfBlocks(block)
    val records =
      listOf(
        completedRecord(
          "i1",
          "2026-12-01T10:00:00Z",
          plan,
          metconResults = listOf(metconResult(0)),
        ),
        completedRecord(
          "i2",
          "2026-12-02T10:00:00Z",
          plan,
          metconResults = listOf(metconResult(0)),
        ),
      )
    val result = metconHistories(records, utc)

    assertEquals(1, result.size)
    assertEquals(BlockFormat.Intervals, result.single().format)
  }

  @Test
  fun `different dosages do not form one repeating metcon`() {
    fun record(id: String, day: Int, distanceM: Int, kg: Double) =
      completedRecord(
        id,
        "2026-12-0${day}T10:00:00Z",
        planOfBlocks(
          metconBlock(
            BlockFormat.ForTime,
            timer(durationSec = 600),
            metconItem("row", distanceM = distanceM, load = Load(kg, null, null)),
          ),
        ),
        metconResults = listOf(metconResult(0)),
      )
    val first = record("a", 1, 500, 40.0)

    assertEquals(
      listOf("a", "b"),
      metconHistories(
          listOf(first, record("b", 2, 500, 40.0)),
          utc,
        )
        .single()
        .entries
        .map { it.workoutId },
    )
    assertEquals(
      emptyList<MetconHistory>(),
      metconHistories(listOf(first, record("c", 2, 2000, 40.0)), utc),
    )
    assertEquals(
      emptyList<MetconHistory>(),
      metconHistories(listOf(first, record("d", 2, 500, 50.0)), utc),
    )
  }

  @Test
  fun `a merged id and its kept id form one repeating metcon`() {
    fun record(id: String, day: Int, exerciseId: String) =
      completedRecord(
        id,
        "2026-12-0${day}T10:00:00Z",
        planOfBlocks(
          metconBlock(
            BlockFormat.ForTime,
            timer(durationSec = 600),
            metconItem(exerciseId, distanceM = 1_000),
          ),
        ),
        metconResults = listOf(metconResult(0)),
      )

    val result =
      metconHistories(
        listOf(
          record("a", 1, "Running_Treadmill"),
          record("b", 2, "treadmill_run"),
        ),
        utc,
      )

    assertEquals(1, result.size)
    assertEquals(listOf("a", "b"), result.single().entries.map { it.workoutId })
    assertEquals(listOf("treadmill_run"), result.single().exerciseIds)
  }

  @Test
  fun `unsupported formats and blocks of other kinds are not metcons`() {
    val plan =
      planOfBlocks(
        metconBlock(BlockFormat.Sets),
        metconBlock(BlockFormat.Flow),
        Block(BlockKind.Strength, BlockFormat.Amrap, timer(), listOf(exerciseItem("squat")), null),
      )
    val record =
      completedRecord(
        "w1",
        "2026-12-01T10:00:00Z",
        plan,
        metconResults = listOf(metconResult(0), metconResult(1), metconResult(2)),
      )

    assertEquals(emptyList<MetconHistory>(), metconHistories(listOf(record), utc))
  }

  @Test
  fun `a setup repeated within one workout is not a repeating metcon`() {
    val record =
      completedRecord(
        "w1",
        "2026-12-01T10:00:00Z",
        planOfBlocks(metconBlock(BlockFormat.Amrap), metconBlock(BlockFormat.Amrap)),
        metconResults = listOf(metconResult(0), metconResult(1)),
      )

    assertEquals(emptyList<MetconHistory>(), metconHistories(listOf(record), utc))
  }

  @Test
  fun `repeats keep ascending entries and are ordered by the latest result descending`() {
    val long =
      metconBlock(BlockFormat.Amrap, timer(timeCapSec = 300), metconItem("squat", reps = 5))
    val fast =
      metconBlock(BlockFormat.ForTime, timer(durationSec = 600), metconItem("burpee", reps = 10))
    val plan = planOfBlocks(long, fast)
    fun record(id: String, day: Int, blockIndex: Int) =
      completedRecord(
        id,
        "2026-12-0${day}T10:00:00Z",
        plan,
        metconResults = listOf(metconResult(blockIndex)),
      )
    val records =
      listOf(
        record("long-1", 1, 0),
        record("fast-1", 2, 1),
        record("fast-2", 3, 1),
        record("long-2", 4, 0),
      )

    val result = metconHistories(records.reversed(), utc)

    assertEquals(2, result.size)
    assertEquals(BlockFormat.Amrap, result[0].format)
    assertEquals(listOf("squat"), result[0].exerciseIds)
    assertEquals(listOf("long-1", "long-2"), result[0].entries.map { it.workoutId })
    assertEquals(
      listOf(LocalDate.parse("2026-12-01"), LocalDate.parse("2026-12-04")),
      result[0].entries.map { it.date },
    )
    assertEquals(BlockFormat.ForTime, result[1].format)
    assertEquals(listOf("fast-1", "fast-2"), result[1].entries.map { it.workoutId })
  }

  @Test
  fun `unfinished workouts with metcon results are ignored`() {
    val record =
      unfinishedRecord(
        WorkoutStatus.InProgress,
        plan = planOfBlocks(metconBlock(BlockFormat.Tabata)),
        metconResults = listOf(metconResult(0), metconResult(0)),
      )

    assertEquals(emptyList<MetconHistory>(), metconHistories(listOf(record), utc))
  }

  @Test
  fun `entries of one metcon ascend by date regardless of record order`() {
    val plan =
      planOfBlocks(
        metconBlock(BlockFormat.Amrap, timer(timeCapSec = 300), metconItem("squat", reps = 5)),
      )
    fun record(id: String, day: Int) =
      completedRecord(
        id,
        "2026-12-0${day}T10:00:00Z",
        plan,
        metconResults = listOf(metconResult(0)),
      )

    val result =
      metconHistories(listOf(record("late", 3), record("early", 1), record("middle", 2)), utc)

    assertEquals(listOf("early", "middle", "late"), result.single().entries.map { it.workoutId })
  }

  @Test
  fun `entries on one date are ordered by workout id`() {
    val plan =
      planOfBlocks(
        metconBlock(BlockFormat.Amrap, timer(timeCapSec = 300), metconItem("squat", reps = 5)),
      )
    fun record(id: String) =
      completedRecord(id, "2026-12-01T10:00:00Z", plan, metconResults = listOf(metconResult(0)))
    val a = record("a")
    val b = record("b")

    // Both input orders: a dropped tie breaker keeps the input order in the first case and a
    // reversed tie breaker fails in the second.
    listOf(listOf(b, a), listOf(a, b)).forEach { records ->
      assertEquals(
        listOf("a", "b"),
        metconHistories(records, utc).single().entries.map { it.workoutId },
      )
    }
  }

  @Test
  fun `repeats are ordered by the latest result even when its key sorts last`() {
    val amrap =
      metconBlock(BlockFormat.Amrap, timer(timeCapSec = 300), metconItem("squat", reps = 5))
    val forTime =
      metconBlock(BlockFormat.ForTime, timer(durationSec = 600), metconItem("burpee", reps = 10))
    val plan = planOfBlocks(amrap, forTime)
    fun record(id: String, day: Int, blockIndex: Int) =
      completedRecord(
        id,
        "2026-12-0${day}T10:00:00Z",
        plan,
        metconResults = listOf(metconResult(blockIndex)),
      )

    val result =
      metconHistories(
        listOf(
          record("amrap-1", 1, 0),
          record("amrap-2", 2, 0),
          record("for-time-1", 3, 1),
          record("for-time-2", 4, 1),
        ),
        utc,
      )

    // The amrap key sorts first, but the for time group has the newest result.
    assertEquals(listOf(BlockFormat.ForTime, BlockFormat.Amrap), result.map { it.format })
  }

  @Test
  fun `repeats with the same latest date are ordered by key`() {
    val amrap =
      metconBlock(BlockFormat.Amrap, timer(timeCapSec = 300), metconItem("squat", reps = 5))
    val forTime =
      metconBlock(BlockFormat.ForTime, timer(durationSec = 600), metconItem("burpee", reps = 10))
    val plan = planOfBlocks(amrap, forTime)
    fun record(id: String, day: Int, blockIndex: Int) =
      completedRecord(
        id,
        "2026-12-0${day}T10:00:00Z",
        plan,
        metconResults = listOf(metconResult(blockIndex)),
      )
    fun records(forTimeFirst: Boolean): List<WorkoutRecord> {
      val forTimeRecords = listOf(record("ft-1", 1, 1), record("ft-2", 3, 1))
      val amrapRecords = listOf(record("am-1", 2, 0), record("am-2", 3, 0))
      return if (forTimeFirst) forTimeRecords + amrapRecords else amrapRecords + forTimeRecords
    }

    // Both groups end on the same date; both input orders pin the key tie breaker.
    listOf(records(forTimeFirst = true), records(forTimeFirst = false)).forEach { records ->
      assertEquals(
        listOf(BlockFormat.Amrap, BlockFormat.ForTime),
        metconHistories(records, utc).map { it.format },
      )
    }
  }
}
