package com.nullnumber1.aifit.features.history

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
  fun `attendance workouts have all Russian forms`() {
    assertForms(
      R.plurals.progress_attendance_workouts,
      listOf("1 тренировка", "2 тренировки", "5 тренировок", "11 тренировок", "21 тренировка"),
      "strings_progress.xml",
    ) {
      arrayOf(it)
    }
  }

  @Test
  fun `workout stat unit has all Russian forms`() {
    assertForms(
      R.plurals.progress_stat_workouts,
      listOf("тренировка", "тренировки", "тренировок", "тренировок", "тренировка"),
      "strings_progress.xml",
    )
  }

  @Test
  fun `active week stat unit has all Russian forms`() {
    assertForms(
      R.plurals.progress_stat_active_weeks,
      listOf(
        "активная неделя",
        "активные недели",
        "активных недель",
        "активных недель",
        "активная неделя",
      ),
      "strings_progress.xml",
    )
  }

  @Test
  fun `changed block edit has all Russian forms`() {
    assertForms(
      R.plurals.history_detail_edit_block_changed,
      listOf(
        "Изменён 1 блок",
        "Изменено 2 блока",
        "Изменено 5 блоков",
        "Изменено 11 блоков",
        "Изменён 21 блок",
      ),
      "strings_history_detail.xml",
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
