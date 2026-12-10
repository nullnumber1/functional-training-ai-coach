package com.nullnumber1.aifit.features.catalog

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.features.catalog.vm.sessionDate
import java.time.LocalDate
import kotlin.test.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The exercise card session date follows the device locale. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class RussianDateFormatTest {

  @Test
  fun `Russian session date puts the day before the month`() {
    assertEquals("28 дек.", sessionDate.format(LocalDate.of(2026, 12, 28)))
  }

  @Test
  @Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
  fun `English session date keeps its original order`() {
    assertEquals("Dec 28", sessionDate.format(LocalDate.of(2026, 12, 28)))
  }
}
