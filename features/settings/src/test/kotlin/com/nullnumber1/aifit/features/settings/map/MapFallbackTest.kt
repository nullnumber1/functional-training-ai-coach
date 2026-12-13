package com.nullnumber1.aifit.features.settings.map

import com.nullnumber1.aifit.core.model.GeoPoint
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** The no-fix map camera: the app region wins, then the device region, then the world view. */
class MapFallbackTest {
  private val russian = listOf(Locale.forLanguageTag("ru"))
  private val english = listOf(Locale.forLanguageTag("en"))

  @Test
  fun `a regionless app locale uses the device region`() {
    val locale = resolvedCameraLocale(russian, listOf(Locale.forLanguageTag("en-US")))

    assertEquals(Locale.forLanguageTag("ru-US"), locale)
    assertEquals(GeoPoint(39.0, -98.0), MapDefaults.camera(null, locale).target)
    assertEquals(MapDefaults.COUNTRY_ZOOM, MapDefaults.camera(null, locale).zoom)
  }

  @Test
  fun `a regionless app locale follows the device region when both are Russian`() {
    val locale = resolvedCameraLocale(russian, listOf(Locale.forLanguageTag("ru-RU")))

    assertEquals(Locale.forLanguageTag("ru-RU"), locale)
    assertEquals(GeoPoint(61.0, 105.0), MapDefaults.camera(null, locale).target)
  }

  @Test
  fun `an app locale with a region wins over the device region`() {
    val locale = resolvedCameraLocale(listOf(Locale.forLanguageTag("en-GB")), listOf(Locale.US))

    assertEquals(Locale.forLanguageTag("en-GB"), locale)
    assertEquals(GeoPoint(54.0, -2.0), MapDefaults.camera(null, locale).target)
  }

  @Test
  fun `no region anywhere keeps the world view`() {
    val locale = resolvedCameraLocale(russian, english)

    assertEquals(Locale.forLanguageTag("ru"), locale)
    assertEquals(GeoPoint(0.0, 0.0), MapDefaults.camera(null, locale).target)
    assertEquals(MapDefaults.WORLD_ZOOM, MapDefaults.camera(null, locale).zoom)
  }

  @Test
  fun `a saved point still wins over every region`() {
    val stored = GeoPoint(52.52, 13.41)

    assertEquals(
      MapCamera(stored, MapDefaults.STREET_ZOOM),
      MapDefaults.camera(stored, resolvedCameraLocale(russian, listOf(Locale.US))),
    )
  }
}
