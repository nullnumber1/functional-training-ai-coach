package com.nullnumber1.aifit.features.catalog.detail

import android.content.Context
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.ExerciseLevel
import com.nullnumber1.aifit.core.ui.R as CoreR
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.catalog.R
import java.time.LocalDate
import java.util.Locale
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ExerciseDetailTest {

  @get:Rule val compose = createComposeRule()

  @Test
  fun `custom exercise shows no images and no history`() {
    compose.setContent {
      AppTheme { Surface { ExerciseDetailScreen(sampleCustomContent, {}, {}) } }
    }

    compose.onNodeWithText(label(R.string.catalog_detail_custom_no_images)).assertExists()
    compose.onNodeWithText(label(R.string.catalog_detail_not_done_yet)).assertExists()
    compose.onNodeWithText(label(R.string.catalog_detail_images)).assertDoesNotExist()
  }

  @Test
  fun `history renders a spoken chart and doses with units`() {
    compose.setContent {
      AppTheme { Surface { ExerciseDetailScreen(sampleDetailContent, {}, {}) } }
    }

    compose.onNodeWithText(label(R.string.catalog_detail_top_weight)).assertExists()
    compose
      .onNodeWithContentDescription(
        label(R.string.catalog_detail_chart_description, "65", "kg", "65", "kg"),
      )
      .assertExists()
    // Dates and doses are separate nodes: no glued numbers, no unicode separators anywhere.
    val text = compose.onRoot(useUnmergedTree = true).fetchSemanticsNode().allText()
    assertTrue(text.contains("60 kg"))
    assertFalse(text.contains('×'))
    assertFalse(text.contains('·'))
    compose.onNodeWithText("Dec 12", substring = true).assertExists()
    compose.onAllNodesWithContentDescription("60 kg", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("5 reps", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("62.5 kg", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("3 reps", useUnmergedTree = true).assertCountEquals(1)
  }

  @Test
  fun `a session without logged sets shows its workout title and Not logged`() {
    val state =
      sampleDetailContent.copy(
        topKg = emptyList(),
        lastSessions =
          listOf(
            SessionFacts(
              LocalDate.of(2026, 12, 5),
              emptyList(),
              workoutTitle = "Morning strength",
            ),
          ),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithText("Dec 5").assertExists()
    compose.onNodeWithText("Morning strength").assertExists()
    compose.onNodeWithText(label(R.string.catalog_detail_not_logged)).assertExists()
    compose.onNodeWithText(label(R.string.catalog_detail_not_done_yet)).assertDoesNotExist()
    compose.onAllNodesWithContentDescription("kg", substring = true).assertCountEquals(0)
  }

  @Test
  fun `two sessions on one date tell their workouts apart in English`() {
    assertDistinctSessionRows()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `two sessions on one date tell their workouts apart in Russian`() {
    assertDistinctSessionRows()
  }

  /** One empty and one logged session on the same date: each row names its workout and state. */
  private fun assertDistinctSessionRows() {
    val state =
      sampleDetailContent.copy(
        topKg = emptyList(),
        sessionCount = 2,
        lastSessions =
          listOf(
            SessionFacts(
              LocalDate.of(2026, 12, 13),
              emptyList(),
              workoutTitle = "Morning strength",
            ),
            SessionFacts(
              LocalDate.of(2026, 12, 13),
              listOf(SetFact(60.0, 5), SetFact(62.5, 3)),
              workoutTitle = "Evening session",
            ),
          ),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    val first = "$DETAIL_SESSION_ROW_TAG:0"
    val second = "$DETAIL_SESSION_ROW_TAG:1"
    compose
      .onNode(
        hasText("Morning strength") and hasAnyAncestor(hasTestTag(first)),
        useUnmergedTree = true,
      )
      .assertExists()
    compose
      .onNode(
        hasText(label(R.string.catalog_detail_not_logged)) and hasAnyAncestor(hasTestTag(first)),
        useUnmergedTree = true,
      )
      .assertExists()
    compose
      .onNode(
        hasText("Evening session") and hasAnyAncestor(hasTestTag(second)),
        useUnmergedTree = true,
      )
      .assertExists()
    compose
      .onAllNodesWithContentDescription(repsChip(5), useUnmergedTree = true)
      .assertCountEquals(1)
    compose
      .onAllNodesWithContentDescription(repsChip(3), useUnmergedTree = true)
      .assertCountEquals(1)
    compose
      .onNode(
        hasText(label(R.string.catalog_detail_not_logged)) and hasAnyAncestor(hasTestTag(second)),
        useUnmergedTree = true,
      )
      .assertDoesNotExist()
  }

  @Test
  fun `one history point still shows its weight`() {
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(singlePoint(), {}, {}) } } }

    // The single-point history row; the hero names its tiles best and last.
    compose.onAllNodesWithContentDescription("65 kg").assertCountEquals(1)
    compose.onAllNodesWithContentDescription("65 kg best").assertCountEquals(1)
    compose.onNodeWithText(label(R.string.catalog_detail_not_done_yet)).assertDoesNotExist()
  }

  @Test
  fun `hero carries best, latest and session count without repeating the name`() {
    compose.setContent {
      AppTheme { Surface { ExerciseDetailScreen(sampleDetailContent, {}, {}) } }
    }

    compose.onNodeWithText(label(R.string.catalog_detail_overview)).assertExists()
    // Equal best and last loads still read as two different figures, never two bare "65 kg".
    compose.onAllNodesWithContentDescription("65 kg best").assertCountEquals(1)
    compose.onAllNodesWithContentDescription("65 kg last").assertCountEquals(1)
    compose.onAllNodesWithContentDescription("65 kg").assertCountEquals(0)
    compose.onAllNodesWithContentDescription("1 session").assertCountEquals(1)
    compose.onAllNodesWithText(sampleDetailContent.exercise.name).assertCountEquals(1)
  }

  @Test
  fun `hero and history badge count all sessions while only five are listed`() {
    val state =
      sampleDetailContent.copy(
        topKg = emptyList(),
        sessionCount = 7,
        lastSessions =
          (1..5).map { SessionFacts(LocalDate.of(2026, 12, it), listOf(SetFact(60.0, 5))) },
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithContentDescription("7 sessions").assertExists()
    compose.onNodeWithContentDescription("1 session").assertDoesNotExist()
    compose.onNodeWithText(label(R.string.catalog_detail_history)).assertExists()
    compose.onNodeWithText("7").assertIsDisplayed()
    compose.onAllNodesWithText("Dec", substring = true).assertCountEquals(5)
  }

  @Test
  fun `a never logged exercise has no zero sessions hero`() {
    assertNoZeroSessionsHero(neverLogged())
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a never logged exercise has no zero sessions hero in Russian`() {
    assertNoZeroSessionsHero(neverLogged())
  }

  @Test
  fun `an exercise with two sessions shows the count in its hero`() {
    assertSessionCountInHero(2)
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `an exercise with two sessions shows the count in its hero in Russian`() {
    assertSessionCountInHero(2)
  }

  @Test
  fun `error state is distinct from a missing exercise`() {
    compose.setContent {
      AppTheme { Surface { ExerciseDetailScreen(ExerciseDetailUiState.Error, {}, {}) } }
    }

    compose.onNodeWithText(label(R.string.catalog_detail_error_title)).assertExists()
    compose.onNodeWithText(label(R.string.catalog_detail_error_body)).assertExists()
    compose.onNodeWithText(label(R.string.catalog_detail_not_found_title)).assertDoesNotExist()
  }

  @Test
  fun `error state retries through its own callback`() {
    var retries = 0
    compose.setContent {
      AppTheme { Surface { ExerciseDetailScreen(ExerciseDetailUiState.Error, {}, { retries++ }) } }
    }

    compose.onNodeWithText(label(R.string.catalog_retry)).performClick()

    assertEquals(1, retries)
  }

  @Test
  fun `muscles row shows localized names instead of catalog keys`() {
    val state =
      sampleDetailContent.copy(
        exercise =
          sampleDetailContent.exercise.copy(muscles = listOf("lower_back", "quadriceps", "lats")),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithText("Lower back, quadriceps, lats").assertExists()
    compose.onNodeWithText("lower_back, quadriceps, lats").assertDoesNotExist()
  }

  @Test
  fun `muscles row falls back to a readable form for an unknown key`() {
    val state =
      sampleDetailContent.copy(
        exercise = sampleDetailContent.exercise.copy(muscles = listOf("some_obscure_muscle")),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithText("Some obscure muscle").assertExists()
    compose.onNodeWithText("some_obscure_muscle").assertDoesNotExist()
  }

  @Test
  @Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `muscles row shows Russian names for catalog keys`() {
    val state =
      sampleDetailContent.copy(
        exercise =
          sampleDetailContent.exercise.copy(muscles = listOf("lower_back", "quadriceps", "lats")),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithText("Поясница, квадрицепсы, широчайшие").assertExists()
  }

  @Test
  fun `an exercise without muscles drops the whole muscles row`() {
    val state =
      sampleDetailContent.copy(
        exercise = sampleDetailContent.exercise.copy(muscles = emptyList()),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithText(label(R.string.catalog_detail_muscles)).assertDoesNotExist()
    compose.onNodeWithText(label(R.string.catalog_detail_pattern)).assertExists()
    compose.onNodeWithText(label(R.string.catalog_detail_equipment)).assertExists()
  }

  @Test
  fun `a known level gets its own metadata row`() {
    val state =
      sampleDetailContent.copy(
        exercise = sampleDetailContent.exercise.copy(level = ExerciseLevel.Expert),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithText(label(R.string.catalog_detail_level)).assertExists()
    compose.onNodeWithText(label(CoreR.string.exercise_level_expert)).assertExists()
  }

  @Test
  fun `an absent level drops the whole row`() {
    compose.setContent {
      AppTheme { Surface { ExerciseDetailScreen(sampleDetailContent, {}, {}) } }
    }

    compose.onNodeWithText(label(R.string.catalog_detail_level)).assertDoesNotExist()
    compose.onNodeWithText(label(CoreR.string.exercise_level_expert)).assertDoesNotExist()
  }

  @Test
  fun `kg labels drop the binary tail of a float`() {
    assertEquals("62.3", 62.3f.kgLabel(Locale.ENGLISH))
    assertEquals("60", 60f.kgLabel(Locale.ENGLISH))
    assertEquals("102.5", 102.5f.kgLabel(Locale.ENGLISH))
  }

  @Test
  fun `mixed facts show bodyweight reps hold minutes and run distance with pace`() {
    compose.setContent {
      AppTheme { Surface { ExerciseDetailScreen(sampleMixedFactsContent, {}, {}) } }
    }

    // Bodyweight session: two reps chips, no weight chip.
    compose.onAllNodesWithContentDescription("8 reps", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("10 reps", useUnmergedTree = true).assertCountEquals(1)
    compose.onAllNodesWithContentDescription("kg", substring = true).assertCountEquals(0)
    // A 60 s hold reads as one minute.
    compose.onNodeWithContentDescription("1 min").assertExists()
    // The run row shows distance, time and per-km pace as three separate chips.
    compose.onNodeWithContentDescription("1 km").assertExists()
    compose.onNodeWithContentDescription("5 min 30 s").assertExists()
    compose.onNodeWithContentDescription("5 min 30 s per km").assertExists()
    compose
      .onAllNodesWithContentDescription("per km", substring = true, useUnmergedTree = true)
      .assertCountEquals(1)
  }

  @Test
  fun `repeated sets keep one chip row each without a folded set count`() {
    val state =
      sampleDetailContent.copy(
        lastSessions =
          listOf(
            SessionFacts(
              LocalDate.of(2026, 12, 12),
              listOf(SetFact(60.0, 5), SetFact(60.0, 5)),
            ),
          ),
      )
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onAllNodesWithContentDescription("5 reps", useUnmergedTree = true).assertCountEquals(2)
    compose.onAllNodesWithContentDescription("60 kg", useUnmergedTree = true).assertCountEquals(2)
    compose.onAllNodesWithContentDescription("2 sets", useUnmergedTree = true).assertCountEquals(0)
  }

  private fun singlePoint() =
    sampleDetailContent.copy(
      topKg = listOf(WeightPoint(LocalDate.of(2026, 12, 12), 65f)),
      lastSessions = emptyList(),
    )

  private fun neverLogged() =
    sampleDetailContent.copy(
      exercise = sampleDetailContent.exercise.copy(name = "Advanced Kettlebell Windmill"),
      topKg = emptyList(),
      lastSessions = emptyList(),
      sessionCount = 0,
    )

  private fun assertNoZeroSessionsHero(state: ExerciseDetailUiState.Content) {
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithTag(DETAIL_OVERVIEW_CARD_TAG).assertDoesNotExist()
    compose.onNodeWithContentDescription(sessionsLabel(0)).assertDoesNotExist()
    // The empty state is still present exactly once, in the History row.
    compose.onNodeWithText(label(R.string.catalog_detail_not_done_yet)).assertExists()
    compose.onNodeWithText(label(R.string.catalog_detail_details)).assertExists()
  }

  private fun assertSessionCountInHero(count: Int) {
    val state = sampleDetailContent.copy(sessionCount = count)
    compose.setContent { AppTheme { Surface { ExerciseDetailScreen(state, {}, {}) } } }

    compose.onNodeWithTag(DETAIL_OVERVIEW_CARD_TAG).assertExists()
    compose.onNodeWithContentDescription(sessionsLabel(count)).assertExists()
  }

  /** "0 sessions", composed the same way as the tile: the value followed by the plural unit. */
  private fun sessionsLabel(count: Int): String {
    val unit =
      ApplicationProvider.getApplicationContext<Context>()
        .resources
        .getQuantityString(
          R.plurals.catalog_detail_sessions,
          count,
        )
    return "$count $unit"
  }

  /** Spoken chip text, composed from the plural unit of the current UI locale. */
  private fun repsChip(count: Int): String {
    val unit =
      ApplicationProvider.getApplicationContext<Context>()
        .resources
        .getQuantityString(CoreR.plurals.dose_unit_reps, count)
    return "$count $unit"
  }

  private fun label(resId: Int, vararg args: Any): String =
    ApplicationProvider.getApplicationContext<Context>().getString(resId, *args)

  /** Every text node, including chips, so glued symbols cannot hide in a single node. */
  private fun SemanticsNode.allText(): String = buildString {
    config.getOrNull(SemanticsProperties.Text)?.forEach { append(it.text) }
    children.forEach { append(it.allText()) }
  }
}
