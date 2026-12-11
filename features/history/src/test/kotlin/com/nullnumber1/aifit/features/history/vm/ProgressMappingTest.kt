package com.nullnumber1.aifit.features.history.vm

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.summary.ExerciseSession
import com.nullnumber1.aifit.core.model.history.summary.ExerciseStats
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import com.nullnumber1.aifit.core.model.history.summary.MetconEntry
import com.nullnumber1.aifit.core.model.history.summary.MetconHistory
import com.nullnumber1.aifit.core.model.history.summary.Trend
import com.nullnumber1.aifit.core.model.history.summary.WeeklyAttendance
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.progress.AttendancePlaceCountUi
import com.nullnumber1.aifit.features.history.progress.AttendanceWeekUi
import com.nullnumber1.aifit.features.history.progress.MetconUnit
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.UnitWords
import com.nullnumber1.aifit.features.history.progress.formatValue
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test

private val ROUNDS = UnitWords("round", "rounds")
private val REPS = UnitWords("rep", "reps")

private fun session(date: String, topKg: Double?, volumeKg: Double) =
  ExerciseSession(LocalDate.parse(date), "w-$date", topKg, volumeKg, 5)

private fun stats(id: String, vararg sessions: ExerciseSession, trend: Trend? = null) =
  ExerciseStats(id, sessions.toList(), null, null, trend)

private fun entry(date: String, result: MetconResult) =
  MetconEntry(LocalDate.parse(date), "w-$date", result)

private fun summary(
  exercises: List<ExerciseStats> = emptyList(),
  attendance: List<WeeklyAttendance> = emptyList(),
  metcons: List<MetconHistory> = emptyList(),
  placeNames: Map<String, String> = emptyMap(),
) = HistorySummary(10, null, exercises, emptyList(), attendance, metcons, placeNames)

private fun liftSummary(vararg stats: ExerciseStats) = summary(exercises = stats.toList())

private fun metconSummary(
  format: BlockFormat,
  exerciseIds: List<String>,
  vararg entries: MetconEntry,
) = summary(metcons = listOf(MetconHistory("key", format, exerciseIds, entries.toList())))

private val names = mapOf("squat" to "Back squat", "bench" to "Bench press", "burpee" to "Burpee")

class ProgressMappingTest {

  @Test
  fun `key lifts need two weighed sessions and keep the busiest`() {
    val summary =
      summary(
        exercises =
          (1..5).map { index ->
            val lift = "lift-$index"
            stats(
              lift,
              *List(9 - index) {
                  session("2026-11-0${index + 1}", 60.0 + index, 300.0)
                }
                .toTypedArray(),
            )
          } +
            listOf(
              // Ten sessions but only one weighed: never a key lift, even with fewer than six
              // lifts.
              stats(
                "one-lift",
                *List(10) { index ->
                    session(
                      "2026-11-%02d".format(index + 1),
                      if (index == 0) 70.0 else null,
                      300.0,
                    )
                  }
                  .toTypedArray(),
              ),
            ),
      )

    val state = progressState(summary, names) as ProgressVmState.Content

    assertEquals(
      (1..5).map { "lift-$it" },
      state.exercises.map { it.exerciseId },
    )
  }

  @Test
  fun `at most six key lifts are shown`() {
    val summary =
      summary(
        exercises =
          (1..7).map { index ->
            stats(
              "lift-$index",
              *List(9 - index) { session("2026-11-02", 60.0 + index, 300.0) }.toTypedArray(),
            )
          },
      )

    val state = progressState(summary, names) as ProgressVmState.Content

    assertEquals((1..6).map { "lift-$it" }, state.exercises.map { it.exerciseId })
  }

  @Test
  fun `lift points use MMM d dates and carry weight volume and trend`() {
    val summary =
      liftSummary(
        stats(
          "squat",
          session("2026-11-02", 80.0, 3200.0),
          session("2026-12-07", 82.5, 3500.0),
          trend = Trend.Up,
        ),
      )

    val content = progressState(summary, names) as ProgressVmState.Content
    val lift = content.exercises.single()

    assertEquals("squat", content.selectedExerciseId)
    assertEquals("Back squat", lift.name)
    assertEquals(
      listOf(ChartPoint("Nov 2", 80f), ChartPoint("Dec 7", 82.5f)),
      lift.topKg,
    )
    assertEquals(
      listOf(ChartPoint("Nov 2", 3200f), ChartPoint("Dec 7", 3500f)),
      lift.volumeKg,
    )
    assertEquals(Trend.Up, lift.trend)
    val unknown = progressState(summary, names, "missing") as ProgressVmState.Content
    assertEquals("squat", unknown.selectedExerciseId)
  }

  @Test
  fun `attendance is labelled by Monday`() {
    val summary = summary(attendance = listOf(WeeklyAttendance(LocalDate.of(2026, 11, 30), 3)))

    val content = progressState(summary, names) as ProgressVmState.Content

    assertEquals(listOf(ChartPoint("Nov 30", 3f)), content.attendance)
  }

  @Test
  fun `attendance by place reaches the screen in stable place order`() {
    val summary =
      summary(
        attendance =
          listOf(
            WeeklyAttendance(
              LocalDate.of(2026, 11, 30),
              3,
              mapOf("outdoors" to 2, "gym" to 1),
            ),
          ),
        placeNames = mapOf("gym" to "Gym", "outdoors" to "Outdoors"),
      )

    val vm = progressState(summary, names) as ProgressVmState.Content
    val expected =
      listOf(
        AttendanceWeekUi(
          "Nov 30",
          listOf(
            AttendancePlaceCountUi(PlaceLabel.DefaultPlace, PlaceLabel.DefaultPlace.key, 1f),
            AttendancePlaceCountUi(PlaceLabel.Named("Outdoors"), "Outdoors", 2f),
          ),
        ),
      )
    assertEquals(expected, vm.attendanceByPlace)
    assertEquals(
      expected,
      (vm.toUiState(mapOf(BlockFormat.Amrap to "AMRAP")) as ProgressUiState.Content)
        .attendanceByPlace,
    )
  }

  @Test
  fun `unknown place ids join no place and a renamed default keeps its own name`() {
    val summary =
      summary(
        attendance =
          listOf(
            WeeklyAttendance(
              LocalDate.of(2026, 11, 30),
              5,
              mapOf("gym" to 2, "outdoors" to 1, "ghost" to 1),
              noPlace = 1,
            ),
          ),
        placeNames = mapOf("gym" to "Home gym", "outdoors" to "Outdoors"),
      )

    val week = (progressState(summary, names) as ProgressVmState.Content).attendanceByPlace.single()

    assertEquals(
      AttendanceWeekUi(
        "Nov 30",
        listOf(
          AttendancePlaceCountUi(PlaceLabel.Named("Home gym"), "Home gym", 2f),
          AttendancePlaceCountUi(PlaceLabel.Named("Outdoors"), "Outdoors", 1f),
        ),
        noPlace = 2,
      ),
      week,
    )
  }

  @Test
  fun `amrap encodes rounds and extra reps in the point and its label`() {
    val summary =
      metconSummary(
        BlockFormat.Amrap,
        listOf("squat", "burpee"),
        entry("2026-12-07", MetconResult(0, 5, 12, null, false)),
      )

    val content =
      progressState(summary, names).toUiState(mapOf(BlockFormat.Amrap to "AMRAP"))
        as ProgressUiState.Content
    val metcon = content.metcons.single()

    assertEquals(MetconUnit.RoundsAndReps, metcon.unit)
    assertEquals(5.12f, metcon.points.single().value)
    assertEquals("AMRAP", metcon.formatLabel)
    assertEquals("Back squat, Burpee", metcon.exercises)
    assertEquals(
      "5 rounds 12 reps",
      MetconUnit.RoundsAndReps.formatValue(metcon.points.single().value, "min", "s", ROUNDS, REPS),
    )
  }

  @Test
  fun `for time uses seconds and skips capped out results`() {
    val summary =
      metconSummary(
        BlockFormat.ForTime,
        listOf("burpee"),
        entry("2026-11-02", MetconResult(0, null, null, 255, false)),
        entry("2026-12-07", MetconResult(0, null, null, 300, true)),
      )

    val content = progressState(summary, names) as ProgressVmState.Content
    val metcon = content.metcons.single()

    assertEquals(MetconUnit.Seconds, metcon.unit)
    assertEquals(listOf(ChartPoint("Nov 2", 255f)), metcon.points)
    assertEquals("255 s", MetconUnit.Seconds.formatValue(255f, "min", "s", ROUNDS, REPS))
  }

  @Test
  fun `other formats plot rounds and name the format from resources`() {
    val summary =
      metconSummary(
        BlockFormat.Emom,
        listOf("squat"),
        entry("2026-12-07", MetconResult(0, 5, null, null, false)),
      )

    val content =
      progressState(summary, names).toUiState(mapOf(BlockFormat.Emom to "EMOM"))
        as ProgressUiState.Content
    val metcon = content.metcons.single()

    assertEquals(MetconUnit.Rounds, metcon.unit)
    assertEquals(listOf(ChartPoint("Dec 7", 5f)), metcon.points)
    assertEquals("EMOM", metcon.formatLabel)
    assertEquals("Back squat", metcon.exercises)
  }
}
