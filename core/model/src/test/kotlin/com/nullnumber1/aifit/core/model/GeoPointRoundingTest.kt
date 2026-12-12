package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * F17: a coarse point is rounded HALF_UP before it is stored or shared with the weather service.
 */
class GeoPointRoundingTest {
  @Test
  fun `a point is rounded to two decimals before storage`() {
    assertEquals(GeoPoint(52.52, 13.4), GeoPoint(52.52001, 13.40499).roundedToTwoDecimals())
    assertEquals(GeoPoint(-33.87, 151.21), GeoPoint(-33.8651, 151.2093).roundedToTwoDecimals())
  }

  @Test
  fun `negative ties round away from zero and negative zero becomes zero`() {
    val tie = GeoPoint(-13.405, 13.405).roundedToTwoDecimals()
    assertEquals(GeoPoint(-13.41, 13.41), tie)

    val zero = GeoPoint(-0.001, -0.0).roundedToTwoDecimals()
    assertEquals(GeoPoint(0.0, 0.0), zero)
    assertEquals(0L, java.lang.Double.doubleToRawLongBits(zero.lat))
    assertEquals(0L, java.lang.Double.doubleToRawLongBits(zero.lon))
  }
}
