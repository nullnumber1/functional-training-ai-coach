package com.nullnumber1.aifit.features.settings.map

import java.util.Locale

/**
 * Locale that drives the first map camera when a place has no point and no fix arrived. The app
 * locale wins; a regionless app locale falls back to the device's own locale list so a per-app
 * language without a region never opens at the world origin. The returned locale carries the
 * resolved country; [MapDefaults.camera] stays pure and keeps its centroid table unchanged.
 */
internal fun resolvedCameraLocale(appLocales: List<Locale>, deviceLocales: List<Locale>): Locale {
  val app = appLocales.firstOrNull { it.country.isNotEmpty() }
  val device = deviceLocales.firstOrNull { it.country.isNotEmpty() }
  if (app == null && device == null) return appLocales.firstOrNull() ?: Locale.ROOT
  val language =
    appLocales.firstOrNull()?.language?.takeIf(String::isNotEmpty) ?: device?.language.orEmpty()
  val country = app?.country?.takeIf(String::isNotEmpty) ?: device?.country.orEmpty()
  return Locale.forLanguageTag("$language-$country")
}
