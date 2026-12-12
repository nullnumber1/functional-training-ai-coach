package com.nullnumber1.aifit.core.ui.label

import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.nullnumber1.aifit.core.model.GeoPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Hemisphere letters are localized resources; the number format follows the configuration. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "en-w411dp-h891dp-xxhdpi")
class GeoPointTextEnTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `english caption uses latin hemispheres for all four quadrants`() {
    assertEquals(
      listOf(
        "52.52° N, 13.41° E",
        "52.52° N, 13.41° W",
        "52.52° S, 13.41° E",
        "52.52° S, 13.41° W",
      ),
      captions(
        GeoPoint(52.52, 13.41),
        GeoPoint(52.52, -13.41),
        GeoPoint(-52.52, 13.41),
        GeoPoint(-52.52, -13.41),
      ),
    )
  }

  @Test
  fun `zero latitude and longitude are northern and eastern`() =
    assertEquals(listOf("0.00° N, 0.00° E"), captions(GeoPoint(0.0, 0.0)))

  private fun captions(vararg points: GeoPoint): List<String> {
    var values = emptyList<String>()
    compose.setContent { values = points.map { it.displayText() } }
    return values
  }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class GeoPointTextRuTest {
  @get:Rule val compose = createComposeRule()

  @Test
  fun `russian caption uses cyrillic hemispheres for all four quadrants`() {
    assertEquals(
      listOf(
        "52,52° С, 13,41° В",
        "52,52° С, 13,41° З",
        "52,52° Ю, 13,41° В",
        "52,52° Ю, 13,41° З",
      ),
      captions(
        GeoPoint(52.52, 13.41),
        GeoPoint(52.52, -13.41),
        GeoPoint(-52.52, 13.41),
        GeoPoint(-52.52, -13.41),
      ),
    )
  }

  @Test
  fun `zero latitude and longitude are northern and eastern`() =
    assertEquals(listOf("0,00° С, 0,00° В"), captions(GeoPoint(0.0, 0.0)))

  private fun captions(vararg points: GeoPoint): List<String> {
    var values = emptyList<String>()
    compose.setContent { values = points.map { it.displayText() } }
    return values
  }
}
