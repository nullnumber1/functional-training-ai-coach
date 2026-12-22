package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.Block
import com.nullnumber1.aifit.core.model.BlockFormat
import com.nullnumber1.aifit.core.model.BlockKind
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.Item
import com.nullnumber1.aifit.core.model.Load
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.model.TimerSpec
import com.nullnumber1.aifit.core.model.WorkoutPlan
import com.nullnumber1.aifit.core.model.history.DebriefFacts
import com.nullnumber1.aifit.core.model.history.SetLog
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.DebriefCallbacks
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryUiState
import com.nullnumber1.aifit.features.summary.buildReviewRows
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #731 on an exercise that the plan has more than once. The name of its weight
 * gives the block when the exercise is in several blocks, and the item when it is several times in
 * one block. Every item has two sets.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewWeightPlaceAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  @Test fun `an exercise in two blocks names the block`() = assertBlocks(ENGLISH)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a Russian exercise in two blocks names the block`() = assertBlocks(RUSSIAN)

  @Test fun `an exercise twice in one block names the item`() = assertItems(ENGLISH)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a Russian exercise twice in one block names the item`() = assertItems(RUSSIAN)

  @Test fun `an exercise in two blocks and twice in one of them names both`() = assertBoth(ENGLISH)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `a Russian exercise in two blocks and twice in one of them names both`() = assertBoth(RUSSIAN)

  private fun assertBlocks(words: Words) =
    assertNames(
      words,
      listOf(listOf(SQUAT_ID), listOf(ROW_ID, SQUAT_ID)),
      listOf(
        Expected(block = 0, item = 0, words.squat, listOf("${words.block} 1")),
        Expected(block = 1, item = 0, words.row, emptyList()),
        Expected(block = 1, item = 1, words.squat, listOf("${words.block} 2")),
      ),
    )

  private fun assertItems(words: Words) =
    assertNames(
      words,
      listOf(listOf(SQUAT_ID, ROW_ID, SQUAT_ID)),
      listOf(
        Expected(block = 0, item = 0, words.squat, listOf("${words.item} 1")),
        Expected(block = 0, item = 1, words.row, emptyList()),
        Expected(block = 0, item = 2, words.squat, listOf("${words.item} 3")),
      ),
    )

  private fun assertBoth(words: Words) =
    assertNames(
      words,
      listOf(listOf(SQUAT_ID), listOf(SQUAT_ID, ROW_ID, SQUAT_ID)),
      listOf(
        Expected(block = 0, item = 0, words.squat, listOf("${words.block} 1")),
        Expected(block = 1, item = 0, words.squat, listOf("${words.block} 2", "${words.item} 1")),
        Expected(block = 1, item = 1, words.row, emptyList()),
        Expected(block = 1, item = 2, words.squat, listOf("${words.block} 2", "${words.item} 3")),
      ),
    )

  private fun assertNames(words: Words, blocks: List<List<String>>, expected: List<Expected>) {
    val readers = open(blocks)

    expected.forEach { place ->
      repeat(SETS) { set ->
        val key = "s:${place.block}:${place.item}:$set"
        val name = readers.getValue(key).texts().joinToString(" ")
        val parts = place.parts + "${words.set} ${set + 1}"
        assertEquals(1, name.split(place.exercise).size - 1, "\"${place.exercise}\" once: $name")
        listOf(words.actual, words.weight).forEach { word ->
          assertTrue(name.contains(word, ignoreCase = true), "no \"$word\" at $key: $name")
        }
        // Every number of the name with the word before it: a part too many is an error as well.
        val numbered = Regex("""\p{L}+ [0-9]+""").findAll(name).map { it.value.lowercase() }
        assertEquals(parts, numbered.toList(), "the place of the weight at $key: $name")
      }
    }
    val texts = readers.values.map { it.texts() }
    assertEquals(texts.size, texts.toSet().size, "two fields sound alike: $texts")
  }

  /** Shows the review of a plan with these exercises, every set done; readers by the row key. */
  private fun open(blocks: List<List<String>>): Map<String, FieldReader> {
    val logs = blocks.flatMapIndexed { block, items ->
      items.indices.flatMap { item ->
        List(SETS) { set ->
          SetLog(block, item, set, kg = 60.0, reps = 5, timeSec = null, done = true)
        }
      }
    }
    val rows = buildReviewRows(plan(blocks), DebriefFacts(setLogs = logs))
    val readers = rows.associate {
      it.key to FieldReader(compose, hasTestTag("summary-review-kg-${it.key}"))
    }
    compose.setContent {
      AppTheme {
        Surface {
          SummaryScreen(
            state = SummaryUiState(workoutTitle = "Synthetic session", effort = 8),
            onEffort = {},
            onBlockRating = { _, _ -> },
            onHowItWent = {},
            onDictate = {},
            onSave = {},
            debrief = DebriefUiState.Review(rows),
            debriefCallbacks = CALLBACKS,
            reviewNames = CATALOG,
          )
        }
      }
    }
    compose.waitForIdle()
    return readers
  }

  /** One position of the plan, zero-based, and the numbered parts of its name before the set. */
  private class Expected(
    val block: Int,
    val item: Int,
    val exercise: String,
    val parts: List<String>,
  )

  /** Words that a name must have in one language. */
  private class Words(
    val squat: String,
    val row: String,
    val block: String,
    val item: String,
    val set: String,
    val actual: String,
    val weight: String,
  )

  private companion object {
    const val SETS = 2
    const val SQUAT_ID = "synthetic_squat"
    const val ROW_ID = "synthetic_row"

    val ENGLISH = Words("Back squat", "Barbell row", "block", "item", "set", "actual", "weight")
    val RUSSIAN =
      Words("Присед со штангой", "Тяга штанги", "блок", "пункт", "подход", "факт", "вес")

    val CATALOG =
      mapOf(
        SQUAT_ID to text(RUSSIAN.squat, ENGLISH.squat),
        ROW_ID to text(RUSSIAN.row, ENGLISH.row),
      )

    val CALLBACKS =
      DebriefCallbacks(
        onContinue = {},
        onAnswer = {},
        onSend = {},
        onEnough = {},
        onKgChanged = { _, _ -> },
        onRowEdited = { _, _ -> },
        onRetry = {},
        onSaveWithoutDetails = {},
        onSave = {},
        onDictate = {},
      )

    fun text(russian: String, english: String) =
      ExerciseText(russian, english, emptyList(), TextLanguage.RU)

    fun plan(blocks: List<List<String>>) =
      WorkoutPlan(
        "Synthetic session",
        "Synthetic reason",
        40,
        blocks.map { items ->
          Block(
            BlockKind.Strength,
            BlockFormat.Sets,
            TimerSpec(null, null, null, null, null, null),
            items.map { exercise ->
              Item(exercise, null, SETS, 5, null, null, null, Load(60.0, null, null), null, null)
            },
            null,
          )
        },
      )
  }
}
