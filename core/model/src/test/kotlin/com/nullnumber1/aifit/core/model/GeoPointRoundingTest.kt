package com.nullnumber1.aifit.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

/** F17: a coarse point is rounded before it is stored or shared with the weather service. */
class GeoPointRoundingTest {
  @Test
  fun `a point is rounded to two decimals before storage`() {
    assertEquals(GeoPoint(52.52, 13.4), GeoPoint(52.52001, 13.40499).roundedToTwoDecimals())
    assertEquals(GeoPoint(-33.87, 151.21), GeoPoint(-33.8651, 151.2093).roundedToTwoDecimals())
  }
}
