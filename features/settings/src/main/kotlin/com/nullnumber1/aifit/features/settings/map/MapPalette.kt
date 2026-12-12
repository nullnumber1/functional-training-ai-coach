package com.nullnumber1.aifit.features.settings.map

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color

/** The five OpenFreeMap layer roles plus the label halo, in the app's current colors (F17). */
data class MapPalette(
  val background: Color,
  val water: Color,
  val parks: Color,
  val roads: Color,
  val labels: Color,
  val labelHalo: Color,
)

/** Pure projection of the active scheme onto the map; tests pin every role. */
fun mapPalette(scheme: ColorScheme): MapPalette =
  MapPalette(
    background = scheme.surfaceContainerLow,
    water = scheme.secondaryContainer,
    parks = scheme.tertiaryContainer,
    roads = scheme.surfaceContainerHighest,
    labels = scheme.onSurfaceVariant,
    labelHalo = scheme.surface,
  )

/** Layer id groups of the OpenFreeMap Positron and Dark styles; unknown ids keep their colors. */
internal object MapLayers {
  val water = setOf("water", "waterway")
  val parks =
    setOf(
      "park",
      "landcover_wood",
      "landcover_glacier",
      "landcover_ice_shelf",
      "landuse_residential",
    )
  val roads =
    setOf(
      "road_area_pier",
      "road_pier",
      "highway_path",
      "highway_minor",
      "highway_major_casing",
      "highway_major_inner",
      "highway_major_subtle",
      "highway_motorway_casing",
      "highway_motorway_inner",
      "highway_motorway_subtle",
      "highway_motorway_bridge_casing",
      "highway_motorway_bridge_inner",
      "railway",
      "railway_transit",
      "railway_service",
    )

  /** Labels are the symbol layers whose paint uses text color. */
  val labels =
    setOf(
      "waterway_line_label",
      "water_name_point_label",
      "water_name_line_label",
      "highway-name-path",
      "highway-name-minor",
      "highway-name-major",
      "highway-shield-non-us",
      "highway-shield-us-interstate",
      "road_shield_us",
      "airport",
      "label_other",
      "label_village",
      "label_town",
      "label_state",
      "label_city",
      "label_city_capital",
      "label_country_1",
      "label_country_2",
      "label_country_3",
    )

  fun role(id: String): Role =
    when (id) {
      "background" -> Role.Background
      in labels -> Role.Labels
      in water -> Role.Water
      in parks -> Role.Parks
      in roads -> Role.Roads
      else -> Role.Other
    }
}

internal enum class Role {
  Background,
  Water,
  Parks,
  Roads,
  Labels,
  Other,
}
