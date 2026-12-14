package com.nullnumber1.aifit.features.workout

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Russian needs one, few, many and other for every number with a unit. The cases below check the
 * text of each selected form; the resource test also checks that all four items are declared, so
 * removing any item (including few, whose text otherwise matches other) fails the test.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class RussianPluralsTest {
  private val resources = ApplicationProvider.getApplicationContext<Context>().resources

  @Test
  fun `every plural declares one few many and other`() {
    val plurals = Regex("""<plurals\s+name="([^"]+)"[^>]*>([\s\S]*?)</plurals>""")
    val quantities = Regex("""<item\s+quantity="([^"]+)"""")
    val declared =
      File("src/main/res/values-ru")
        .listFiles()
        .orEmpty()
        .flatMap { file ->
          plurals.findAll(file.readText()).map { match ->
            match.groupValues[1] to
              quantities.findAll(match.groupValues[2]).map { it.groupValues[1] }.toList()
          }
        }
        .toMap()

    assertEquals(expectedPlurals.toSet(), declared.keys)
    expectedPlurals.forEach { name ->
      assertEquals(listOf("one", "few", "many", "other"), declared.getValue(name), name)
    }
  }

  @Test
  fun `rework elapsed seconds`() =
    assertForms(
      R.plurals.preview_rework_elapsed,
      listOf(
        1 to "1 секунда",
        2 to "2 секунды",
        5 to "5 секунд",
        11 to "11 секунд",
        21 to "21 секунда",
      ),
    )

  @Test
  fun `edited seconds`() =
    assertForms(
      R.plurals.workout_edit_seconds,
      listOf(
        1 to "1 секунда",
        2 to "2 секунды",
        5 to "5 секунд",
        11 to "11 секунд",
        21 to "21 секунда",
      ),
    )

  @Test
  fun `log reps in a set table cell`() =
    assertForms(
      R.plurals.log_unit_reps,
      listOf(
        1 to "раз",
        2 to "раза",
        5 to "раз",
        11 to "раз",
        21 to "раз",
      ),
    )

  @Test
  fun `edited calories`() =
    assertForms(
      R.plurals.workout_edit_calories_value,
      listOf(
        1 to "1 ккал",
        2 to "2 ккал",
        5 to "5 ккал",
        11 to "11 ккал",
        21 to "21 ккал",
      ),
    )

  @Test
  fun `download progress in megabytes`() =
    assertForms(
      R.plurals.preview_model_download_progress,
      listOf(
        1 to "Загружено 1 мегабайт из 167",
        2 to "Загружено 2 мегабайта из 167",
        5 to "Загружено 5 мегабайт из 167",
        11 to "Загружено 11 мегабайт из 167",
        21 to "Загружено 21 мегабайт из 167",
      ),
    ) { count ->
      arrayOf(count, 167)
    }

  @Test
  fun `rest duration on the run screen`() =
    assertForms(
      R.plurals.run_rest_duration,
      listOf(
        1 to "Отдых 1 секунду",
        2 to "Отдых 2 секунды",
        5 to "Отдых 5 секунд",
        11 to "Отдых 11 секунд",
        21 to "Отдых 21 секунду",
      ),
    )

  @Test
  fun `minutes left`() =
    assertForms(
      R.plurals.run_minutes_left,
      listOf(
        1 to "1 минута до конца",
        2 to "2 минуты до конца",
        5 to "5 минут до конца",
        11 to "11 минут до конца",
        21 to "21 минута до конца",
      ),
    )

  /**
   * The rounds counter shows the number in its own Text (WorkoutRunScreen), so the label carries no
   * number: a form with %1$d would render "3 3 раунда выполнено".
   */
  @Test
  fun `completed rounds label has no number of its own`() =
    assertForms(
      R.plurals.run_round_unit,
      listOf(
        1 to "раунд выполнен",
        2 to "раунда выполнено",
        5 to "раундов выполнено",
        11 to "раундов выполнено",
        21 to "раунд выполнен",
      ),
    )

  private fun assertForms(
    id: Int,
    expected: List<Pair<Int, String>>,
    formatArgs: (Int) -> Array<Int> = { count -> arrayOf(count) },
  ) {
    expected.forEach { (count, text) -> assertEquals(text, quantity(id, count, formatArgs)) }
  }

  private fun quantity(id: Int, count: Int, formatArgs: (Int) -> Array<Int>): String =
    resources.getQuantityString(id, count, *formatArgs(count))
}

private val expectedPlurals =
  listOf(
    "preview_rework_elapsed",
    "preview_model_download_progress",
    "log_unit_reps",
    "run_minutes_left",
    "run_round_unit",
    "run_rest_duration",
    "workout_edit_seconds",
    "workout_edit_calories_value",
  )
