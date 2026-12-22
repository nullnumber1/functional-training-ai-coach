package com.nullnumber1.aifit.core.model.history.summary

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Repeated run sessions: same place, same rounded distance, at least two logged times (F13). */
class RepeatedRunsTest {

  @Test
  fun `same place and distance rounded to half a kilometer form one group`() {
    val groups =
      repeatedRuns(
        listOf(
          run("r1", "2026-11-20", 4_800.0, 1_660, "park"),
          run("r2", "2026-12-01", 5_100.0, 1_570, "park"),
        ),
        ZoneOffset.UTC,
      )

    assertEquals(1, groups.size)
    val group = groups.single()
    assertEquals("park", group.placeId)
    assertEquals(5.0, group.roundedDistanceKm)
    assertEquals(
      listOf("r1", "r2"),
      group.entries.map { it.workoutId },
    )
    assertEquals(LocalDate.of(2026, 12, 1), group.latest.date)
    assertEquals(1_570, group.best.timeSec)
  }

  @Test
  fun `different places never share a group`() {
    val groups =
      repeatedRuns(
        listOf(
          run("r1", "2026-11-20", 5_000.0, 1_660, "park"),
          run("r2", "2026-12-01", 5_000.0, 1_570, "park"),
          run("r3", "2026-11-20", 5_000.0, 1_660, "home"),
          run("r4", "2026-12-01", 5_000.0, 1_570, "home"),
        ),
        ZoneOffset.UTC,
      )

    assertEquals(listOf("home", "park"), groups.map { it.placeId }.sorted())
    assertTrue(groups.all { it.entries.size == 2 })
  }

  @Test
  fun `different rounded distances at one place do not group`() {
    val groups =
      repeatedRuns(
        listOf(
          run("r1", "2026-11-20", 4_200.0, 1_660, "park"),
          run("r2", "2026-12-01", 4_200.0, 1_570, "park"),
          run("r3", "2026-11-20", 5_100.0, 1_660, "park"),
          run("r4", "2026-12-01", 5_100.0, 1_570, "park"),
        ),
        ZoneOffset.UTC,
      )

    assertEquals(listOf(4.0, 5.0), groups.map { it.roundedDistanceKm }.sorted())
    assertTrue(groups.all { it.entries.size == 2 })
  }

  @Test
  fun `a run without a logged time is left out of the group`() {
    val groups =
      repeatedRuns(
        listOf(
          run("r1", "2026-11-20", 5_000.0, 1_660, "park"),
          run("no-time", "2026-11-27", 5_000.0, null, "park"),
          run("r2", "2026-12-01", 5_000.0, 1_570, "park"),
        ),
        ZoneOffset.UTC,
      )

    assertEquals(listOf("r1", "r2"), groups.single().entries.map { it.workoutId })
  }

  @Test
  fun `a single timed run is not repeated`() {
    val groups =
      repeatedRuns(listOf(run("r1", "2026-12-01", 5_000.0, 1_660, "park")), ZoneOffset.UTC)

    assertTrue(groups.isEmpty())
  }

  @Test
  fun `runs without a place id never form a group`() {
    val groups =
      repeatedRuns(
        listOf(
          run("r1", "2026-11-20", 5_000.0, 1_660, null),
          run("r2", "2026-12-01", 5_000.0, 1_570, "  "),
        ),
        ZoneOffset.UTC,
      )

    assertTrue(groups.isEmpty())
  }

  @Test
  fun `a non finite distance is left out of the group`() {
    val groups =
      repeatedRuns(
        listOf(
          run("r1", "2026-11-20", 5_000.0, 1_660, "park"),
          run("infinity", "2026-11-27", Double.POSITIVE_INFINITY, 1_600, "park"),
          run("r2", "2026-12-01", 5_000.0, 1_570, "park"),
        ),
        ZoneOffset.UTC,
      )

    assertEquals(listOf("r1", "r2"), groups.single().entries.map { it.workoutId })
  }

  @Test
  fun `two runs on one date use the completion clock rather than the workout id`() {
    val groups =
      repeatedRuns(
        listOf(
          // "a" was logged last even though its id sorts first.
          run("a", "2026-12-01", 5_000.0, 1_660, "park", "2026-12-01T17:00:00Z"),
          run("b", "2026-12-01", 5_000.0, 1_570, "park", "2026-12-01T09:00:00Z"),
        ),
        ZoneOffset.UTC,
      )
    val group = groups.single()

    assertEquals("a", group.latest.workoutId)
    assertEquals(Instant.parse("2026-12-01T17:00:00Z"), group.latest.completedAt)
    assertEquals("b", group.best.workoutId)
  }

  @Test
  fun `groups follow the latest run with newest first`() {
    val groups =
      repeatedRuns(
        listOf(
          run("older-1", "2026-10-01", 5_000.0, 1_800, "park"),
          run("older-2", "2026-10-08", 5_000.0, 1_700, "park"),
          run("newer-1", "2026-11-20", 5_000.0, 1_660, "home"),
          run("newer-2", "2026-12-01", 5_000.0, 1_570, "home"),
        ),
        ZoneOffset.UTC,
      )

    assertEquals(listOf("home", "park"), groups.map { it.placeId })
  }

  @Test
  fun `a zero distance run is not a repeated run`() {
    val groups =
      repeatedRuns(
        listOf(
          run("r1", "2026-11-20", 0.0, 1_660, "park"),
          run("r2", "2026-12-01", 0.0, 1_570, "park"),
        ),
        ZoneOffset.UTC,
      )

    assertTrue(groups.isEmpty())
  }

  @Test
  fun `a zero time run is not a repeated run`() {
    val groups =
      repeatedRuns(
        listOf(
          run("r1", "2026-11-20", 5_000.0, 0, "park"),
          run("r2", "2026-12-01", 5_000.0, 1_570, "park"),
        ),
        ZoneOffset.UTC,
      )

    assertTrue(groups.isEmpty())
  }

  @Test
  fun `groups follow the latest run even when its place sorts last`() {
    val groups =
      repeatedRuns(
        listOf(
          run("older-1", "2026-10-01", 5_000.0, 1_800, "a-park"),
          run("older-2", "2026-10-08", 5_000.0, 1_700, "a-park"),
          run("newer-1", "2026-11-20", 5_000.0, 1_660, "z-home"),
          run("newer-2", "2026-12-01", 5_000.0, 1_570, "z-home"),
        ),
        ZoneOffset.UTC,
      )

    assertEquals(listOf("z-home", "a-park"), groups.map { it.placeId })
  }

  @Test
  fun `groups with the same latest run are ordered by place`() {
    fun records(first: String, second: String): List<WorkoutRecord> =
      listOf(
        run("$first-1", "2026-11-20", 5_000.0, 1_660, first),
        run("$first-2", "2026-12-01", 5_000.0, 1_570, first),
        run("$second-1", "2026-11-20", 5_000.0, 1_660, second),
        run("$second-2", "2026-12-01", 5_000.0, 1_570, second),
      )

    // Both input orders: a dropped tie breaker keeps the input order in the first case and a
    // reversed tie breaker fails in the second.
    listOf(records("b", "a"), records("a", "b")).forEach { runs ->
      assertEquals(listOf("a", "b"), repeatedRuns(runs, ZoneOffset.UTC).map { it.placeId })
    }
  }

  private fun run(
    id: String,
    date: String,
    distanceM: Double,
    timeSec: Int?,
    placeId: String?,
    completedAt: String? = null,
  ): WorkoutRecord {
    val record =
      completedRecord(
          id = id,
          at = "${date}T10:00:00Z",
          plan =
            planOfBlocks(metconBlock(BlockFormat.ForTime, timer(), exerciseItem("outdoor_run"))),
          logs = listOf(SetLog(0, 0, 0, null, null, timeSec, true, distanceM)),
        )
        .copy(placeId = placeId)
    return completedAt?.let { at -> record.copy(completedAt = Instant.parse(at)) } ?: record
  }
}
