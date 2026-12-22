package com.nullnumber1.aifit.features.checkin.acceptance

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.checkin.R
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val NO_BREAK_SPACE = '\u00A0'

/** Acceptance tests of #641 on the resources: the number and its word are joined in every form. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en")
class LastWorkoutPluralAcceptanceTest {
  private val context: Context = ApplicationProvider.getApplicationContext()

  @Test
  fun `every English form has an escaped no-break space after the number`() =
    checkForms("values", setOf("one", "other"))

  /** The form for fractions is never picked for whole days, so only the file can show it. */
  @Test
  fun `every Russian form has an escaped no-break space after the number`() =
    checkForms("values-ru", setOf("one", "few", "many", "other"))

  @Test
  fun `the English text keeps the number with its word`() =
    checkJoined(mapOf(1 to "day", 2 to "days", 5 to "days", 21 to "days", 100 to "days"))

  @Test
  @Config(qualifiers = "ru")
  fun `the Russian text keeps the number with its word`() =
    checkJoined(
      mapOf(1 to "день", 2 to "дня", 4 to "дня", 5 to "дней", 11 to "дней", 21 to "день"),
    )

  @Test
  fun `the English wording does not change`() {
    assertEquals("Last workout 1 day ago", plainText(1))
    assertEquals("Last workout 4 days ago", plainText(4))
  }

  @Test
  @Config(qualifiers = "ru")
  fun `the Russian wording does not change`() {
    assertEquals("Последняя тренировка 1 день назад", plainText(1))
    assertEquals("Последняя тренировка 4 дня назад", plainText(4))
    assertEquals("Последняя тренировка 5 дней назад", plainText(5))
  }

  private fun checkForms(folder: String, quantities: Set<String>) {
    val xml = File("src/main/res/$folder/strings_today.xml").readText()
    val body =
      Regex("""<plurals name="today_last_workout_days"[^>]*>([\s\S]*?)</plurals>""")
        .find(xml)
        ?.groupValues
        ?.get(1)
        .orEmpty()
    val forms =
      Regex("""<item quantity="(\w+)">([\s\S]*?)</item>""").findAll(body).associate {
        it.groupValues[1] to it.groupValues[2]
      }
    assertEquals(quantities, forms.keys, "forms in $folder")
    // A Unicode escape or a character reference: both are visible in the file.
    val joined = Regex("""%(1\$)?d(\\u00a0|&#160;|&#xa0;)\p{L}""", RegexOption.IGNORE_CASE)
    val broken = forms.filterValues { !joined.containsMatchIn(it) }
    assertTrue(broken.isEmpty(), "no escaped no-break space after the number in $folder: $broken")
  }

  private fun checkJoined(words: Map<Int, String>) {
    val broken =
      words
        .map { (days, word) -> text(days) to "$days$NO_BREAK_SPACE$word" }
        .filter { (text, joined) -> joined !in text }
    assertTrue(broken.isEmpty(), "the number can part from its word: $broken")
  }

  private fun plainText(days: Int): String = text(days).replace(NO_BREAK_SPACE, ' ')

  private fun text(days: Int): String =
    context.resources.getQuantityString(R.plurals.today_last_workout_days, days, days)
}
