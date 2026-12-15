package com.nullnumber1.aifit.features.catalog

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Russian cardinal forms: one, few, many, and other for fractions. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class RussianPluralsTest {

  private val resources = ApplicationProvider.getApplicationContext<Context>().resources

  @Test
  fun `session unit has all Russian forms`() {
    assertForms(
      R.plurals.catalog_detail_sessions,
      listOf("тренировка", "тренировки", "тренировок", "тренировок", "тренировка"),
      "strings_catalog_detail.xml",
    )
  }

  @Test
  fun `filter option description has all Russian forms`() {
    assertForms(
      R.plurals.catalog_filter_option_description,
      listOf(
        "Фильтр Squat, 1 упражнение",
        "Фильтр Squat, 2 упражнения",
        "Фильтр Squat, 5 упражнений",
        "Фильтр Squat, 11 упражнений",
        "Фильтр Squat, 21 упражнение",
      ),
      "strings_catalog_list.xml",
    ) {
      arrayOf("Squat", it)
    }
  }

  @Test
  fun `filter count description has all Russian forms`() {
    assertForms(
      R.plurals.catalog_filters_count,
      listOf(
        "Фильтры, выбран 1",
        "Фильтры, выбрано 2",
        "Фильтры, выбрано 5",
        "Фильтры, выбрано 11",
        "Фильтры, выбран 21",
      ),
      "strings_catalog_list.xml",
    ) {
      arrayOf(it)
    }
  }

  /** Android selects other only for fractions, which an int quantity cannot express. */
  private fun assertForms(
    resId: Int,
    expected: List<String>,
    file: String,
    args: (Int) -> Array<Any> = { emptyArray() },
  ) {
    listOf(1, 2, 5, 11, 21).zip(expected).forEach { (count, text) ->
      assertEquals(text, resources.getQuantityString(resId, count, *args(count)), "count $count")
    }
    val name = resources.getResourceEntryName(resId)
    val xml = File("src/main/res/values-ru/$file").readText()
    val block =
      Regex("""<plurals name="$name"[^>]*>([\s\S]*?)</plurals>""").find(xml)!!.groupValues[1]
    fun item(quantity: String) =
      Regex("""<item quantity="$quantity">(.*?)</item>""").find(block)!!.groupValues[1]
    assertEquals(item("few"), item("other"), "$name: other must match few, not many")
  }
}
