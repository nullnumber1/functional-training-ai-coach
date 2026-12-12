package com.nullnumber1.aifit.core.ui.label

import com.nullnumber1.aifit.core.model.GeoPoint
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class GeoPointTextTest {
  @Test
  fun `english caption uses point decimals and latin hemispheres`() {
    assertEquals("52.52° N, 13.41° E", GeoPoint(52.52, 13.41).displayText(Locale.ENGLISH))
    assertEquals("33.87° S, 151.21° W", GeoPoint(-33.87, -151.21).displayText(Locale.ENGLISH))
  }

  @Test
  fun `russian caption uses comma decimals and cyrillic hemispheres`() {
    assertEquals(
      "52,52° С, 13,41° В",
      GeoPoint(52.52, 13.41).displayText(Locale.forLanguageTag("ru")),
    )
  }
}
