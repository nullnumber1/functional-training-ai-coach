package com.nullnumber1.aifit.features.catalog.acceptance

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.lifecycle.viewModelScope
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.Equipment
import com.nullnumber1.aifit.core.model.Exercise
import com.nullnumber1.aifit.core.model.ExerciseId
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.MovementPattern
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.Feedback
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.model.history.WorkoutRecord
import com.nullnumber1.aifit.core.model.history.WorkoutStatus
import com.nullnumber1.aifit.features.catalog.detail.DETAIL_SESSION_ROW_TAG
import com.nullnumber1.aifit.features.catalog.vm.ExerciseDetailRoute
import com.nullnumber1.aifit.features.catalog.vm.ExerciseDetailViewModel
import com.nullnumber1.aifit.features.catalog.vm.FakeCatalog
import com.nullnumber1.aifit.features.catalog.vm.FakeWorkouts
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val RUN_EXERCISE = "outdoor_run"
private const val STORED_RUN = "Run"
private const val RUSSIAN_RUN = "Бег"
private const val COACH_RUN = "Лёгкий кросс у реки"

private val inRussian = HeaderLook(1f, "ru")
private val inEnglish = HeaderLook(1f, "en")

/** #680: the title of a free run among the last workouts of an exercise card. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h2000dp-xhdpi")
class FreeRunSessionTitleAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val workouts = FakeWorkouts()
  private val viewModel by lazy {
    ExerciseDetailViewModel(
      RUN_EXERCISE,
      FakeCatalog(listOf(outdoorRun)),
      workouts,
      ZoneId.of("UTC"),
    )
  }
  private var cardShown by mutableStateOf(true)
  private val stage by lazy {
    HeaderStage(compose) { if (cardShown) ExerciseDetailRoute(viewModel, onBack = {}) }
  }

  @After
  fun closeCard() {
    viewModel.viewModelScope.cancel()
  }

  @Test
  fun `a free run has the Russian title in Russian`() {
    show(inRussian, freeRun("free", day = 3))

    assertTitles(RUSSIAN_RUN)
  }

  @Test
  fun `a free run is titled Run in English`() {
    show(inEnglish, freeRun("free", day = 3))

    assertTitles(STORED_RUN)
  }

  @Test
  fun `every free run in the list has the Russian title`() {
    show(
      inRussian,
      freeRun("newest", day = 5),
      coachRun("coach", day = 4, title = COACH_RUN),
      freeRun("oldest", day = 3),
    )

    assertTitles(RUSSIAN_RUN, COACH_RUN, RUSSIAN_RUN)
  }

  @Test
  fun `a workout from the coach titled Run keeps its title in Russian`() {
    show(inRussian, largerWorkout("coach", day = 4), freeRun("free", day = 3))

    assertTitles(STORED_RUN, RUSSIAN_RUN)
  }

  @Test
  fun `workouts from the coach keep their titles in both languages`() {
    show(
      inRussian,
      largerWorkout("larger", day = 4),
      coachRun("coach", day = 3, title = COACH_RUN),
    )
    assertTitles(STORED_RUN, COACH_RUN)

    stage.recreate(inEnglish)

    assertTitles(STORED_RUN, COACH_RUN)
  }

  @Test
  fun `a row without a title has no caption`() {
    show(
      inRussian,
      coachRun("titled", day = 4, title = COACH_RUN),
      coachRun("untitled", day = 3, title = ""),
    )

    val titled = rows()[0]
    val untitled = rows()[1]
    assertEquals(COACH_RUN, titled[1], "setup: the caption is the second text of a row")
    assertEquals(titled.size - 1, untitled.size, "$untitled")
    assertEquals(titled.drop(2), untitled.drop(1), "the date is followed by the facts")
  }

  @Test
  fun `the open card follows a change of the app language`() {
    show(inEnglish, freeRun("free", day = 3))
    assertTitles(STORED_RUN)

    stage.recreate(inRussian)
    assertTitles(RUSSIAN_RUN)

    stage.recreate(inEnglish)
    assertTitles(STORED_RUN)
  }

  @Test
  fun `the card opened again after a change of the language has the new title`() {
    show(inEnglish, freeRun("free", day = 3))
    assertTitles(STORED_RUN)

    compose.runOnIdle { cardShown = false }
    stage.recreate(inRussian)
    compose.runOnIdle { cardShown = true }

    assertTitles(RUSSIAN_RUN)
  }

  @Test
  fun `the row of a deleted run disappears from the open card`() {
    val kept = freeRun("kept", day = 3)
    show(inRussian, freeRun("deleted", day = 5), coachRun("coach", day = 4, COACH_RUN), kept)
    assertTitles(RUSSIAN_RUN, COACH_RUN, RUSSIAN_RUN)

    compose.runOnIdle { workouts.publish(listOf(kept)) }

    assertTitles(RUSSIAN_RUN)
  }

  private fun show(look: HeaderLook, vararg records: WorkoutRecord) {
    workouts.publish(records.toList())
    stage.open(look)
  }

  /** The titles of the listed workouts, the newest first. */
  private fun assertTitles(vararg titles: String) {
    val rows = rows()
    val known = setOf(STORED_RUN, RUSSIAN_RUN, COACH_RUN)
    assertEquals(
      titles.map { listOf(it) },
      rows.map { row -> row.filter(known::contains) },
      "$rows",
    )
  }

  /** The texts of every row in the order they are drawn: the date, the title and the facts. */
  private fun rows(): List<List<String>> {
    compose.waitForIdle()
    return (0 until MAX_ROWS).mapNotNull { index ->
      compose
        .onAllNodesWithTag("$DETAIL_SESSION_ROW_TAG:$index", useUnmergedTree = true)
        .fetchSemanticsNodes()
        .singleOrNull()
        ?.texts()
    }
  }

  private fun SemanticsNode.texts(): List<String> =
    config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
      children.flatMap { it.texts() }

  private companion object {
    const val MAX_ROWS = 5
  }
}

private val outdoorRun =
  Exercise(
    ExerciseId(RUN_EXERCISE),
    "Outdoor Run",
    MovementPattern.Locomotion,
    listOf(Equipment.RunningRoute),
  )

private val noTimer = TimerSpec(null, null, null, null, null, null)

private fun block(exerciseId: String) =
  Block(
    BlockKind.Metcon,
    BlockFormat.ForTime,
    noTimer,
    listOf(Item(exerciseId, null, 1, null, null, null, null, null, null, null)),
    null,
  )

/** The form in which the app stores a run started by the user. */
private fun freeRun(id: String, day: Int) = coachRun(id, day, STORED_RUN)

/** A run from the coach is the same single block; only its own title tells it apart. */
private fun coachRun(id: String, day: Int, title: String) =
  finished(id, day, title, listOf(block(RUN_EXERCISE)))

/** A plan with a run and another block is not a run session, whatever its title is. */
private fun largerWorkout(id: String, day: Int) =
  finished(id, day, STORED_RUN, listOf(block(RUN_EXERCISE), block("squat")))

private fun finished(id: String, day: Int, title: String, blocks: List<Block>): WorkoutRecord {
  val at = Instant.parse("2026-12-0${day}T09:00:00Z")
  return WorkoutRecord(
    id = id,
    createdAt = at,
    status = WorkoutStatus.Completed,
    checkin = null,
    plan = WorkoutPlan(title, "", 60, blocks),
    promptVersion = 0,
    edits = emptyList(),
    setLogs = listOf(SetLog(0, 0, 0, null, null, 1_500, true, 5_000.0)),
    metconResults = emptyList(),
    feedback = Feedback(5, null, emptyMap()),
    completedAt = at,
  )
}
