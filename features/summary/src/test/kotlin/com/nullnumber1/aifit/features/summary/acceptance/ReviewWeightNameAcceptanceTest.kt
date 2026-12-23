package com.nullnumber1.aifit.features.summary.acceptance

import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.ExerciseText
import com.nullnumber1.aifit.core.model.TextLanguage
import com.nullnumber1.aifit.core.ui.theme.AppTheme
import com.nullnumber1.aifit.features.summary.DebriefCallbacks
import com.nullnumber1.aifit.features.summary.DebriefUiState
import com.nullnumber1.aifit.features.summary.ReviewRow
import com.nullnumber1.aifit.features.summary.ReviewTitle
import com.nullnumber1.aifit.features.summary.ReviewValues
import com.nullnumber1.aifit.features.summary.SummaryScreen
import com.nullnumber1.aifit.features.summary.SummaryUiState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Acceptance tests of #731 on the weights of the debrief review: two sets of a squat and one set of
 * a row. The wording is free, so a name is judged by its parts.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ReviewWeightNameAcceptanceTest {
  @get:Rule val compose = createComposeRule()

  private val restoration = StateRestorationTester(compose)
  private lateinit var readers: Map<String, FieldReader>
  private var names by mutableStateOf(CATALOG)

  // The host keeps the facts, as the view model does.
  private var rows by
    mutableStateOf(
      listOf(
        row(FIRST_SQUAT, SQUAT_ID, 62.5),
        row(SECOND_SQUAT, SQUAT_ID, null),
        row(ROW, ROW_ID, 40.5),
      ),
    )

  @Test fun `every weight names its exercise, its set and what it is`() = assertNames(ENGLISH)

  @Test
  @Config(qualifiers = "ru-w411dp-h891dp-xxhdpi")
  fun `every Russian weight names its exercise, its set and what it is`() = assertNames(RUSSIAN)

  @Test
  fun `the unit is still given`() {
    open()

    readers.forEach { (key, reader) ->
      assertTrue("kg" in reader.texts(), "no unit at $key: ${reader.texts()}")
    }
  }

  @Test
  fun `an exercise that left the catalog has the name of the table`() {
    names = CATALOG - SQUAT_ID
    open()

    assertName(FIRST_SQUAT, "Exercise", set = 1, ENGLISH)
    assertName(SECOND_SQUAT, "Exercise", set = 2, ENGLISH)
    assertName(ROW, ENGLISH.row, set = null, ENGLISH)
  }

  @Test
  fun `the names stay with their rows after an edit of a set`() {
    open()

    compose.runOnIdle {
      rows = rows.map {
        if (it.key != SECOND_SQUAT) it
        else it.copy(actual = ReviewValues(kg = 70.0, reps = 5), revision = 1)
      }
    }
    compose.waitForIdle()

    assertEquals("70", value(SECOND_SQUAT))
    assertEveryName(ENGLISH)
  }

  @Test
  fun `the names and a typed weight are the same after a recreation`() {
    open()
    type(SECOND_SQUAT, "57.5")
    val before = readers.mapValues { (_, reader) -> reader.texts() }

    restoration.emulateSavedInstanceStateRestore()
    compose.waitForIdle()

    assertEquals("57.5", value(SECOND_SQUAT))
    assertEquals(before, readers.mapValues { (_, reader) -> reader.texts() })
    assertEveryName(ENGLISH)
  }

  @Test
  fun `the cursor moves through a typed weight`() {
    open()
    type(SECOND_SQUAT, "102.5")

    readers.getValue(SECOND_SQUAT).assertCursorMovesThroughText()
    readers.getValue(FIRST_SQUAT).assertCursorMovesThroughText()
  }

  private fun assertNames(words: Words) {
    open()

    assertEveryName(words)
    val texts = readers.values.map { it.texts() }
    assertEquals(texts.size, texts.toSet().size, "two fields sound alike: $texts")
  }

  private fun assertEveryName(words: Words) {
    assertName(FIRST_SQUAT, words.squat, set = 1, words)
    assertName(SECOND_SQUAT, words.squat, set = 2, words)
    assertName(ROW, words.row, set = null, words)
  }

  private fun assertName(key: String, exercise: String, set: Int?, words: Words) {
    // The field gives its value as a text too.
    val texts = readers.getValue(key).texts() - value(key)
    val name = texts.joinToString(" ")
    assertEquals(1, name.split(exercise).size - 1, "\"$exercise\" once at $key: $texts")
    listOf(words.actual, words.weight).forEach { word ->
      assertTrue(name.contains(word, ignoreCase = true), "no \"$word\" at $key: $texts")
    }
    // The only number is the one of the set.
    val numbers = Regex("[0-9]+").findAll(name).map { it.value.toInt() }.toList()
    if (set != null) assertEquals(listOf(set), numbers, "the number of the set at $key: $texts")
  }

  private fun open() {
    readers = rows.associate { it.key to FieldReader(compose, hasTestTag(tag(it.key))) }
    restoration.setContent {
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
            debriefCallbacks = callbacks,
            reviewNames = names,
          )
        }
      }
    }
    compose.waitForIdle()
  }

  private val callbacks =
    DebriefCallbacks(
      onContinue = {},
      onAnswer = {},
      onSend = {},
      onEnough = {},
      onKgChanged = { key, kg ->
        rows = rows.map { if (it.key == key) it.copy(actual = it.actual?.copy(kg = kg)) else it }
      },
      onRowEdited = { _, _ -> },
      onRetry = {},
      onSaveWithoutDetails = {},
      onSave = {},
      onDictate = {},
    )

  private fun type(key: String, text: String) {
    compose.onNodeWithTag(tag(key)).performScrollTo().performTextReplacement(text)
    compose.waitForIdle()
  }

  private fun value(key: String): String =
    compose
      .onNodeWithTag(tag(key))
      .fetchSemanticsNode()
      .config[SemanticsProperties.EditableText]
      .text

  /** Words that a name must have in one language. */
  private class Words(val squat: String, val row: String, val actual: String, val weight: String)

  private companion object {
    const val FIRST_SQUAT = "s:0:0:0"
    const val SECOND_SQUAT = "s:0:0:1"
    const val ROW = "s:1:0:0"
    const val SQUAT_ID = "synthetic_squat"
    const val ROW_ID = "synthetic_row"

    val ENGLISH = Words("Back squat", "Barbell row", actual = "actual", weight = "weight")
    val RUSSIAN = Words("Присед со штангой", "Тяга штанги", actual = "факт", weight = "вес")

    val CATALOG =
      mapOf(
        SQUAT_ID to text(RUSSIAN.squat, ENGLISH.squat),
        ROW_ID to text(RUSSIAN.row, ENGLISH.row),
      )

    fun text(russian: String, english: String) =
      ExerciseText(russian, english, emptyList(), TextLanguage.RU)

    fun row(key: String, exercise: String, kg: Double?) =
      ReviewRow(
        key = key,
        title = ReviewTitle.Catalog(exercise),
        plan = ReviewValues(kg = 60.0, reps = 8),
        actual = ReviewValues(kg = kg, reps = 6),
        editableKg = true,
      )

    fun tag(key: String) = "summary-review-kg-$key"
  }
}
