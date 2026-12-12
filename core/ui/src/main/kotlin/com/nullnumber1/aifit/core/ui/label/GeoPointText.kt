package com.nullnumber1.aifit.core.ui.label

import com.nullnumber1.aifit.core.model.GeoPoint
import java.util.Locale
import kotlin.math.abs

/** A coarse point as one caption, with locale decimal separators and local hemisphere letters. */
fun GeoPoint.displayText(locale: Locale): String {
  val (latitudeHemisphere, longitudeHemisphere) =
    if (locale.language == "ru") {
      (if (lat >= 0) "С" else "Ю") to (if (lon >= 0) "В" else "З")
    } else {
      (if (lat >= 0) "N" else "S") to (if (lon >= 0) "E" else "W")
    }
  return String.format(
    locale,
    "%.2f° %s, %.2f° %s",
    abs(lat),
    latitudeHemisphere,
    abs(lon),
    longitudeHemisphere,
  )
}
