package com.nullnumber1.aifit.core.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru")
class RussianPluralsTest {

  @Test fun `every plural has Russian one few many and other forms`() = cases().forEach(::check)

  private fun check(case: Form) {
    val name = context.resources.getResourceEntryName(case.id)
    listOf(1 to case.one, 2 to case.few, 5 to case.many, 11 to case.many, 21 to case.one).forEach {
      (count, word) ->
      assertEquals(
        "$name, count $count",
        if (case.numbered) "$count $word" else word,
        quantity(case.id, count),
      )
    }
    // Fractions select `other`; the platform API takes only an integer quantity.
    val forms = forms(case.id, name)
    quantities.forEach { quantity -> assertTrue("$name has no $quantity form", quantity in forms) }
    val expected = if (case.numbered) "1,5 ${case.few}" else case.few
    assertEquals("$name, other", expected, forms["other"])
  }

  /** Parsed directly: without `few`, the platform silently falls back to `other`. */
  private fun forms(id: Int, name: String): Map<String, String> {
    val file = if (name.startsWith("timer_ring")) "strings.xml" else "strings_model.xml"
    val xml = File("src/main/res/values-ru/$file").readText()
    val body =
      Regex("""<plurals name="$name"[^>]*>([\s\S]*?)</plurals>""").find(xml)?.groupValues?.get(1)
        ?: error("No plural $name in values-ru/$file")
    return Regex("""<item quantity="(one|few|many|other)">([\s\S]*?)</item>""")
      .findAll(body)
      .associate { it.groupValues[1] to it.groupValues[2].replace(decimal, "1,5") }
  }

  private fun quantity(id: Int, count: Int): String =
    context.resources.getQuantityString(id, count, count)

  private data class Form(
    val id: Int,
    val one: String,
    val few: String,
    val many: String,
    val numbered: Boolean = true,
  )

  /** Dose and stat units have no placeholder: their number is a separate chip. */
  private fun cases() =
    listOf(
      Form(R.plurals.timer_ring_minutes, "минута", "минуты", "минут"),
      Form(R.plurals.timer_ring_seconds, "секунда", "секунды", "секунд"),
      Form(R.plurals.dose_unit_sets, "подход", "подхода", "подходов", false),
      Form(R.plurals.dose_unit_reps, "повторение", "повторения", "повторений", false),
      Form(R.plurals.dose_unit_rounds, "раунд", "раунда", "раундов", false),
      Form(R.plurals.dose_unit_calories, "ккал", "ккал", "ккал", false),
      Form(R.plurals.stat_unit_blocks, "блок", "блока", "блоков", false),
      Form(R.plurals.stat_unit_exercises, "упражнение", "упражнения", "упражнений", false),
    )

  private companion object {
    val quantities = listOf("one", "few", "many", "other")
    val decimal = Regex("%1\\${'$'}s|%d")
  }

  private val context: Context
    get() = ApplicationProvider.getApplicationContext()
}
