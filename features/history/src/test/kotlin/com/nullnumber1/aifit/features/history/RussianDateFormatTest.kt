package com.nullnumber1.aifit.features.history

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.history.detail.cardDate
import com.nullnumber1.aifit.features.history.detail.editDate
import com.nullnumber1.aifit.features.history.list.rowDate
import com.nullnumber1.aifit.features.history.vm.chartDate
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** One date of every shape shown in history keeps the natural order for the device locale. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class RussianDateFormatTest {

  @Test
  fun `Russian dates put the day before the month`() {
    val date = LocalDate.of(2026, 12, 28)
    assertEquals("28 дек.", rowDate.format(date))
    assertEquals("28 дек.", editDate.format(date))
    assertEquals("28 дек.", chartDate.format(date))
    assertEquals("28 дек. 2026 г.", cardDate.format(date))
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `English dates keep their original order`() {
    val date = LocalDate.of(2026, 12, 28)
    assertEquals("Dec 28", rowDate.format(date))
    assertEquals("Dec 28", editDate.format(date))
    assertEquals("Dec 28", chartDate.format(date))
    assertEquals("Dec 28, 2026", cardDate.format(date))
  }
}
