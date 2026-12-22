package com.nullnumber1.aifit.features.history.vm

import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.history.MetconResult
import com.nullnumber1.aifit.core.model.history.summary.ExerciseSession
import com.nullnumber1.aifit.core.model.history.summary.ExerciseStats
import com.nullnumber1.aifit.core.model.history.summary.HistorySummary
import com.nullnumber1.aifit.core.model.history.summary.MetconEntry
import com.nullnumber1.aifit.core.model.history.summary.MetconHistory
import com.nullnumber1.aifit.core.model.history.summary.RepeatedRun
import com.nullnumber1.aifit.core.model.history.summary.RepeatedRunEntry
import com.nullnumber1.aifit.core.model.history.summary.RunEntry
import com.nullnumber1.aifit.core.model.history.summary.Trend
import com.nullnumber1.aifit.core.model.history.summary.WeeklyAttendance
import com.nullnumber1.aifit.core.model.history.summary.WeeklyRunning
import com.nullnumber1.aifit.core.ui.component.chart.ChartPoint
import com.nullnumber1.aifit.core.ui.label.AppDateFormatter
import com.nullnumber1.aifit.features.history.PlaceLabel
import com.nullnumber1.aifit.features.history.progress.AttendancePlaceCountUi
import com.nullnumber1.aifit.features.history.progress.AttendanceWeekUi
import com.nullnumber1.aifit.features.history.progress.MetconExerciseUi
import com.nullnumber1.aifit.features.history.progress.MetconUnit
import com.nullnumber1.aifit.features.history.progress.ProgressUiState
import com.nullnumber1.aifit.features.history.progress.UnitWords
import com.nullnumber1.aifit.features.history.progress.distanceLabel
import com.nullnumber1.aifit.features.history.progress.formatValue
import java.time.LocalDate
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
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
  running: List<WeeklyRunning> = emptyList(),
) = HistorySummary(10, null, exercises, emptyList(), attendance, metcons, placeNames, running)

private fun liftSummary(vararg stats: ExerciseStats) = summary(exercises = stats.toList())

private fun metconSummary(
  format: BlockFormat,
  exerciseIds: List<String>,
  vararg entries: MetconEntry,
) = summary(metcons = listOf(MetconHistory("key", format, exerciseIds, entries.toList())))

private val names = mapOf("squat" to "Back squat", "bench" to "Bench press", "burpee" to "Burpee")

private val englishFormatter = AppDateFormatter(Locale.ENGLISH)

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

    val state =
      progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content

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

    val state =
      progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content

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

    val content =
      progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content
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
    val unknown =
      progressState(summary, names, "missing", englishFormatter) as ProgressVmState.Content
    assertEquals("squat", unknown.selectedExerciseId)
  }

  @Test
  fun `chart captions follow an explicitly supplied locale`() {
    val summary =
      liftSummary(
        stats(
          "squat",
          session("2026-11-02", 80.0, 3200.0),
          session("2026-12-07", 82.5, 3500.0),
        ),
      )

    val content =
      progressState(
        summary,
        names,
        formatter = AppDateFormatter(Locale.forLanguageTag("ru")),
      )
        as ProgressVmState.Content

    assertEquals(
      listOf(ChartPoint("2 нояб.", 80f), ChartPoint("7 дек.", 82.5f)),
      content.exercises.single().topKg,
    )
  }

  @Test
  fun `attendance is labelled by Monday`() {
    val summary = summary(attendance = listOf(WeeklyAttendance(LocalDate.of(2026, 11, 30), 3)))

    val content =
      progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content

    assertEquals(listOf(ChartPoint("Nov 30", 3f, "Nov")), content.attendance)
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

    val vm = progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content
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

    val week =
      (progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content)
        .attendanceByPlace
        .single()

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
      progressState(summary, names, formatter = englishFormatter)
        .toUiState(mapOf(BlockFormat.Amrap to "AMRAP")) as ProgressUiState.Content
    val metcon = content.metcons.single()

    assertEquals(MetconUnit.RoundsAndReps, metcon.unit)
    assertEquals(5.12f, metcon.points.single().value)
    assertEquals("AMRAP", metcon.formatLabel)
    assertEquals(
      listOf(MetconExerciseUi("squat", "Back squat"), MetconExerciseUi("burpee", "Burpee")),
      metcon.exercises,
    )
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

    val content =
      progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content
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
      progressState(summary, names, formatter = englishFormatter)
        .toUiState(mapOf(BlockFormat.Emom to "EMOM")) as ProgressUiState.Content
    val metcon = content.metcons.single()

    assertEquals(MetconUnit.Rounds, metcon.unit)
    assertEquals(listOf(ChartPoint("Dec 7", 5f)), metcon.points)
    assertEquals("EMOM", metcon.formatLabel)
    assertEquals(listOf(MetconExerciseUi("squat", "Back squat")), metcon.exercises)
  }

  @Test
  fun `running section maps weekly distance and pace and is absent without runs`() {
    fun week(date: String, km: Double, vararg runs: RunEntry) =
      WeeklyRunning(LocalDate.parse(date), km, runs.toList())
    val summary =
      summary(
        running =
          listOf(
            week("2026-11-30", 8.0, RunEntry(LocalDate.parse("2026-11-30"), 8_000.0, 2_400)),
            week(
              "2026-12-07",
              12.4,
              RunEntry(LocalDate.parse("2026-12-07"), 5_000.0, 1_900),
              RunEntry(LocalDate.parse("2026-12-08"), 7_000.0, 2_660),
            ),
          ),
      )

    val ui =
      progressState(summary, names, formatter = englishFormatter).toUiState(emptyMap())
        as ProgressUiState.Content
    val running = requireNotNull(ui.running)

    assertEquals(
      listOf(ChartPoint("Nov 30", 8f, "Nov"), ChartPoint("Dec 7", 12.4f, "Dec")),
      running.distanceByWeek.takeLast(2),
    )
    assertEquals(
      listOf(ChartPoint("Nov 30", 300f), ChartPoint("Dec 7", 380f)),
      running.pace,
    )

    val withoutRuns =
      progressState(summary(running = emptyList()), names, formatter = englishFormatter)
        .toUiState(emptyMap()) as ProgressUiState.Content
    assertNull(withoutRuns.running)
  }

  @Test
  fun `a run without time still shows distance but no pace line`() {
    val summary =
      summary(
        running =
          listOf(
            WeeklyRunning(
              LocalDate.of(2026, 12, 7),
              3.0,
              listOf(RunEntry(LocalDate.of(2026, 12, 7), 3_000.0, null)),
            ),
          ),
      )

    val ui =
      progressState(summary, names, formatter = englishFormatter).toUiState(emptyMap())
        as ProgressUiState.Content
    val running = requireNotNull(ui.running)

    assertEquals(ChartPoint("Dec 7", 3f, "Dec"), running.distanceByWeek.last())
    assertEquals(emptyList<ChartPoint>(), running.pace)
  }

  @Test
  fun `weekly distance keeps one decimal in the chart value and in both languages`() {
    val summary =
      summary(
        running =
          listOf(
            WeeklyRunning(
              LocalDate.of(2026, 12, 7),
              12.4,
              listOf(RunEntry(LocalDate.of(2026, 12, 7), 12_400.0, 4_200)),
            ),
          ),
      )

    val running =
      requireNotNull(
        (progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content)
          .running,
      )
    val week = running.distanceByWeek.last()

    assertEquals(ChartPoint("Dec 7", 12.4f, "Dec"), week)
    assertEquals("12.4 km", distanceLabel(week.value, "km", Locale.ENGLISH))
    assertEquals("12.4 км", distanceLabel(week.value, "км", Locale.ENGLISH))
  }

  @Test
  fun `a week with one short run keeps its fractional distance and label`() {
    val summary =
      summary(
        running =
          listOf(
            WeeklyRunning(
              LocalDate.of(2026, 12, 7),
              0.4,
              listOf(RunEntry(LocalDate.of(2026, 12, 7), 400.0, 128)),
            ),
          ),
      )

    val running =
      requireNotNull(
        (progressState(summary, names, formatter = englishFormatter) as ProgressVmState.Content)
          .running,
      )
    val week = running.distanceByWeek.last()

    assertEquals(ChartPoint("Dec 7", 0.4f, "Dec"), week)
    assertEquals("0.4 km", distanceLabel(week.value, "km", Locale.ENGLISH))
    assertEquals("0.4 км", distanceLabel(week.value, "км", Locale.ENGLISH))
  }

  @Test
  fun `repeated runs are newest first and limited to five`() {
    fun group(index: Int, date: LocalDate) =
      RepeatedRun(
        placeId = "place-$index",
        roundedDistanceKm = 5.0,
        entries =
          listOf(
            RepeatedRunEntry(
              date.minusDays(7),
              Instant.parse("${date.minusDays(7)}T09:00:00Z"),
              "older-$index",
              1_500,
            ),
            RepeatedRunEntry(date, Instant.parse("${date}T17:00:00Z"), "newer-$index", 1_600),
          ),
      )
    val placeNames = (1..6).associate { "place-$it" to "Place $it" }
    val dates = (1..6).associateWith { LocalDate.of(2026, 11, 2).plusDays(7L * (it - 1)) }
    val summary =
      summary(placeNames = placeNames)
        .copy(
          // Deliberately unsorted: the mapping, not the input, orders the cards.
          repeatedRuns =
            listOf(3, 6, 1, 5, 2, 4).map { index -> group(index, dates.getValue(index)) },
        )

    val ui =
      progressState(summary, names, formatter = englishFormatter).toUiState(emptyMap())
        as ProgressUiState.Content
    val repeated = requireNotNull(ui.running).repeated
    val newest = dates.getValue(6)

    assertEquals((6 downTo 2).map { PlaceLabel.Named("Place $it") }, repeated.map { it.place })
    assertEquals(
      listOf(
        ChartPoint(englishFormatter.short(newest.minusDays(7)), 1_500f),
        ChartPoint(englishFormatter.short(newest), 1_600f),
      ),
      repeated.first().points,
    )
    assertEquals(1_600, repeated.first().latestSec)
    assertEquals(1_500, repeated.first().bestSec)
  }

  @Test
  fun `unnamed places do not consume a repeated run slot`() {
    fun group(index: Int, date: LocalDate) =
      RepeatedRun(
        placeId = "place-$index",
        roundedDistanceKm = 5.0,
        entries =
          listOf(
            RepeatedRunEntry(
              date.minusDays(7),
              Instant.parse("${date.minusDays(7)}T09:00:00Z"),
              "older-$index",
              1_500,
            ),
            RepeatedRunEntry(date, Instant.parse("${date}T17:00:00Z"), "newer-$index", 1_600),
          ),
      )
    val dates = (1..6).associateWith { LocalDate.of(2026, 11, 2).plusDays(7L * (it - 1)) }
    // The newest place has an id but no stored name, so its group cannot be shown.
    val summary =
      summary(placeNames = (1..6).associate { "place-$it" to "Place $it" } - "place-6")
        .copy(
          repeatedRuns = (1..6).map { index -> group(index, dates.getValue(index)) },
        )

    val ui =
      progressState(summary, names, formatter = englishFormatter).toUiState(emptyMap())
        as ProgressUiState.Content

    assertEquals(
      (5 downTo 1).map { PlaceLabel.Named("Place $it") },
      requireNotNull(ui.running).repeated.map { it.place },
    )
  }

  @Test
  fun `unnamed exercises use the localized fallback instead of the raw id`() {
    val summary =
      summary(
        exercises =
          listOf(
            stats(
              "unknown-lift",
              session("2026-12-01", 80.0, 300.0),
              session("2026-12-02", 82.5, 310.0),
            ),
          ),
        metcons =
          listOf(
            MetconHistory(
              "key",
              BlockFormat.Amrap,
              listOf("unknown-metcon"),
              listOf(entry("2026-12-01", MetconResult(0, 3, 5, null, false))),
            ),
          ),
      )

    val ui =
      progressState(summary, names, formatter = englishFormatter)
        .toUiState(
          mapOf(BlockFormat.Amrap to "AMRAP"),
          unknownExercise = "Unknown exercise",
        ) as ProgressUiState.Content

    assertEquals("Unknown exercise", ui.exercises.single().name)
    assertEquals(
      listOf(MetconExerciseUi("unknown-metcon", "Unknown exercise")),
      ui.metcons.single().exercises,
    )
  }
}
