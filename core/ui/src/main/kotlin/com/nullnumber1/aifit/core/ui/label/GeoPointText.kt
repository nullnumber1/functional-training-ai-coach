package com.nullnumber1.aifit.core.ui.label

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.nullnumber1.aifit.core.model.GeoPoint
import com.nullnumber1.aifit.core.ui.R
import kotlin.math.abs

/**
 * A coarse point as one caption: locale decimals and hemisphere letters from resources. Zero counts
 * as north and east.
 */
@Composable
fun GeoPoint.displayText(): String {
  val locale = LocalResources.current.configuration.locales[0]
  val north = stringResource(R.string.geo_hemisphere_north)
  val south = stringResource(R.string.geo_hemisphere_south)
  val east = stringResource(R.string.geo_hemisphere_east)
  val west = stringResource(R.string.geo_hemisphere_west)
  return String.format(
    locale,
    "%.2f° %s, %.2f° %s",
    abs(lat),
    if (lat >= 0) north else south,
    abs(lon),
    if (lon >= 0) east else west,
  )
}
