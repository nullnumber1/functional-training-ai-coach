package com.nullnumber1.aifit.widget.acceptance

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.widget.R
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

private const val PLURAL = "widget_last_workout_days_ago"

/** Acceptance tests of #636: the number of days never stands alone at the end of a line. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class LastWorkoutPluralAcceptanceTest {
  private val noBreakSpace = Char(0xA0)

  /** The ways to write the space in a resource file: the character, its escape or its entity. */
  private val sourceSpace = Regex("""%1[$]d(\u00A0|\\u00[aA]0|&#160;|&#x[aA]0;)\S""")

  @Test
  @Config(qualifiers = "en")
  fun `the English number is joined to the next word`() = assertJoined(1, 2, 5)

  @Test
  @Config(qualifiers = "ru")
  fun `the Russian number is joined to the next word`() = assertJoined(1, 2, 5, 11, 21)

  /** Fractions select the last Russian form, and the platform takes only whole quantities. */
  @Test
  fun `every form in the resources has the no-break space`() {
    assertForms("values", setOf("one", "other"))
    assertForms("values-ru", setOf("one", "few", "many", "other"))
  }

  private fun assertJoined(vararg quantities: Int) {
    val resources = ApplicationProvider.getApplicationContext<Context>().resources
    val texts = quantities.map {
      resources.getQuantityString(R.plurals.widget_last_workout_days_ago, it, it)
    }
    val loose = texts.filterIndexed { index, text -> "${quantities[index]}$noBreakSpace" !in text }
    assertEquals(emptyList(), loose)
  }

  private fun assertForms(folder: String, quantities: Set<String>) {
    val plural = Regex("""<plurals name="$PLURAL"[^>]*>([\s\S]*?)</plurals>""")
    val body =
      File("src/main/res/$folder")
        .listFiles { file -> file.extension == "xml" }
        .orEmpty()
        .firstNotNullOf { plural.find(it.readText())?.groupValues?.get(1) }
    val forms =
      Regex("""<item quantity="(\w+)">([\s\S]*?)</item>""").findAll(body).associate {
        it.groupValues[1] to it.groupValues[2]
      }
    assertEquals(quantities, forms.keys, "forms in $folder")
    forms.forEach { (quantity, text) ->
      assertTrue(sourceSpace.containsMatchIn(text), "$folder, $quantity: $text")
    }
  }
}
