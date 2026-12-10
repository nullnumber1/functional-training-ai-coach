package com.nullnumber1.aifit.features.checkin

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru")
class RussianPluralsTest {

  @Test
  fun `Russian minutes option uses all four quantity forms`() {
    val expected =
      mapOf(
        1 to "1 минута",
        2 to "2 минуты",
        5 to "5 минут",
        11 to "11 минут",
        21 to "21 минута",
      )
    expected.forEach { (count, text) ->
      assertEquals(text, quantity(R.plurals.checkin_minutes_option, count))
    }
  }

  @Test
  fun `Russian last workout days use all four quantity forms`() {
    val expected =
      mapOf(
        1 to "Последняя тренировка 1 день назад",
        2 to "Последняя тренировка 2 дня назад",
        5 to "Последняя тренировка 5 дней назад",
        11 to "Последняя тренировка 11 дней назад",
        21 to "Последняя тренировка 21 день назад",
      )
    expected.forEach { (count, text) ->
      assertEquals(text, quantity(R.plurals.today_last_workout_days, count))
    }
  }

  @Test
  fun `streaming plurals have exactly four Russian quantity forms`() {
    val xml = File("src/main/res/values-ru/strings_today.xml").readText()
    listOf(
        "today_generating_elapsed",
        "today_generating_chars",
        "today_generating_blocks",
        "today_last_workout_days",
      )
      .forEach { name ->
        val body =
          Regex("""<plurals name="$name"[^>]*>([\s\S]*?)</plurals>""")
            .find(xml)
            ?.groupValues
            ?.get(1) ?: error("No plural $name in values-ru/strings_today.xml")
        val forms =
          Regex("""<item quantity="(\w+)">""").findAll(body).map { it.groupValues[1] }.toList()
        assertEquals(name, listOf("one", "few", "many", "other"), forms)
      }
  }

  @Test
  fun `streaming plurals agree with Russian numbers`() {
    val expected =
      mapOf(
        R.plurals.today_generating_elapsed to
          mapOf(
            0 to "0 секунд",
            1 to "1 секунда",
            2 to "2 секунды",
            5 to "5 секунд",
            11 to "11 секунд",
            21 to "21 секунда",
          ),
        R.plurals.today_generating_chars to
          mapOf(
            1 to "Получен 1 символ",
            2 to "Получено 2 символа",
            5 to "Получено 5 символов",
            11 to "Получено 11 символов",
            21 to "Получен 21 символ",
          ),
        R.plurals.today_generating_blocks to
          mapOf(
            1 to "Готов 1 блок",
            2 to "Готово 2 блока",
            5 to "Готово 5 блоков",
            11 to "Готово 11 блоков",
            21 to "Готов 21 блок",
          ),
      )
    expected.forEach { (id, cases) ->
      cases.forEach { (count, text) -> assertEquals(text, quantity(id, count)) }
    }
  }

  private fun quantity(id: Int, count: Int): String =
    ApplicationProvider.getApplicationContext<Context>()
      .resources
      .getQuantityString(id, count, count)
}
